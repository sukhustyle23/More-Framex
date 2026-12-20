package com.thewayyer.moreframex.engine.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.view.WindowManager
import com.thewayyer.moreframex.domain.DiagnosticMetric
import com.thewayyer.moreframex.domain.MetricAvailability
import java.text.DecimalFormat

/**
 * Collects genuine device metrics from public Android APIs.
 * Never fabricates GPU usage or external game FPS.
 */
object DeviceDiagnosticsCollector {
    private val fmt1 = DecimalFormat("#,##0.0")

    fun collect(context: Context): List<DiagnosticMetric> {
        val metrics = mutableListOf<DiagnosticMetric>()

        metrics.add(
            DiagnosticMetric(
                "cpu_cores", "CPU Cores",
                "${Runtime.getRuntime().availableProcessors()} cores (${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"})",
                MetricAvailability.MEASURED,
                "Reported via Runtime.availableProcessors() and Build.SUPPORTED_ABIS."
            )
        )

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val availMb = memInfo.availMem / (1024.0 * 1024.0)
        val totalMb = memInfo.totalMem / (1024.0 * 1024.0)
        metrics.add(
            DiagnosticMetric(
                "ram", "Memory (RAM)",
                "${fmt1.format(availMb)} MB free / ${fmt1.format(totalMb)} MB",
                MetricAvailability.MEASURED,
                "Measured via ActivityManager.MemoryInfo (lowMemory=${memInfo.lowMemory})."
            )
        )

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        metrics.add(
            DiagnosticMetric(
                "battery_level", "Battery Level",
                if (level >= 0 && scale > 0) "${(level * 100) / scale}%" else "Unavailable",
                if (level >= 0) MetricAvailability.MEASURED else MetricAvailability.UNAVAILABLE,
                "From ACTION_BATTERY_CHANGED."
            )
        )
        metrics.add(
            DiagnosticMetric(
                "battery_temp", "Battery Temperature",
                if (tempTenths != Int.MIN_VALUE) "${fmt1.format(tempTenths / 10.0)} °C" else "Unavailable",
                if (tempTenths != Int.MIN_VALUE) MetricAvailability.MEASURED else MetricAvailability.UNAVAILABLE,
                "Reported via BatteryManager.EXTRA_TEMPERATURE."
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val label = when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "None (Nominal)"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> "Unknown"
            }
            metrics.add(
                DiagnosticMetric(
                    "thermal_status", "Thermal Status", label,
                    MetricAvailability.MEASURED,
                    "Reported via PowerManager.getCurrentThermalStatus() (API 29+)."
                )
            )
        } else {
            metrics.add(
                DiagnosticMetric(
                    "thermal_status", "Thermal Status", "Requires Android 10 (API 29)+",
                    MetricAvailability.UNAVAILABLE,
                    "Current device runs API ${Build.VERSION.SDK_INT}."
                )
            )
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        metrics.add(
            DiagnosticMetric(
                "storage", "Internal Storage",
                "${fmt1.format(freeGb)} GB free / ${fmt1.format(totalGb)} GB",
                MetricAvailability.MEASURED,
                "Measured via StatFs."
            )
        )

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        val refreshRate = wm.defaultDisplay?.refreshRate ?: 0f
        metrics.add(
            DiagnosticMetric(
                "display_hz", "Display Refresh Rate",
                if (refreshRate > 0f) "${fmt1.format(refreshRate)} Hz" else "Unavailable",
                if (refreshRate > 0f) MetricAvailability.MEASURED else MetricAvailability.UNAVAILABLE,
                "Reported via Display.getRefreshRate()."
            )
        )

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val netLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        metrics.add(
            DiagnosticMetric("network", "Network Status", netLabel, MetricAvailability.MEASURED, "Via ConnectivityManager.")
        )

        metrics.add(
            DiagnosticMetric(
                "gpu_usage", "GPU Utilization",
                "Unsupported on Non-Root Android",
                MetricAvailability.UNAVAILABLE,
                "Adreno 505 exposes no public Android API for live GPU utilization without root."
            )
        )
        metrics.add(
            DiagnosticMetric(
                "game_fps", "External Game FPS Injection",
                "Unsupported by Android OS",
                MetricAvailability.UNAVAILABLE,
                "Android forbids injecting frames into another app's rendering pipeline."
            )
        )

        return metrics
    }
}
