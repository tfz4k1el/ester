package com.eink.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object WidgetPushBus {
    private val _updates = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val updates: SharedFlow<String> = _updates.asSharedFlow()

    fun notifyUpdated(widgetId: String) {
        _updates.tryEmit(widgetId)
    }
}

class WidgetJsonPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UPDATE_WIDGET) return
        val widgetId = intent.getStringExtra(EXTRA_WIDGET_ID)?.trim().orEmpty()
        val jsonPayload = intent.getStringExtra(EXTRA_JSON)?.trim().orEmpty()
        if (widgetId.isBlank() || jsonPayload.isBlank()) return

        val engine = JsonWidgetEngine(context)
        runCatching {
            engine.pushedWidgetFile(widgetId).writeText(jsonPayload)
            WidgetPushBus.notifyUpdated(widgetId)
        }
    }

    companion object {
        const val ACTION_UPDATE_WIDGET = "com.eink.launcher.ACTION_UPDATE_WIDGET"
        const val EXTRA_WIDGET_ID = "widget_id"
        const val EXTRA_JSON = "json"
    }
}
