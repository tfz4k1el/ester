package com.eink.launcher.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class EsterAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val clearDispatchFlag = Runnable { gestureDispatchActive = false }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive service used only to trigger global notification/quick settings panel actions.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        mainHandler.removeCallbacks(clearDispatchFlag)
        gestureDispatchActive = false
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun scheduleClearDispatchFlag(delayMs: Long = 220L) {
        mainHandler.removeCallbacks(clearDispatchFlag)
        mainHandler.postDelayed(clearDispatchFlag, delayMs)
    }

    private fun dispatchStroke(
        x: Float,
        startY: Float,
        endY: Float,
        durationMs: Long,
        onFinished: (completed: Boolean) -> Unit
    ): Boolean {
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onFinished(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onFinished(false)
                }
            },
            mainHandler
        )
    }

    private fun dispatchControlCenterPullDown(statusBarHidden: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * 0.78f
        val endY = (metrics.heightPixels * 0.35f).coerceAtLeast(240f)
        mainHandler.removeCallbacks(clearDispatchFlag)
        gestureDispatchActive = true

        if (!statusBarHidden) {
            val ok = dispatchStroke(x, 1f, endY, 120L) { completed ->
                if (!completed) performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                scheduleClearDispatchFlag()
            }
            if (!ok) gestureDispatchActive = false
            return ok
        }

        // With BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE, the first top-edge stroke reveals the
        // transient status bar; a second stroke right after pulls down the Control Center.
        val peekEndY = (metrics.density * 72f).coerceAtLeast(96f)
        val ok = dispatchStroke(x, 1f, peekEndY, 70L) { completed ->
            if (!completed) {
                performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                scheduleClearDispatchFlag()
                return@dispatchStroke
            }
            mainHandler.postDelayed({
                val pullOk = dispatchStroke(x, 1f, endY, 120L) { pullCompleted ->
                    if (!pullCompleted) performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                    scheduleClearDispatchFlag()
                }
                if (!pullOk) {
                    performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                    scheduleClearDispatchFlag()
                }
            }, 80L)
        }
        if (!ok) gestureDispatchActive = false
        return ok
    }

    companion object {
        @Volatile
        private var instance: EsterAccessibilityService? = null

        @Volatile
        private var gestureDispatchActive: Boolean = false

        fun isEnabled(): Boolean = instance != null

        fun isGestureDispatchActive(): Boolean = gestureDispatchActive

        fun expandPanel(preferControlPanel: Boolean, statusBarHidden: Boolean = false): Boolean {
            val service = instance ?: return false
            if (preferControlPanel) {
                if (service.dispatchControlCenterPullDown(statusBarHidden)) return true
                if (service.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)) return true
            }
            return service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        }
    }
}
