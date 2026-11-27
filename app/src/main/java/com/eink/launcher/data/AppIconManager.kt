package com.eink.launcher.data

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.eink.launcher.model.IconPackInfo
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

class AppIconManager(private val context: Context) {

    private val bitmapCache = LruCache<String, ImageBitmap>(180)
    private val previewCache = LruCache<String, ImageBitmap>(60)
    private val appFilterCache = ConcurrentHashMap<String, Map<String, String>>()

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
        sizePx: Int = 112
    ): ImageBitmap? {
        if (packageName.isBlank()) return null
        val key = "$iconPackId|$packageName|$activityName"
        bitmapCache.get(key)?.let { return it }

        val monochrome = iconPackId == MONOCHROME_PACK_ID
        val customDrawable = if (iconPackId.isNotBlank() && !monochrome) {
            loadFromIconPack(iconPackId, packageName, activityName)
        } else {
            null
        }
        val drawable = customDrawable ?: loadSystemAppDrawable(packageName, activityName) ?: return null
        val bmp = drawableToBitmap(drawable, sizePx, monochrome)?.asImageBitmap() ?: return null
        bitmapCache.put(key, bmp)
        return bmp
    }

    fun loadWidgetPreview(provider: AppWidgetProviderInfo): ImageBitmap? {
        val key = provider.provider.flattenToString()
        previewCache.get(key)?.let { return it }
        val drawable = runCatching {
            provider.loadPreviewImage(context, 0) ?: provider.loadIcon(context, 0)
        }.getOrNull() ?: return null
        val bmp = drawableToBitmap(drawable, 240, monochrome = false)?.asImageBitmap() ?: return null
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
            val exactKey = "ComponentInfo{$targetPackage/$targetActivity}".lowercase()
            val pkgPrefix = "ComponentInfo{$targetPackage/".lowercase()
            val drawableName = map[exactKey]
                ?: map.entries.firstOrNull { it.key.startsWith(pkgPrefix) }?.value
                ?: return null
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
                collectAppFilterEntries(parser, map)
                parser.close()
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

    private fun drawableToBitmap(drawable: Drawable, targetSize: Int, monochrome: Boolean): Bitmap? {
        return runCatching {
            val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(targetSize) ?: targetSize
            val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(targetSize) ?: targetSize
            val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(raw)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            if (!monochrome) return raw

            val mono = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val monoCanvas = Canvas(mono)
            val paint = Paint().apply {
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
                colorFilter = ColorMatrixColorFilter(sat)
            }
            monoCanvas.drawBitmap(raw, 0f, 0f, paint)
            raw.recycle()
            mono
        }.getOrNull()
    }

    companion object {
        const val MONOCHROME_PACK_ID = "__monochrome__"
    }
}
