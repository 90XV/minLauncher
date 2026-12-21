package com.minlauncher.app.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Thread-safe, memory-bounded PDF renderer backed by Android's native PdfRenderer.
 */
class PdfDocumentSession private constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    val pageCount: Int = renderer.pageCount

    private val mutex = Mutex()
    private val bitmapCache = LruCache<String, Bitmap>(3)
    private var closed = false

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        if (pageIndex !in 0 until pageCount) return@withContext null
        val clampedWidth = targetWidthPx.coerceIn(320, 2160)
        val cacheKey = "$pageIndex@$clampedWidth"
        mutex.withLock {
            if (closed) return@withLock null
            bitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }

            renderer.openPage(pageIndex).use { page ->
                val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                val heightPx = (clampedWidth * aspect).toInt().coerceIn(320, 4096)

                // RGB_565 uses half the memory of ARGB_8888 (2 bytes/px) for opaque white-backed PDF pages.
                val bitmap = Bitmap.createBitmap(clampedWidth, heightPx, Bitmap.Config.RGB_565)
                Canvas(bitmap).drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmapCache.put(cacheKey, bitmap)
                bitmap
            }
        }
    }

    suspend fun trimMemory() {
        mutex.withLock {
            if (!closed) {
                bitmapCache.evictAll()
            }
        }
    }

    suspend fun close() {
        mutex.withLock {
            if (closed) return
            closed = true
            bitmapCache.evictAll()
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }

    companion object {
        fun open(context: Context, uri: Uri): PdfDocumentSession {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalStateException("Unable to open PDF file descriptor")
            val renderer = try {
                PdfRenderer(pfd)
            } catch (t: Throwable) {
                runCatching { pfd.close() }
                throw t
            }
            return PdfDocumentSession(pfd, renderer)
        }
    }
}
