package com.thewayyer.moreframex.engine.xengine

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

/**
 * X-Thermal: Reads real Android thermal status (API 29+) and battery temperature
 * and computes adaptive cooldown delays & worker caps so long exports do not overheat.
 */
object XThermal {

    enum class ThermalSeverity(val label: String) {
        NOMINAL("Nominal"),
        LIGHT("Light"),
        MODERATE("Moderate"),
        SEVERE("Severe"),
        CRITICAL("Critical"),
        UNAVAILABLE("Unavailable")
    }

    data class ThermalSnapshot(
        val severity: ThermalSeverity,
        val statusLabel: String,
        val batteryTempC: Float?,
        val throttleDelayMs: Long,
        val recommendedWorkers: Int,
        val shouldPause: Boolean
    )

    fun read(context: Context, safeGuardEnabled: Boolean = true): ThermalSnapshot {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tempTenths != Int.MIN_VALUE) tempTenths / 10f else null

        val severity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalSeverity.NOMINAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalSeverity.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalSeverity.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE -> ThermalSeverity.SEVERE
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalSeverity.CRITICAL
                else -> inferFromBatteryTemp(tempC)
            }
        } else {
            inferFromBatteryTemp(tempC)
        }

        return computePolicy(severity, tempC, cores, safeGuardEnabled)
    }

    fun inferFromBatteryTemp(tempC: Float?): ThermalSeverity = when {
        tempC == null -> ThermalSeverity.UNAVAILABLE
        tempC >= 46f -> ThermalSeverity.CRITICAL
        tempC >= 42f -> ThermalSeverity.SEVERE
        tempC >= 39f -> ThermalSeverity.MODERATE
        tempC >= 36f -> ThermalSeverity.LIGHT
        else -> ThermalSeverity.NOMINAL
    }

    /** Pure policy mapping for JVM unit testing. */
    fun computePolicy(
        severity: ThermalSeverity,
        batteryTempC: Float?,
        availableCores: Int,
        safeGuardEnabled: Boolean
    ): ThermalSnapshot {
        val cores = availableCores.coerceAtLeast(1)
        if (!safeGuardEnabled) {
            return ThermalSnapshot(
                severity = severity,
                statusLabel = severity.label,
                batteryTempC = batteryTempC,
                throttleDelayMs = 0L,
                recommendedWorkers = cores.coerceAtMost(8),
                shouldPause = false
            )
        }
        return when (severity) {
            ThermalSeverity.NOMINAL, ThermalSeverity.UNAVAILABLE -> ThermalSnapshot(
                severity, severity.label, batteryTempC,
                throttleDelayMs = 0L,
                recommendedWorkers = cores.coerceAtMost(8),
                shouldPause = false
            )
            ThermalSeverity.LIGHT -> ThermalSnapshot(
                severity, severity.label, batteryTempC,
                throttleDelayMs = 4L,
                recommendedWorkers = (cores - 1).coerceIn(1, 6),
                shouldPause = false
            )
            ThermalSeverity.MODERATE -> ThermalSnapshot(
                severity, severity.label, batteryTempC,
                throttleDelayMs = 15L,
                recommendedWorkers = (cores / 2).coerceIn(1, 4),
                shouldPause = false
            )
            ThermalSeverity.SEVERE -> ThermalSnapshot(
                severity, severity.label, batteryTempC,
                throttleDelayMs = 45L,
                recommendedWorkers = 2.coerceAtMost(cores),
                shouldPause = false
            )
            ThermalSeverity.CRITICAL -> ThermalSnapshot(
                severity, severity.label, batteryTempC,
                throttleDelayMs = 150L,
                recommendedWorkers = 1,
                shouldPause = true
            )
        }
    }
}
