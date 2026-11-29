package com.eink.launcher.ui.theme

import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.model.LauncherThemeSettings
import java.io.File

object EInkColors {
    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF000000)
    // Pure grayscale step only for subtle secondary metadata when needed on e-ink
    val DarkGray = Color(0xFF222222)
    val MidGray = Color(0xFF555555)
    val LightGray = Color(0xFFE5E5E5)
}

object EInkShapes {
    val CardCorner = RoundedCornerShape(3.dp)
    val SmallBoxCorner = RoundedCornerShape(2.dp)
    val CardBorder = BorderStroke(1.5.dp, EInkColors.Black)
    val ThinBorder = BorderStroke(1.dp, EInkColors.Black)
}

data class DynamicEInkShapes(
    val cardCorner: RoundedCornerShape = EInkShapes.CardCorner,
    val smallBoxCorner: RoundedCornerShape = EInkShapes.SmallBoxCorner,
    val cardBorder: BorderStroke = EInkShapes.CardBorder,
    val thinBorder: BorderStroke = EInkShapes.ThinBorder
)

private val SharedGrayscaleColorFilter: ColorFilter =
    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

data class EInkThemeConfig(
    val textScale: Float = 1.0f,
    val iconSizeDp: Int = 44,
    val cornerRadiusDp: Int = 3,
    val fontFamily: FontFamily? = null,
    val transparentWidgetBackground: Boolean = false,
    val globalGrayscale: Boolean = true,
    val grayscaleFilter: ColorFilter? = SharedGrayscaleColorFilter
)

val LocalEInkThemeConfig = staticCompositionLocalOf { EInkThemeConfig() }
val LocalEInkShapes = staticCompositionLocalOf { DynamicEInkShapes() }

object EInkTypography {
    val DisplayClock = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        color = EInkColors.Black
    )
    val HeaderTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        color = EInkColors.Black
    )
    val CardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = EInkColors.Black
    )
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = EInkColors.Black
    )
    val Caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        color = EInkColors.DarkGray
    )
    val Mono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        color = EInkColors.Black
    )
}

/**
 * Zero-animation indication so tapping buttons/cards on e-ink produces no fade/ripple ghosting.
 */
object NoIndication : IndicationNodeFactory {
    private class NoIndicationNode : Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() {
            drawContent()
        }
    }

    override fun create(interactionSource: InteractionSource): DelegatableNode = NoIndicationNode()

    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

fun resolveFontFamily(customFontPath: String, customFontName: String): FontFamily? {
    if (customFontPath.isNotBlank()) {
        val file = File(customFontPath)
        if (file.exists() && file.canRead()) {
            val tf = runCatching { Typeface.createFromFile(file) }.getOrNull()
            if (tf != null) return FontFamily(tf)
        }
    }
    return when (customFontName) {
        "Serif" -> FontFamily.Serif
        "Monospace" -> FontFamily.Monospace
        else -> null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EInkTheme(
    settings: LauncherThemeSettings = LauncherThemeSettings(),
    content: @Composable () -> Unit
) {
    val radius = settings.cornerRadiusDp.coerceIn(0, 20)
    val smallRadius = ((radius * 2) / 3).coerceIn(0, 14)
    val shapes = remember(radius) {
        DynamicEInkShapes(
            cardCorner = RoundedCornerShape(radius.dp),
            smallBoxCorner = RoundedCornerShape(smallRadius.dp),
            cardBorder = EInkShapes.CardBorder,
            thinBorder = EInkShapes.ThinBorder
        )
    }
    val fontFamily = remember(settings.customFontPath, settings.customFontName) {
        resolveFontFamily(settings.customFontPath, settings.customFontName)
    }
    val themeConfig = remember(settings, fontFamily) {
        EInkThemeConfig(
            textScale = settings.textScale.coerceIn(0.75f, 1.5f),
            iconSizeDp = settings.iconSizeDp.coerceIn(28, 72),
            cornerRadiusDp = radius,
            fontFamily = fontFamily,
            transparentWidgetBackground = settings.transparentWidgetBackground,
            globalGrayscale = settings.globalGrayscale,
            grayscaleFilter = if (settings.globalGrayscale) SharedGrayscaleColorFilter else null
        )
    }

    CompositionLocalProvider(
        LocalIndication provides NoIndication,
        LocalOverscrollConfiguration provides null,
        LocalEInkShapes provides shapes,
        LocalEInkThemeConfig provides themeConfig
    ) {
        content()
    }
}
