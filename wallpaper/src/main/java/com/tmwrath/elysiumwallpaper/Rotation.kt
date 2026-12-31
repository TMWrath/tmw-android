package com.tmwrath.tmw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.UUID

internal object Rotation {
    // Keys are seconds. Existing installations only have a minutes preference.
    val options = linkedMapOf(30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes",
        900 to "15 minutes", 1800 to "30 minutes", 3600 to "1 hour", 10800 to "3 hours",
        21600 to "6 hours", 43200 to "12 hours", 86400 to "1 day")
    fun intervalMs(seconds: Int?, minutes: Int): Long {
        val selected = seconds?.takeIf { it in options }
            ?: (minutes * 60).takeIf { it in options } ?: 3600
        return selected * 1000L
    }

    fun outgoingAlpha(elapsedMs: Long): Int {
        val t = elapsedMs.coerceIn(0L, 900L) / 900.0
        return (255 * (1 - t * t * (3 - 2 * t)) + 0.5).toInt()
    }

    fun next(ids: List<String>, current: String?, shuffle: Boolean): String? {
        if (ids.isEmpty()) return null
        if (shuffle && ids.size > 1) return ids.filterNot { it == current }.randomOrNull() ?: ids.first()
        return ids[(ids.indexOf(current) + 1) % ids.size]
    }
    fun waitMs(now: Long, due: Long, interval: Long) = (due - now).coerceIn(0L, interval)
}

// All state transitions run on the main looper shared by the activity and wallpaper engines.
internal class WallpaperPlaylist(private val context: Context) {
    val prefs = context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE)
    private val store = WallpaperSettingsStore(context)
    val current get() = store.active.getString("design_id", null)
    val enabled get() = prefs.getBoolean("enabled", false)
    val shuffle get() = prefs.getBoolean("shuffle", true)
    private val interval get() = Rotation.intervalMs(prefs.getInt("seconds", 0), prefs.getInt("minutes", 60))
    val seconds get() = (interval / 1000L).toInt()
    private val folder = File(context.filesDir,"playlist")
    fun photo(id: String) = File(folder,"$id.jpg")
    fun design(id: String) = store.designs.find { it.drawableName == id }
    val ids get() = prefs.getString("items", "").orEmpty().split(',').distinct().filter {
        design(it) != null || (it.startsWith("photo-") && photo(it).isFile)
    }
    fun values(id: String): Map<String,Any> = design(id)?.let(store::values) ?: mapOf(
        "design_id" to id, "wallpaper_uri" to Uri.fromFile(photo(id)).toString(),
        "wallpaper_source_kind" to "photo", "wallpaper_tile" to false,
        "wallpaper_zoom_percent" to 100, "wallpaper_horizontal_position" to 50)

    fun update(items: List<String>) {
        val before = ids
        val wasRunning = enabled
        prefs.edit().putString("items",items.distinct().joinToString(",")).apply()
        if (items.size < 2) enable(false)
        if (wasRunning && current !in items && items.isNotEmpty()) select(items.first())
        for (id in before - items.toSet()) if (id.startsWith("photo-") && id != current) photo(id).delete()
    }
    fun setInterval(value: Int) {
        require(value in Rotation.options)
        prefs.edit().putInt("seconds", value)
            .putLong("due", System.currentTimeMillis() + Rotation.intervalMs(value, 60)).apply()
    }
    fun enable(on: Boolean) = prefs.edit().putBoolean("enabled",on && ids.size >= 2)
        .putLong("due",System.currentTimeMillis()+interval).apply()
    fun select(id: String) {
        val old = current
        prefs.edit().putLong("due",System.currentTimeMillis()+interval).apply()
        store.select(values(id) + ("playlist_change" to true))
        if (old != null && old.startsWith("photo-") && old !in ids && old != id) photo(old).delete()
    }
    fun advance() = Rotation.next(ids,current,shuffle)?.let(::select)
    fun tick(): Long? {
        if (!enabled || ids.size < 2) return null
        val now = System.currentTimeMillis()
        val due = prefs.getLong("due",0)
        val delay = Rotation.waitMs(now,due,interval)
        if (delay == 0L) advance() else if (due > now + interval) setInterval(seconds)
        return if (delay == 0L) interval else delay
    }

    // Store a bounded private copy, not a temporary picker grant or the original's EXIF data.
    fun importPhoto(uri: Uri): String? {
        if (uri.scheme != "content") return null
        val id = "photo-" + UUID.randomUUID()
        val target = photo(id)
        return runCatching {
            folder.mkdirs()
            val resolver = context.contentResolver
            val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val size = info.size
                    val scale = minOf(1.0, 3200.0 / maxOf(size.width,size.height))
                    decoder.setTargetSize((size.width*scale).toInt().coerceAtLeast(1), (size.height*scale).toInt().coerceAtLeast(1))
                }
            } else {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) }
                opts.inJustDecodeBounds = false
                while (maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize > 3200) opts.inSampleSize *= 2
                requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) })
            }
            try { target.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG,96,it)) } }
            finally { bitmap.recycle() }
            id
        }.getOrElse { target.delete(); null }
    }
}
