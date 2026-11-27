package com.eink.launcher.data

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.eink.launcher.model.QuickTileStatus
import com.eink.launcher.model.QuickTileType
import kotlin.math.roundToInt

object QuickTileHelper {

    fun readStatus(context: Context, type: QuickTileType): QuickTileStatus {
        return when (type) {
            QuickTileType.WIFI -> {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                val on = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                QuickTileStatus(active = on, stateText = if (on) "ON" else "OFF")
            }
            QuickTileType.BLUETOOTH -> {
                val enabled = runCatching {
                    val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                    bm?.adapter?.isEnabled == true
                }.getOrNull()
                when (enabled) {
                    true -> QuickTileStatus(active = true, stateText = "ON")
                    false -> QuickTileStatus(active = false, stateText = "OFF")
                    null -> QuickTileStatus(active = false, stateText = "Open")
                }
            }
            QuickTileType.BRIGHTNESS -> {
                val level = runCatching {
                    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
                }.getOrDefault(128)
                val pct = ((level / 255f) * 100f).roundToInt().coerceIn(0, 100)
                QuickTileStatus(active = pct > 0, stateText = "$pct%")
            }
            QuickTileType.AIRPLANE_MODE -> {
                val on = runCatching {
                    Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
                }.getOrDefault(false)
                QuickTileStatus(active = on, stateText = if (on) "ON" else "OFF")
            }
            QuickTileType.DO_NOT_DISTURB -> {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                val filter = runCatching { nm?.currentInterruptionFilter }.getOrNull()
                val on = filter != null && filter != NotificationManager.INTERRUPTION_FILTER_ALL
                QuickTileStatus(active = on, stateText = if (on) "ON" else "OFF")
            }
            QuickTileType.VOLUME -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val mode = runCatching { am?.ringerMode }.getOrNull()
                val label = when (mode) {
                    AudioManager.RINGER_MODE_SILENT -> "Silent"
                    AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                    else -> "Normal"
                }
                QuickTileStatus(active = mode == AudioManager.RINGER_MODE_NORMAL, stateText = label)
            }
            QuickTileType.AUTO_ROTATE -> {
                val on = runCatching {
                    Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                }.getOrDefault(false)
                QuickTileStatus(active = on, stateText = if (on) "ON" else "OFF")
            }
            QuickTileType.BATTERY_SAVER -> {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val pct = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100 }
                    .getOrDefault(100).coerceIn(0, 100)
                QuickTileStatus(active = pct > 20, stateText = "$pct%")
            }
            QuickTileType.SETTINGS -> QuickTileStatus(active = false, stateText = "Open")
        }
    }

    fun readAllStatuses(context: Context): Map<QuickTileType, QuickTileStatus> {
        return QuickTileType.entries.associateWith { readStatus(context, it) }
    }

    fun triggerTileAction(context: Context, type: QuickTileType) {
        val intent = when (type) {
            QuickTileType.WIFI -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
            }
            QuickTileType.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            QuickTileType.BRIGHTNESS -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            QuickTileType.AIRPLANE_MODE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            QuickTileType.DO_NOT_DISTURB -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_VOLUME)
                } else {
                    Intent(Settings.ACTION_SOUND_SETTINGS)
                }
            }
            QuickTileType.VOLUME -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_VOLUME)
                } else {
                    Intent(Settings.ACTION_SOUND_SETTINGS)
                }
            }
            QuickTileType.AUTO_ROTATE -> {
                if (Settings.System.canWrite(context)) {
                    val current = runCatching {
                        Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
                    }.getOrDefault(0)
                    runCatching {
                        Settings.System.putInt(
                            context.contentResolver,
                            Settings.System.ACCELEROMETER_ROTATION,
                            if (current == 1) 0 else 1
                        )
                    }
                    return
                }
                Intent(Settings.ACTION_DISPLAY_SETTINGS)
            }
            QuickTileType.BATTERY_SAVER -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            QuickTileType.SETTINGS -> Intent(Settings.ACTION_SETTINGS)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            runCatching { context.startActivity(fallback) }
        }
    }
}
