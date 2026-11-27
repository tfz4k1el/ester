package com.eink.launcher.data

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs

data class InstalledWidgetProvider(
    val providerInfo: AppWidgetProviderInfo,
    val label: String,
    val packageName: String,
    val minColsEstimate: Int,
    val minRowsEstimate: Int
)

/**
 * Custom AppWidgetHostView that reliably intercepts long-press for the row/col resize popup
 * while leaving normal taps and scrolling inside third-party widgets intact.
 */
class EInkAppWidgetHostView(
    context: Context,
    private val onLongPressWidget: () -> Unit
) : AppWidgetHostView(context) {

    private var downX = 0f
    private var downY = 0f
    private var longPressTriggered = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val handlerMain = Handler(Looper.getMainLooper())
    private val longPressRunnable = Runnable {
        longPressTriggered = true
        val now = android.os.SystemClock.uptimeMillis()
        val cancelEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0)
        super.dispatchTouchEvent(cancelEvent)
        cancelEvent.recycle()
        onLongPressWidget()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                longPressTriggered = false
                handlerMain.removeCallbacks(longPressRunnable)
                handlerMain.postDelayed(longPressRunnable, longPressTimeout)
                val handled = super.dispatchTouchEvent(ev)
                if (!handled) {
                    // No child consumed DOWN, so ViewGroup won't receive MOVE/UP/CANCEL.
                    // Cancel timer now so Compose EInkCard handles tap/long-press/swipe cleanly.
                    handlerMain.removeCallbacks(longPressRunnable)
                }
                return handled
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                    handlerMain.removeCallbacks(longPressRunnable)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handlerMain.removeCallbacks(longPressRunnable)
                if (longPressTriggered) {
                    longPressTriggered = false
                    return true
                }
            }
        }
        return if (longPressTriggered) true else super.dispatchTouchEvent(ev)
    }

    override fun onDetachedFromWindow() {
        handlerMain.removeCallbacks(longPressRunnable)
        super.onDetachedFromWindow()
    }
}

class EInkAppWidgetHost(
    context: Context,
    hostId: Int,
    private val longPressResolver: (Int) -> (() -> Unit)
) : AppWidgetHost(context, hostId) {
    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView {
        return EInkAppWidgetHostView(context) {
            longPressResolver(appWidgetId).invoke()
        }
    }
}

class WidgetHostManager(private val context: Context) {

    val appWidgetManager: AppWidgetManager? = runCatching {
        AppWidgetManager.getInstance(context)
    }.getOrNull()

    private val longPressCallbacks = mutableMapOf<Int, () -> Unit>()

    val host: EInkAppWidgetHost = EInkAppWidgetHost(context, HOST_ID) { appWidgetId ->
        { longPressCallbacks[appWidgetId]?.invoke() }
    }

    fun startListening() {
        runCatching { host.startListening() }
    }

    fun stopListening() {
        runCatching { host.stopListening() }
    }

    fun registerLongPress(appWidgetId: Int, callback: () -> Unit) {
        longPressCallbacks[appWidgetId] = callback
    }

    fun unregisterLongPress(appWidgetId: Int) {
        longPressCallbacks.remove(appWidgetId)
    }

    fun cleanupOrphanedIds(activeIds: Set<Int>) {
        runCatching {
            val allocated = host.appWidgetIds
            for (id in allocated) {
                if (id !in activeIds) {
                    deleteId(id)
                }
            }
        }
    }

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun deleteId(appWidgetId: Int) {
        longPressCallbacks.remove(appWidgetId)
        if (appWidgetId >= 0) {
            runCatching { host.deleteAppWidgetId(appWidgetId) }
        }
    }

    fun tryBind(appWidgetId: Int, provider: ComponentName): Boolean {
        val mgr = appWidgetManager ?: return false
        return runCatching {
            mgr.bindAppWidgetIdIfAllowed(appWidgetId, provider)
        }.getOrDefault(false)
    }

    fun createBindIntent(
        appWidgetId: Int,
        provider: ComponentName,
        profile: android.os.UserHandle? = null
    ): Intent {
        return Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            if (profile != null) {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, profile)
            }
        }
    }

    fun getProviderInfo(appWidgetId: Int): AppWidgetProviderInfo? {
        return runCatching { appWidgetManager?.getAppWidgetInfo(appWidgetId) }.getOrNull()
    }

    fun createHostView(appWidgetId: Int, widthDp: Int, heightDp: Int): AppWidgetHostView? {
        val info = getProviderInfo(appWidgetId) ?: return null
        return runCatching {
            val view = host.createView(context, appWidgetId, info)
            view.setAppWidget(appWidgetId, info)
            updateWidgetSize(view, widthDp, heightDp)
            view
        }.getOrNull()
    }

    fun updateWidgetSize(view: AppWidgetHostView, widthDp: Int, heightDp: Int) {
        val w = widthDp.coerceAtLeast(40)
        val h = heightDp.coerceAtLeast(40)
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
        }
        runCatching { view.updateAppWidgetOptions(opts) }
    }

    fun getInstalledProviders(gridCols: Int, gridRows: Int): List<InstalledWidgetProvider> {
        val mgr = appWidgetManager ?: return emptyList()
        val pm = context.packageManager
        val list = runCatching { mgr.installedProviders }.getOrElse { emptyList() }
        return list.map { info ->
            val label = runCatching { info.loadLabel(pm) }.getOrDefault(info.provider.shortClassName)
            val appLabel = runCatching {
                val ai = pm.getApplicationInfo(info.provider.packageName, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrDefault(info.provider.packageName)
            val estCols = ((info.minWidth + 70) / 130).coerceIn(1, gridCols)
            val estRows = ((info.minHeight + 70) / 130).coerceIn(1, gridRows)
            InstalledWidgetProvider(
                providerInfo = info,
                label = "$appLabel — $label",
                packageName = info.provider.packageName,
                minColsEstimate = estCols,
                minRowsEstimate = estRows
            )
        }.sortedBy { it.label.lowercase() }
    }

    companion object {
        const val HOST_ID = 1024
    }
}
