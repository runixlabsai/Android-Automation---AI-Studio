package com.example.domain

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

/**
 * Checks device battery level, charging state, power-save mode, and thermal throttle status
 * so background workers (backups, continuous polling, fleet sweeps, swarms) automatically defer
 * heavy operations when the device is overheating or running low on battery.
 */
object DeviceThermalGuard {

    data class DeviceHealthStatus(
        val batteryPercent: Int,
        val isCharging: Boolean,
        val thermalStatus: Int,
        val isPowerSaveMode: Boolean,
        val shouldThrottleHeavyTasks: Boolean,
        val thermalLabel: String,
        val reason: String
    )

    fun inspectHealth(context: Context): DeviceHealthStatus {
        val appCtx = context.applicationContext
        val pm = runCatching { appCtx.getSystemService(PowerManager::class.java) }.getOrNull()
        val isPowerSave = pm?.isPowerSaveMode == true

        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        } else {
            PowerManager.THERMAL_STATUS_NONE
        }

        val batteryStatus = runCatching {
            appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 50
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 50

        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        return evaluateStatus(
            batteryPercent = pct,
            isCharging = charging,
            thermalStatus = thermal,
            isPowerSaveMode = isPowerSave
        )
    }

    /**
     * Pure evaluator so thermal/battery/power-save throttling logic is deterministically testable.
     */
    fun evaluateStatus(
        batteryPercent: Int,
        isCharging: Boolean,
        thermalStatus: Int,
        isPowerSaveMode: Boolean
    ): DeviceHealthStatus {
        val pct = batteryPercent.coerceIn(0, 100)
        val thermalLabel = when (thermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Nominal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
            else -> "Status $thermalStatus"
        }
        val thermalThrottled = thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        val lowBatteryThrottled = pct < LOW_BATTERY_THRESHOLD_PCT && !isCharging
        val powerSaveThrottled = isPowerSaveMode && !isCharging

        val throttle = thermalThrottled || lowBatteryThrottled || powerSaveThrottled
        val reason = buildString {
            if (thermalThrottled) append("Thermal throttle active ($thermalLabel). ")
            if (lowBatteryThrottled) append("Low battery ($pct%) and discharging. ")
            if (powerSaveThrottled) append("Power Save mode active while discharging. ")
            if (isEmpty()) append("Device health optimal for scheduled automation.")
        }.trim()

        return DeviceHealthStatus(
            batteryPercent = pct,
            isCharging = isCharging,
            thermalStatus = thermalStatus,
            isPowerSaveMode = isPowerSaveMode,
            shouldThrottleHeavyTasks = throttle,
            thermalLabel = thermalLabel,
            reason = reason
        )
    }

    const val LOW_BATTERY_THRESHOLD_PCT = 15
}
