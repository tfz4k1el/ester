package com.eink.launcher.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.DeviceStatus
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DeviceImageEntry(
    val uri: Uri,
    val displayName: String,
    val filePath: String
)

class AppRepository(private val context: Context) {

    fun loadLaunchableApps(): List<AppEntry> {
        val myPkg = context.packageName
        val apps = mutableListOf<AppEntry>()
        val launcherApps = runCatching {
            context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        }.getOrNull()
        if (launcherApps != null) {
            runCatching {
                val list = launcherApps.getActivityList(null, Process.myUserHandle())
                for (info in list) {
                    val pkg = info.applicationInfo.packageName
                    if (pkg == myPkg) continue
                    apps += AppEntry(
                        label = info.label?.toString().orEmpty().ifBlank { pkg },
                        packageName = pkg,
                        activityName = info.componentName.className
                    )
                }
            }
        }
        if (apps.isEmpty()) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrElse { emptyList() }
            for (ri in resolved) {
                val pkg = ri.activityInfo.packageName
                if (pkg == myPkg) continue
                apps += AppEntry(
                    label = ri.loadLabel(pm).toString().ifBlank { pkg },
                    packageName = pkg,
                    activityName = ri.activityInfo.name
                )
            }
        }
        return apps
            .distinctBy { "${it.packageName}/${it.activityName}" }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    fun launchApp(packageName: String, activityName: String = ""): Boolean {
        val intent = runCatching { context.packageManager.getLaunchIntentForPackage(packageName) }.getOrNull()
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        val launcherApps = runCatching {
            context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        }.getOrNull()
        if (launcherApps != null) {
            val targetActivity = activityName.ifBlank {
                runCatching {
                    launcherApps.getActivityList(packageName, Process.myUserHandle())
                        .firstOrNull()?.componentName?.className
                }.getOrNull().orEmpty()
            }
            if (targetActivity.isNotBlank()) {
                return runCatching {
                    launcherApps.startMainActivity(
                        ComponentName(packageName, targetActivity),
                        Process.myUserHandle(),
                        null,
                        null
                    )
                    true
                }.getOrDefault(false)
            }
        }
        return false
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        runCatching { context.startActivity(intent) }
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openSystemSettings() {
        val intent = Intent(Settings.ACTION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { context.startActivity(intent) }
    }

    fun isDefaultLauncher(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    return@runCatching rm.isRoleHeld(RoleManager.ROLE_HOME)
                }
            }
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val res = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            res?.activityInfo?.packageName == context.packageName
        }.getOrDefault(false)
    }

    fun buildDefaultLauncherIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
    }

    fun openDefaultAppsSettings() {
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) return
        }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        runCatching { context.startActivity(intent) }
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val candidates = listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                },
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            )
            for (intent in candidates) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) return
            }
        }
        openAppInfo(context.packageName)
    }

    @Suppress("DEPRECATION")
    fun hasUsageStatsAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        if (!runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
            openSystemSettings()
        }
    }

    fun isPackageInstalled(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    fun getAppLabel(packageName: String): String {
        if (packageName.isBlank()) return ""
        return runCatching {
            val ai = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(packageName)
    }

    fun findInstalledKoreaderPackage(): String? {
        return listOf("org.koreader.launcher", "org.koreader.launcher.fdroid")
            .firstOrNull { isPackageInstalled(it) }
    }

    fun findInstalledDefaultReaderPackage(): String? {
        return findInstalledKoreaderPackage()
            ?: if (isPackageInstalled("com.onyx.kreader")) "com.onyx.kreader" else null
    }

    fun openBookFile(filePath: String, preferredPackage: String = ""): Boolean {
        val file = filePath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (file != null && file.exists() && file.isFile) {
            val ext = file.extension.lowercase(Locale.ROOT)
            val mime = BOOK_MIME_TYPES[ext] ?: "*/*"
            val contentUri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull() ?: Uri.fromFile(file)

            val targetPkg = preferredPackage.takeIf { isPackageInstalled(it) }
                ?: findInstalledDefaultReaderPackage()
            if (targetPkg != null) {
                val targeted = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, mime)
                    setPackage(targetPkg)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION or
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                if (runCatching { context.startActivity(targeted); true }.getOrDefault(false)) {
                    return true
                }
            }
            val generic = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mime)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            if (runCatching { context.startActivity(generic); true }.getOrDefault(false)) {
                return true
            }
        }
        val fallbackPkg = preferredPackage.takeIf { isPackageInstalled(it) }
            ?: findInstalledDefaultReaderPackage()
        return if (fallbackPkg != null) launchApp(fallbackPkg) else false
    }

    fun openCalendarApp(): Boolean {
        val selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        if (runCatching { context.startActivity(selector); true }.getOrDefault(false)) {
            return true
        }
        val viewCal = Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        if (runCatching { context.startActivity(viewCal); true }.getOrDefault(false)) {
            return true
        }
        val knownPackages = listOf(
            "com.onyx.android.calendar",
            "com.google.android.calendar",
            "com.android.calendar",
            "org.fossify.calendar",
            "com.simplemobiletools.calendar.pro"
        )
        return knownPackages.any { isPackageInstalled(it) && launchApp(it) }
    }

    fun openClockApp(): Boolean {
        val candidates = listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_ALARM)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) return true
        }
        val knownPackages = listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.onyx.clock"
        )
        return knownPackages.any { isPackageInstalled(it) && launchApp(it) }
    }

    companion object {
        private val BOOK_MIME_TYPES = mapOf(
            "epub" to "application/epub+zip",
            "pdf" to "application/pdf",
            "mobi" to "application/x-mobipocket-ebook",
            "azw" to "application/vnd.amazon.ebook",
            "azw3" to "application/vnd.amazon.ebook",
            "fb2" to "application/x-fb2",
            "txt" to "text/plain",
            "djvu" to "image/vnd.djvu",
            "cbz" to "application/x-cbz",
            "cbr" to "application/x-cbr",
            "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "doc" to "application/msword",
            "rtf" to "application/rtf"
        )
    }

    fun queryDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "file" } ?: "file"
    }

    fun copyUriToInternalDir(uri: Uri, subDir: String, desiredName: String? = null): File? {
        var target: File? = null
        return runCatching {
            val dir = File(context.filesDir, subDir).apply { if (!exists()) mkdirs() }
            val sanitized = (desiredName ?: queryDisplayName(uri))
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trim('.')
                .ifBlank { "file_${System.currentTimeMillis()}" }
            val boundedName = if (sanitized.length > 100) {
                val dot = sanitized.lastIndexOf('.')
                val ext = if (dot in 1 until sanitized.length - 1) sanitized.substring(dot).take(12) else ""
                sanitized.take(100 - ext.length) + ext
            } else {
                sanitized
            }
            val dest = File(dir, "${System.currentTimeMillis()}_$boundedName")
            target = dest
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: run {
                dest.delete()
                return null
            }
            if (dest.length() <= 0L) {
                dest.delete()
                null
            } else {
                dest
            }
        }.onFailure {
            runCatching { target?.delete() }
        }.getOrNull()
    }

    fun hasImageReadPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun imageReadPermissionName(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun loadDeviceImages(limit: Int = 120): List<DeviceImageEntry> {
        val results = mutableListOf<DeviceImageEntry>()
        runCatching {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.SIZE
            )
            val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                while (cursor.moveToNext() && results.size < limit) {
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 1L
                    if (size <= 0L) continue
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty().ifBlank { "image_$id.jpg" } else "image_$id.jpg"
                    val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    results += DeviceImageEntry(uri = uri, displayName = name, filePath = path)
                }
            }
        }
        return results
    }

    fun readDeviceStatus(): DeviceStatus {
        val now = LocalDateTime.now()
        val timeFmt = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)
        val clock24Fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        val dateFmt = DateTimeFormatter.ofPattern("MM-dd EEE", Locale.US)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val net = cm?.activeNetwork
        val caps = if (net != null) cm.getNetworkCapabilities(net) else null
        val wifiOn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        return DeviceStatus(
            timeText = now.format(timeFmt),
            clock24Text = now.format(clock24Fmt),
            dateShortText = now.format(dateFmt),
            todayIso = now.toLocalDate().toString(),
            batteryPercent = pct.coerceIn(0, 100),
            isCharging = charging,
            wifiConnected = wifiOn
        )
    }

    fun isFontUriOrFile(uri: Uri, displayName: String, copiedFile: File): Boolean {
        val lower = displayName.lowercase(Locale.ROOT)
        val mime = runCatching { context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
        val looksLikeFontMeta = lower.endsWith(".ttf") || lower.endsWith(".otf") || mime.contains("font")
        val hasFontMagic = runCatching {
            copiedFile.inputStream().use { input ->
                val header = ByteArray(4)
                if (input.read(header) < 4) return@use false
                val b0 = header[0].toInt() and 0xFF
                val b1 = header[1].toInt() and 0xFF
                val b2 = header[2].toInt() and 0xFF
                val b3 = header[3].toInt() and 0xFF
                val tag = String(header, Charsets.US_ASCII)
                (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
                    tag == "OTTO" ||
                    tag == "true" ||
                    tag == "ttcf"
            }
        }.getOrDefault(false)
        if (!looksLikeFontMeta && !hasFontMagic) return false
        return hasFontMagic && runCatching { Typeface.createFromFile(copiedFile) }.getOrNull() != null
    }

    fun isSystemPackage(packageName: String): Boolean {
        return runCatching {
            val ai = context.packageManager.getApplicationInfo(packageName, 0)
            (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
        }.getOrDefault(false)
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotificationsPanel(
        preferControlPanel: Boolean = true,
        statusBarHidden: Boolean = false
    ): Boolean {
        if (EsterAccessibilityService.expandPanel(preferControlPanel, statusBarHidden)) return true
        val service = runCatching { context.getSystemService("statusbar") }.getOrNull() ?: return false
        val statusBarManager = runCatching { Class.forName("android.app.StatusBarManager") }.getOrNull() ?: return false
        val attempts: List<() -> Unit> = if (preferControlPanel) {
            listOf(
                {
                    val m = statusBarManager.getMethod("expandSettingsPanel")
                    m.isAccessible = true
                    m.invoke(service)
                },
                {
                    val m = statusBarManager.getMethod("expandSettingsPanel", String::class.java)
                    m.isAccessible = true
                    m.invoke(service, null)
                },
                {
                    val m = statusBarManager.getMethod("expandNotificationsPanel")
                    m.isAccessible = true
                    m.invoke(service)
                }
            )
        } else {
            listOf(
                {
                    val m = statusBarManager.getMethod("expandNotificationsPanel")
                    m.isAccessible = true
                    m.invoke(service)
                },
                {
                    val m = statusBarManager.getMethod("expandSettingsPanel")
                    m.isAccessible = true
                    m.invoke(service)
                }
            )
        }
        return attempts.any { call -> runCatching { call() }.isSuccess }
    }
}
