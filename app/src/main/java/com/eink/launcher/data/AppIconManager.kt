package com.eink.launcher.data

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.eink.launcher.model.IconPackInfo
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

class AppIconManager(private val context: Context) {

    private val bitmapCache = LruCache<String, ImageBitmap>(180)
    private val previewCache = LruCache<String, ImageBitmap>(60)
    private val appFilterCache = ConcurrentHashMap<String, Map<String, String>>()

    fun clearCaches() {
        bitmapCache.evictAll()
        previewCache.evictAll()
        appFilterCache.clear()
    }

    fun getInstalledIconPacks(): List<IconPackInfo> {
        val result = mutableListOf(
            IconPackInfo(id = "", label = "System Default"),
            IconPackInfo(id = MONOCHROME_PACK_ID, label = "E-Ink Monochrome")
        )
        val pm = context.packageManager
        val actions = listOf(
            "com.novalauncher.THEME",
            "org.adw.launcher.THEMES",
            "com.anddoes.launcher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.fede.launcher.THEME",
            "com.gau.go.launcherex.theme"
        )
        val seen = mutableSetOf<String>()
        for (action in actions) {
            val resolved = runCatching {
                pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA)
            }.getOrElse { emptyList() }
            for (ri in resolved) {
                val pkg = ri.activityInfo.packageName ?: continue
                if (pkg == context.packageName || !seen.add(pkg)) continue
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                result += IconPackInfo(id = pkg, label = label)
            }
        }
        return result
    }

    fun loadAppIcon(
        packageName: String,
        activityName: String,
        iconPackId: String,
        monochromeBlackIcons: Boolean = true,
        sizePx: Int = 112
    ): ImageBitmap? {
        if (packageName.isBlank()) return null
        val key = "$iconPackId|$monochromeBlackIcons|$packageName|$activityName"
        bitmapCache.get(key)?.let { return it }

        val monochromePack = iconPackId == MONOCHROME_PACK_ID
        val customDrawable = if (iconPackId.isNotBlank() && !monochromePack) {
            loadFromIconPack(iconPackId, packageName, activityName)
        } else {
            null
        }
        val drawable = customDrawable ?: loadSystemAppDrawable(packageName, activityName) ?: return null
        val bmp = drawableToBitmap(
            drawable = drawable,
            targetSize = sizePx,
            monochromeGrayscale = monochromePack,
            pureBlackIfTransparent = customDrawable != null && monochromeBlackIcons
        )?.asImageBitmap() ?: return null
        bitmapCache.put(key, bmp)
        return bmp
    }

    fun loadWidgetPreview(provider: AppWidgetProviderInfo): ImageBitmap? {
        val key = provider.provider.flattenToString()
        previewCache.get(key)?.let { return it }
        val drawable = runCatching {
            provider.loadPreviewImage(context, 0) ?: provider.loadIcon(context, 0)
        }.getOrNull() ?: return null
        val bmp = drawableToBitmap(
            drawable = drawable,
            targetSize = 240,
            monochromeGrayscale = false,
            pureBlackIfTransparent = false
        )?.asImageBitmap() ?: return null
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

    private fun loadFromIconPack(
        packPackage: String,
        targetPackage: String,
        targetActivity: String
    ): Drawable? {
        return runCatching {
            val packRes = context.packageManager.getResourcesForApplication(packPackage)
            val map = appFilterCache.getOrPut(packPackage) { parseAppFilter(packPackage, packRes) }
            val fullKey = "ComponentInfo{$targetPackage/$targetActivity}".lowercase()
            val simpleName = targetActivity.substringAfterLast('.')
            val dotKey = "ComponentInfo{$targetPackage/.$simpleName}".lowercase()
            val relName = if (targetActivity.startsWith(targetPackage)) {
                targetActivity.removePrefix(targetPackage)
            } else {
                targetActivity
            }
            val relKey = "ComponentInfo{$targetPackage/$relName}".lowercase()
            val pkgPrefix = "ComponentInfo{$targetPackage/".lowercase()
            val rawDrawableName = map[fullKey]
                ?: map[dotKey]
                ?: map[relKey]
                ?: map.entries.firstOrNull { it.key.startsWith(pkgPrefix) }?.value
                ?: return null
            val drawableName = rawDrawableName
                .substringAfterLast('/')
                .removePrefix("@drawable/")
                .substringBeforeLast('.')
            val resId = packRes.getIdentifier(drawableName, "drawable", packPackage)
            if (resId != 0) packRes.getDrawable(resId, null) else null
        }.getOrNull()
    }

    private fun parseAppFilter(
        packPackage: String,
        packRes: android.content.res.Resources
    ): Map<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            val xmlId = packRes.getIdentifier("appfilter", "xml", packPackage)
            if (xmlId != 0) {
                val parser = packRes.getXml(xmlId)
                try {
                    collectAppFilterEntries(parser, map)
                } finally {
                    parser.close()
                }
                if (map.isNotEmpty()) return map
            }
        }
        runCatching {
            val rawId = packRes.getIdentifier("appfilter", "raw", packPackage)
            if (rawId != 0) {
                packRes.openRawResource(rawId).use { input ->
                    val parser = XmlPullParserFactory.newInstance().newPullParser()
                    parser.setInput(input, "UTF-8")
                    collectAppFilterEntries(parser, map)
                }
                if (map.isNotEmpty()) return map
            }
        }
        runCatching {
            packRes.assets.open("appfilter.xml").use { input ->
                val parser = XmlPullParserFactory.newInstance().newPullParser()
                parser.setInput(input, "UTF-8")
                collectAppFilterEntries(parser, map)
            }
        }
        return map
    }

    private fun collectAppFilterEntries(parser: XmlPullParser, map: MutableMap<String, String>) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    map[component.lowercase()] = drawable
                }
            }
            event = parser.next()
        }
    }

    private fun drawableToBitmap(
        drawable: Drawable,
        targetSize: Int,
        monochromeGrayscale: Boolean,
        pureBlackIfTransparent: Boolean
    ): Bitmap? {
        return runCatching {
            val iw = drawable.intrinsicWidth
            val ih = drawable.intrinsicHeight
            val (w, h) = if (iw > 0 && ih > 0) {
                val scale = targetSize.toFloat() / max(iw, ih).toFloat()
                (iw * scale).roundToInt().coerceIn(1, targetSize) to
                    (ih * scale).roundToInt().coerceIn(1, targetSize)
            } else {
                targetSize to targetSize
            }
            val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(raw)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)

            val applyPureBlack = pureBlackIfTransparent && hasTransparentBackground(raw)
            val applyGrayscale = monochromeGrayscale || (pureBlackIfTransparent && !applyPureBlack)
            if (!applyPureBlack && !applyGrayscale) return raw

            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val outCanvas = Canvas(out)
            val paint = Paint().apply {
                colorFilter = if (applyPureBlack) {
                    PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
                } else {
                    val sat = ColorMatrix().apply { setSaturation(0f) }
                    val contrast = ColorMatrix(
                        floatArrayOf(
                            1.35f, 0f, 0f, 0f, -32f,
                            0f, 1.35f, 0f, 0f, -32f,
                            0f, 0f, 1.35f, 0f, -32f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    sat.postConcat(contrast)
                    ColorMatrixColorFilter(sat)
                }
            }
            outCanvas.drawBitmap(raw, 0f, 0f, paint)
            raw.recycle()
            out
        }.getOrNull()
    }

    private fun hasTransparentBackground(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return false
        val stepX = (w / 16).coerceAtLeast(1)
        val stepY = (h / 16).coerceAtLeast(1)
        var total = 0
        var transparent = 0
        var opaque = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val alpha = Color.alpha(bitmap.getPixel(x, y))
                total++
                if (alpha < 128) transparent++ else opaque++
                x += stepX
            }
            y += stepY
        }
        return total > 0 && opaque > 0 && transparent * 100 >= total * 12
    }

    companion object {
        const val MONOCHROME_PACK_ID = "__monochrome__"
    }
}
