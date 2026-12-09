package com.example.myweibo.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** A local image request for cards whose cover is delivered as two layers. */
internal object DynamicCoverImage {
    private const val Prefix = "weibo-cover://compose?"

    fun request(background: String, foreground: String): String =
        Prefix + "background=" + URLEncoder.encode(background, "UTF-8") +
            "&foreground=" + URLEncoder.encode(foreground, "UTF-8")

    fun layers(request: String): Pair<String, String>? {
        if (!request.startsWith(Prefix)) return null
        val fields = request.removePrefix(Prefix).split('&').associate {
            it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        fun checked(key: String): String {
            val value = fields[key] ?: throw IOException("Missing cover layer")
            val uri = URI(value)
            if (uri.scheme !in setOf("https", "http") || uri.host.isNullOrBlank()) {
                throw IOException("Invalid cover layer")
            }
            return value
        }
        return checked("background") to checked("foreground")
    }

    fun compose(request: String, load: (String) -> ByteArray): ByteArray? {
        val (backgroundUrl, foregroundUrl) = layers(request) ?: return null
        fun decode(url: String): Bitmap {
            val bytes = load(url)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Invalid cover image")
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw IOException("Unable to decode cover")
        }
        val background = decode(backgroundUrl)
        try {
            val foreground = decode(foregroundUrl)
            try {
                val result = Bitmap.createBitmap(background.width, background.height, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(result)
                    val target = Rect(0, 0, result.width, result.height)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(background, null, target, paint)
                    canvas.drawBitmap(foreground, null, target, paint)
                    return ByteArrayOutputStream().use { output ->
                        if (!result.compress(Bitmap.CompressFormat.PNG, 100, output)) throw IOException("Unable to encode cover")
                        output.toByteArray()
                    }
                } finally { result.recycle() }
            } finally { foreground.recycle() }
        } finally { background.recycle() }
    }
}
