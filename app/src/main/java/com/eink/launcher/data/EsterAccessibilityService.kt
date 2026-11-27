package com.eink.launcher.data

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class EsterAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive service used only to trigger global notification/quick settings panel actions.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: EsterAccessibilityService? = null

        fun isEnabled(): Boolean = instance != null

        fun expandPanel(preferControlPanel: Boolean): Boolean {
            val service = instance ?: return false
            if (preferControlPanel) {
                if (service.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)) return true
            }
            return service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        }
    }
}
