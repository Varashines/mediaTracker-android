package com.vara.mediatracker.widget

import android.content.Context
import android.graphics.Bitmap
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * The widget's poster is a local file, never a remote URL.
 *
 * Glance cannot fetch a URL itself, and `provideGlance` must not block on the network. The updater
 * prefetches a small bitmap here, then `provideGlance` only decodes the file. One file per
 * (media, URL) pair: a changed poster cannot be hidden behind a stale filename, and every older
 * file is removed so the cache cannot grow.
 */
object UpNextPosterCache {

    private const val DIR = "widgets"
    private const val PREFIX = "upnext_"
    private const val WIDTH = 240
    private const val HEIGHT = 360

    suspend fun ensure(context: Context, mediaId: String, url: String?): File? =
        withContext(Dispatchers.IO) {
            if (url.isNullOrBlank()) {
                clear(context)
                return@withContext null
            }
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val target = File(dir, "$PREFIX${mediaId.hashCode()}_${url.hashCode()}.png")
            if (target.exists()) return@withContext target

            val request = ImageRequest.Builder(context)
                .data(url)
                .size(WIDTH, HEIGHT)
                .build()
            val result = SingletonImageLoader.get(context).execute(request)
            val image = (result as? SuccessResult)?.image
                ?: run {
                    clear(context)
                    return@withContext null
                }
            val bitmap = runCatching {
                image.toBitmap(WIDTH, HEIGHT)
            }.getOrNull() ?: run {
                clear(context)
                return@withContext null
            }

            runCatching {
                FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }.getOrElse {
                clear(context)
                return@withContext null
            }

            dir.listFiles()
                ?.filter { it != target }
                ?.forEach { it.delete() }
            target
        }

    fun clear(context: Context) {
        File(context.filesDir, DIR).listFiles()?.forEach { it.delete() }
    }
}
