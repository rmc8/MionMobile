package com.rmc8.mionmobile.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val MAX_CACHE_BYTES = 48 * 1024 * 1024
private const val TARGET_MIN_PX = 512
private const val MAX_ARTWORK_BYTES = 8 * 1024 * 1024

private val artworkCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        value.width * value.height * 4
}

@Composable
fun PodcastArtwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(6.dp)
    val bitmap = produceState<ImageBitmap?>(
        initialValue = url?.let { artworkCache.get(it) },
        key1 = url,
    ) {
        if (url.isNullOrBlank()) {
            value = null
            return@produceState
        }
        artworkCache.get(url)?.let {
            value = it
            return@produceState
        }
        value = loadBitmap(url)?.also { artworkCache.put(url, it) }
    }.value

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Medium,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.secondary),
        )
    }
}

private suspend fun loadBitmap(urlString: String): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = true
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            if (connection.contentLengthLong > MAX_ARTWORK_BYTES) return@runCatching null
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_ARTWORK_BYTES) return@runCatching null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, TARGET_MIN_PX)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

private fun calculateSampleSize(width: Int, height: Int, minPx: Int): Int {
    var sample = 1
    while (width / (sample * 2) >= minPx && height / (sample * 2) >= minPx) {
        sample *= 2
    }
    return sample
}
