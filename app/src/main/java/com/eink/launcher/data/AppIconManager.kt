package com.eink.launcher.data

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.max
import kotlin.math.roundToInt

class AppIconManager(private val context: Context) {

    private val bitmapCache = LruCache<String, ImageBitmap>(180)
    private val previewCache = LruCache<String, ImageBitmap>(60)

    fun clearCaches() {
        bitmapCache.evictAll()
        previewCache.evictAll()
    }

    fun loadAppIcon(
        packageName: String,
        activityName: String,
        sizePx: Int = 112
    ): ImageBitmap? {
        if (packageName.isBlank()) return null
        val key = "$packageName|$activityName"
        bitmapCache.get(key)?.let { return it }

        val drawable = loadSystemAppDrawable(packageName, activityName) ?: return null
        val bmp = drawableToBitmap(drawable = drawable, targetSize = sizePx)?.asImageBitmap()
            ?: return null
        bitmapCache.put(key, bmp)
        return bmp
    }

    fun loadWidgetPreview(provider: AppWidgetProviderInfo): ImageBitmap? {
        val key = provider.provider.flattenToString()
        previewCache.get(key)?.let { return it }
        val drawable = runCatching {
            provider.loadPreviewImage(context, 0) ?: provider.loadIcon(context, 0)
        }.getOrNull() ?: return null
        val bmp = drawableToBitmap(drawable = drawable, targetSize = 240)?.asImageBitmap()
            ?: return null
        previewCache.put(key, bmp)
        return bmp
    }

    private fun loadSystemAppDrawable(packageName: String, activityName: String): Drawable? {
        val pm = context.packageManager
        if (activityName.isNotBlank()) {
            runCatching {
                return pm.getActivityIcon(ComponentName(packageName, activityName))
            }
        }
        return runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, targetSize: Int): Bitmap? {
        return runCatching {
            val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetSize
            val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetSize
            val scale = targetSize.toFloat() / max(w, h).toFloat()
            val outW = (w * scale).roundToInt().coerceAtLeast(1)
            val outH = (h * scale).roundToInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, outW, outH)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }
}
