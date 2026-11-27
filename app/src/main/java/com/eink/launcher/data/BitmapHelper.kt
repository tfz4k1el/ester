package com.eink.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object BitmapHelper {

    private val bitmapCache = LruCache<String, ImageBitmap>(24)

    private fun cacheKey(path: String, maxWidthPx: Int, maxHeightPx: Int): String? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        return "$path|${file.length()}|${file.lastModified()}|$maxWidthPx|$maxHeightPx"
    }

    /**
     * Returns a cached bitmap immediately if present, or decodes on [Dispatchers.IO] without
     * blocking the UI thread.
     */
    @Composable
    fun rememberSampledBitmap(
        path: String,
        maxWidthPx: Int = 1200,
        maxHeightPx: Int = 1200
    ): ImageBitmap? {
        val key = cacheKey(path, maxWidthPx, maxHeightPx)
        val cached = key?.let { bitmapCache.get(it) }
        val state by produceState(initialValue = cached, path, maxWidthPx, maxHeightPx, key) {
            if (key == null) {
                value = null
            } else if (cached != null) {
                value = cached
            } else {
                value = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(path, maxWidthPx, maxHeightPx)
                }
            }
        }
        return state
    }

    /**
     * Decodes a file bitmap downsampled to fit within [maxWidthPx] x [maxHeightPx]
     * and applies EXIF orientation so large photos/wallpapers never OOM or draw sideways.
     */
    fun decodeSampledBitmap(
        path: String,
        maxWidthPx: Int = 1200,
        maxHeightPx: Int = 1200
    ): ImageBitmap? {
        val key = cacheKey(path, maxWidthPx, maxHeightPx) ?: return null
        bitmapCache.get(key)?.let { return it }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxWidthPx, maxHeightPx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(path, opts) ?: return null
            val rotated = applyExifOrientation(path, decoded)
            rotated.asImageBitmap().also { bitmapCache.put(key, it) }
        }.getOrNull()
    }

    /**
     * Loads a fast downsampled thumbnail for a MediaStore or SAF image [uri].
     */
    fun decodeUriThumbnail(
        context: Context,
        uri: Uri,
        sizePx: Int = 240
    ): ImageBitmap? {
        runCatching {
            return context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null).asImageBitmap()
        }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, sizePx, sizePx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
            }
        }.getOrNull()
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            val hardLimit = maxOf(reqWidth, reqHeight) * 2
            while (((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) ||
                (height / inSampleSize) > hardLimit ||
                (width / inSampleSize) > hardLimit
            ) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifOrientation(path: String, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            else -> return bitmap
        }

        val transformed = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: return bitmap

        if (transformed !== bitmap) {
            bitmap.recycle()
        }
        return transformed
    }
}
