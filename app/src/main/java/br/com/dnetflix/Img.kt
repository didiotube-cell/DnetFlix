package br.com.dnetflix

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.util.concurrent.Executors

/** Carregador de imagens pequeno e leve (cache em memória). */
object Img {
    private val cache = object : LruCache<String, Bitmap>(((Runtime.getRuntime().maxMemory() / 1024) / 6).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val pool = Executors.newFixedThreadPool(4)
    private val ui = Handler(Looper.getMainLooper())

    fun load(url: String?, iv: ImageView, maxW: Int = 360) {
        iv.tag = url
        iv.setImageDrawable(null)
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        val hit = cache.get(url)
        if (hit != null) { iv.setImageBitmap(hit); return }
        pool.execute {
            val b = try { fetch(url, maxW) } catch (e: Exception) { null }
            if (b != null) {
                cache.put(url, b)
                ui.post { if (iv.tag == url) iv.setImageBitmap(b) }
            }
        }
    }

    private fun fetch(url: String, maxW: Int): Bitmap? {
        val bytes = Net.open(url).use { it.readBytes() }
        if (bytes.size > 6_000_000) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= maxW) s *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
    }
}
