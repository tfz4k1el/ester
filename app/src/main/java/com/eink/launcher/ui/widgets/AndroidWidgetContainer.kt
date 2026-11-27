package com.eink.launcher.ui.widgets

import android.appwidget.AppWidgetHostView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.eink.launcher.data.WidgetHostManager
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkTypography
import kotlin.math.roundToInt

@Composable
fun AndroidWidgetContainer(
    widget: WidgetItem,
    hostManager: WidgetHostManager,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    DisposableEffect(widget.appWidgetId) {
        val id = widget.appWidgetId
        if (id >= 0) {
            hostManager.registerLongPress(id) { currentOnLongPress() }
        }
        onDispose {
            if (id >= 0) {
                hostManager.unregisterLongPress(id)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(4.dp)
    ) {
        val wDp = maxWidth.value.roundToInt().coerceAtLeast(40)
        val hDp = maxHeight.value.roundToInt().coerceAtLeast(40)

        val hostView: AppWidgetHostView? = remember(widget.appWidgetId) {
            if (widget.appWidgetId >= 0) {
                hostManager.createHostView(widget.appWidgetId, wDp, hDp)
            } else {
                null
            }
        }

        if (hostView == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EInkText(
                    text = "Widget unavailable (ID ${widget.appWidgetId}). Long-press to remove.",
                    style = EInkTypography.Caption,
                    maxLines = 2
                )
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    FrameLayout(context).apply {
                        (hostView.parent as? ViewGroup)?.removeView(hostView)
                        addView(
                            hostView,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                update = { container ->
                    val current = container.getChildAt(0) as? AppWidgetHostView
                    if (current != null) {
                        hostManager.updateWidgetSize(current, wDp, hDp)
                    }
                }
            )
        }
    }
}
