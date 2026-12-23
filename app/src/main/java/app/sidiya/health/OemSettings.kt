package app.sidiya.health

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import app.sidiya.R
import app.sidiya.capture.CaptureService

/** Spec §9.1: the system screens setup sends the user to. */
object OemSettings {

    fun openNotificationAccess(context: Context) {
        val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(context, CaptureService::class.java).flattenToString(),
                )
        } else {
            null
        }
        launch(context, detail, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openAppNotifications(context: Context) = launch(
        context,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        appDetails(context),
    )

    /** Android 13+ blocks notification access for an APK installed by hand until it is allowed on this page. */
    fun openAppDetails(context: Context) = launch(context, null, appDetails(context))

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    @SuppressLint("BatteryLife") // Spec §9.1: capture must survive Xiaomi's battery saver.
    fun requestIgnoreBatteryOptimizations(context: Context) {
        launch(
            context,
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
            appDetails(context),
        )
    }

    /** Xiaomi's own battery page ("No restrictions"), separate from Android's setting. */
    fun openXiaomiBattery(context: Context) {
        val page = Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", context.packageName)
            .putExtra("package_label", context.getString(R.string.app_name))
        launch(context, page, appDetails(context))
    }

    /** Xiaomi / HyperOS autostart screen, with the app details page as the fallback. */
    fun openAutostart(context: Context) {
        val miui = Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        )
        launch(context, miui, appDetails(context))
    }

    /** Whether Xiaomi lets the app start by itself. Null when the phone does not say. */
    fun isAutostartAllowed(context: Context): Boolean? {
        if (!isXiaomi) return null
        return runCatching {
            val check = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.java, Int::class.java, String::class.java)
            val mode = check.invoke(context.getSystemService(AppOpsManager::class.java), OP_AUTO_START, Process.myUid(), context.packageName)
            mode as Int == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    val isXiaomi: Boolean
        get() = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
            Build.BRAND.equals("Redmi", ignoreCase = true) || Build.BRAND.equals("POCO", ignoreCase = true)

    /** Xiaomi's private number for the autostart permission. */
    private const val OP_AUTO_START = 10008

    private fun appDetails(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    private fun launch(context: Context, first: Intent?, fallback: Intent) {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (first != null && runCatching { context.startActivity(first.addFlags(flags)) }.isSuccess) return
        runCatching { context.startActivity(fallback.addFlags(flags)) }
    }
}
