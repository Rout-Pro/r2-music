package com.lastwave.app.data.r2extra

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Song wallpaper: while music plays, the playing song's cover (blurred and
 * slightly darkened so home-screen icons stay readable) becomes the home
 * wallpaper, and changes with each track.
 *
 * Discipline so it never lags or drains battery:
 *  - off by default, only runs when the user turns it on;
 *  - updates on track change only (deduped by track key), debounced;
 *  - blur works on a downscaled copy, all off the main thread;
 *  - tracks without artwork keep the previous wallpaper;
 *  - every failure is swallowed - wallpaper is decoration, never a crash.
 *
 * Restore: the user's home and lock wallpapers are saved separately to
 * private storage when the toggle turns on (before any change), guarded
 * by wallpaper id so a song wallpaper can never overwrite the saved
 * original, and the saved copy is kept after restore. Apply/restore are
 * serialized on a mutex. Music off gives the old wallpaper back:
 * stop/dismiss/service teardown restores immediately, pause after a
 * short grace. Only when Android will not share the original at all
 * does restore fall back to the system default, and the settings text
 * says so plainly instead of claiming a restore.
 */
object SongWallpaper {
    private const val PREFS = "r2_extras"
    private const val KEY_ENABLED = "song_wallpaper_enabled"
    private const val KEY_WALLPAPER_OURS = "song_wallpaper_is_ours"
    private const val KEY_ORIGINAL_ID = "song_wallpaper_original_id"
    private const val KEY_OUR_ID = "song_wallpaper_our_id"
    private const val KEY_ORIGINAL_UNREADABLE = "song_wallpaper_original_unreadable"
    private const val KEY_LOCK_UNREADABLE = "song_wallpaper_lock_unreadable"
    private const val KEY_LOCK_SAME_AS_HOME = "song_wallpaper_lock_same_as_home"
    private const val PAUSE_RESTORE_GRACE_MS = 10_000L
    private const val ORIGINAL_FILE = "wallpaper_original.jpg"
    private const val ORIGINAL_LOCK_FILE = "wallpaper_original_lock.jpg"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Apply and restore are serialized: the old code restored on a fresh
    // coroutine while a new song could apply in parallel, and restore then
    // deleted the saved original out from under the playing song - the
    // next stop had nothing left and cleared to the system default.
    private val mutex = Mutex()
    private var applyJob: Job? = null
    private var restoreJob: Job? = null

    @Volatile private var lastAppliedTrackKey: String? = null

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    /**
     * True only when Android would not share the user's original wallpaper
     * and no saved copy exists, so restore can only return to the system
     * default. The settings text must say so instead of promising restore.
     */
    fun originalUnreadable(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ORIGINAL_UNREADABLE, false) &&
            !File(context.applicationContext.filesDir, ORIGINAL_FILE).exists()

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) {
            // Save the user's own wallpaper NOW, while it is definitely
            // still theirs - not at first song apply.
            val appContext = context.applicationContext
            scope.launch {
                mutex.withLock {
                    runCatching {
                        WallpaperManager.getInstance(appContext)?.let { wm ->
                            saveOriginalIfNeeded(appContext, wm)
                        }
                    }.onFailure { android.util.Log.w("SongWallpaper", "Save original failed", it) }
                }
            }
        } else {
            lastAppliedTrackKey = null
            applyJob?.cancel()
            restoreJob?.cancel()
            restore(context)
        }
    }

    /**
     * Called from the playback service whenever state/artwork publishes.
     * Cheap when nothing changed: one preference read and a string compare.
     */
    fun onArtwork(context: Context, trackKey: String, artwork: Bitmap?, isPlaying: Boolean) {
        if (!isPlaying) {
            onPlaybackPaused(context)
            return
        }
        restoreJob?.cancel()
        if (artwork == null || trackKey.isBlank()) return
        if (trackKey == lastAppliedTrackKey) return
        if (!isEnabled(context)) return
        lastAppliedTrackKey = trackKey
        val appContext = context.applicationContext
        val source = runCatching {
            artwork.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull() ?: return
        applyJob?.cancel()
        applyJob = scope.launch {
            // Debounce rapid skips: only the song that settles gets applied.
            delay(600L)
            mutex.withLock {
                runCatching { applyWallpaper(appContext, source) }
                    .onFailure { android.util.Log.w("SongWallpaper", "Apply failed", it) }
            }
            source.recycle()
        }
    }

    /**
     * Paused: restore after a grace period. Resuming inside the grace
     * cancels it (onArtwork), so brief pauses never flicker.
     */
    fun onPlaybackPaused(context: Context) {
        applyJob?.cancel()
        if (!isWallpaperOurs(context)) return
        if (restoreJob?.isActive == true) return
        val appContext = context.applicationContext
        restoreJob = scope.launch {
            delay(PAUSE_RESTORE_GRACE_MS)
            lastAppliedTrackKey = null
            restoreNow(appContext)
        }
    }

    /** Playback fully stopped (queue cleared): give the old wallpaper back now. */
    fun onPlaybackStopped(context: Context) {
        lastAppliedTrackKey = null
        applyJob?.cancel()
        restoreJob?.cancel()
        restore(context)
    }

    /** Service torn down / app closed while our wallpaper is up: restore now. */
    fun onServiceDestroyed(context: Context) = onPlaybackStopped(context)

    private fun isWallpaperOurs(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WALLPAPER_OURS, false)

    private fun applyWallpaper(context: Context, artwork: Bitmap) {
        val wm = WallpaperManager.getInstance(context) ?: return
        // Guard: never overwrite the saved original while a song wallpaper
        // is up, and never re-save our own cover as the "original".
        saveOriginalIfNeeded(context, wm)

        val metrics = context.resources.displayMetrics
        val screenW = metrics.widthPixels.coerceIn(360, 1440)
        val screenH = metrics.heightPixels.coerceIn(640, 3200)

        val smallW = 270
        val smallH = (smallW.toLong() * screenH / screenW).toInt().coerceIn(270, 720)
        val cropped = centerCrop(artwork, smallW, smallH)
        val blurred = boxBlur(cropped, radius = 18, passes = 3)
        if (blurred !== cropped) cropped.recycle()

        val output = Bitmap.createBitmap(screenW, screenH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(
            blurred,
            Rect(0, 0, blurred.width, blurred.height),
            Rect(0, 0, screenW, screenH),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        blurred.recycle()
        canvas.drawColor(Color.argb(64, 0, 0, 0))

        wm.setBitmap(output, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        output.recycle()
        prefs(context).edit()
            .putBoolean(KEY_WALLPAPER_OURS, true)
            .putInt(KEY_OUR_ID, runCatching { wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1))
            .apply()
    }

    /**
     * Persist the user's home + lock wallpapers separately, before the
     * first change. Re-saves only when the current wallpaper is neither
     * the saved original nor our own song wallpaper (the user changed it
     * themselves in between). A failed read never destroys an existing
     * saved copy and never marks the original "saved".
     */
    private fun saveOriginalIfNeeded(context: Context, wm: WallpaperManager) {
        if (isWallpaperOurs(context)) return
        val store = prefs(context)
        val currentId = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1)
        val savedFile = File(context.filesDir, ORIGINAL_FILE)
        if (savedFile.exists()) {
            if (currentId == store.getInt(KEY_ORIGINAL_ID, -2)) return
            if (currentId != -1 && currentId == store.getInt(KEY_OUR_ID, -2)) return
        }
        // Live wallpaper: there is no bitmap to save or restore.
        if (runCatching { wm.wallpaperInfo }.getOrNull() != null) {
            if (!savedFile.exists()) {
                store.edit().putBoolean(KEY_ORIGINAL_UNREADABLE, true).apply()
            }
            return
        }
        val home = readWallpaperBitmap(wm, WallpaperManager.FLAG_SYSTEM)
        if (home == null) {
            // Android would not share it. Keep any existing saved copy;
            // record unreadable so the UI stays honest.
            if (!savedFile.exists()) {
                store.edit().putBoolean(KEY_ORIGINAL_UNREADABLE, true).apply()
            }
            return
        }
        val tmp = File(context.filesDir, "$ORIGINAL_FILE.tmp")
        tmp.outputStream().use { out -> home.compress(Bitmap.CompressFormat.JPEG, 88, out) }
        home.recycle()
        if (!tmp.renameTo(savedFile)) {
            tmp.copyTo(savedFile, overwrite = true)
            tmp.delete()
        }

        val lockId = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_LOCK) }.getOrDefault(-1)
        val lockSameAsHome = lockId == currentId
        var lockUnreadable = false
        if (!lockSameAsHome) {
            val lock = readWallpaperBitmap(wm, WallpaperManager.FLAG_LOCK)
            if (lock != null) {
                val lockTmp = File(context.filesDir, "$ORIGINAL_LOCK_FILE.tmp")
                lockTmp.outputStream().use { out -> lock.compress(Bitmap.CompressFormat.JPEG, 88, out) }
                lock.recycle()
                val lockFile = File(context.filesDir, ORIGINAL_LOCK_FILE)
                if (!lockTmp.renameTo(lockFile)) {
                    lockTmp.copyTo(lockFile, overwrite = true)
                    lockTmp.delete()
                }
            } else {
                lockUnreadable = !File(context.filesDir, ORIGINAL_LOCK_FILE).exists()
            }
        }
        store.edit()
            .putInt(KEY_ORIGINAL_ID, currentId)
            .putBoolean(KEY_ORIGINAL_UNREADABLE, false)
            .putBoolean(KEY_LOCK_SAME_AS_HOME, lockSameAsHome)
            .putBoolean(KEY_LOCK_UNREADABLE, lockUnreadable)
            .apply()
    }

    /** Actual wallpaper file first; the drawable can be the system default
     *  when Android withholds the real one, so it is only a fallback. */
    private fun readWallpaperBitmap(wm: WallpaperManager, which: Int): Bitmap? {
        runCatching {
            wm.getWallpaperFile(which)?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor)?.let { return it }
            }
        }
        if (which != WallpaperManager.FLAG_SYSTEM) return null
        return runCatching { wm.drawable?.toBitmap() }.getOrNull()
    }

    private fun restore(context: Context) {
        if (!isWallpaperOurs(context)) return
        val appContext = context.applicationContext
        restoreJob = scope.launch { restoreNow(appContext) }
    }

    /** Caller holds no lock; this takes [mutex] so it can never interleave
     *  with an apply. The saved original is KEPT after restore - deleting
     *  it was the bug that left later stops with only the system default. */
    private suspend fun restoreNow(context: Context) {
        mutex.withLock {
            if (!isWallpaperOurs(context)) return
            runCatching {
                val wm = WallpaperManager.getInstance(context) ?: return@withLock
                val store = prefs(context)
                val saved = File(context.filesDir, ORIGINAL_FILE)
                val bitmap = if (saved.exists()) {
                    BitmapFactory.decodeFile(saved.absolutePath)
                } else {
                    null
                }
                if (bitmap != null) {
                    wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                    // Record the restored wallpaper's new id so the next
                    // save-check recognises it as the same original and
                    // does not re-save (or worse, save a song cover).
                    store.edit()
                        .putInt(
                            KEY_ORIGINAL_ID,
                            runCatching { wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }
                                .getOrDefault(-1),
                        )
                        .apply()
                } else {
                    // Original was unreadable: system default is the only
                    // fallback, and the settings text says so plainly.
                    wm.clear(WallpaperManager.FLAG_SYSTEM)
                }
                val lockSaved = File(context.filesDir, ORIGINAL_LOCK_FILE)
                val lockBitmap = if (lockSaved.exists()) {
                    BitmapFactory.decodeFile(lockSaved.absolutePath)
                } else {
                    null
                }
                when {
                    lockBitmap != null ->
                        wm.setBitmap(lockBitmap, null, true, WallpaperManager.FLAG_LOCK)
                    store.getBoolean(KEY_LOCK_SAME_AS_HOME, false) && bitmap != null ->
                        wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
                    else -> wm.clear(WallpaperManager.FLAG_LOCK)
                }
                lockBitmap?.recycle()
                bitmap?.recycle()
                store.edit().putBoolean(KEY_WALLPAPER_OURS, false).apply()
            }.onFailure {
                android.util.Log.w("SongWallpaper", "Restore failed", it)
            }
        }
    }

    private fun centerCrop(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val scale = maxOf(
            targetW.toFloat() / source.width,
            targetH.toFloat() / source.height,
        )
        val scaledW = (source.width * scale).toInt().coerceAtLeast(targetW)
        val scaledH = (source.height * scale).toInt().coerceAtLeast(targetH)
        val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
        val x = (scaledW - targetW) / 2
        val y = (scaledH - targetH) / 2
        val cropped = Bitmap.createBitmap(scaled, x, y, targetW, targetH)
        if (cropped !== scaled) scaled.recycle()
        return cropped
    }

    /** Simple separable box blur; radius in pixels on the small copy. */
    private fun boxBlur(source: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = source.width
        val h = source.height
        var pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(passes) {
            pixels = blurPass(pixels, w, h, radius, horizontal = true)
            pixels = blurPass(pixels, w, h, radius, horizontal = false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun blurPass(
        src: IntArray,
        w: Int,
        h: Int,
        radius: Int,
        horizontal: Boolean,
    ): IntArray {
        val dst = IntArray(src.size)
        val window = radius * 2 + 1
        for (y in 0 until h) {
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                for (k in -radius..radius) {
                    val sx = if (horizontal) (x + k).coerceIn(0, w - 1) else x
                    val sy = if (horizontal) y else (y + k).coerceIn(0, h - 1)
                    val pixel = src[sy * w + sx]
                    r += Color.red(pixel)
                    g += Color.green(pixel)
                    b += Color.blue(pixel)
                }
                dst[y * w + x] = Color.rgb(r / window, g / window, b / window)
            }
        }
        return dst
    }
}
