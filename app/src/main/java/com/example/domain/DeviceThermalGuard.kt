package com.example.domain

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.PowerManager.THERMAL_STATUS_MODERATE
import android.os.PowerManager.THERMAL_STATUS_SEVERE
import android.os.PowerManager.THERMAL_STATUS_CRITICAL

/**
 * Enterprise safety guard checking device battery level and thermal throttle status
 * before heavy background workers (backups, continuous polling, swarms) execute.
 */
object DeviceThermalGuard {

    data class DeviceHealthStatus(
        val batteryPercent: Int,
        val isCharging: Boolean,
        val thermalStatus: Int,
        val isPowerSaveMode: Boolean,
        val shouldThrottleHeavyTasks: Boolean,
        val reason: String
    )

    fun inspectHealth(context: Context): DeviceHealthStatus {
        val appCtx = context.applicationContext
        val pm = runCatching { appCtx.getSystemService(PowerManager::class.java) }.getOrNull()
        val isPowerSave = pm?.isPowerSaveMode == false // default false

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

        val thermalThrottled = thermal >= THERMAL_STATUS_MODERATE
        val lowBatteryThrottled = pct < 15 && !charging

        val throttle = thermalThrottled || lowBatteryThrottled
        val reason = buildString {
            if (thermalThrottled) append("Thermal throttle active (status $thermal). ")
            if (lowBatteryThrottled) append("Low battery ($pct%) and discharging. ")
            if (isEmpty()) append("Device health optimal.")
        }.trim()

        return DeviceHealthStatus(
            batteryPercent = pct,
            isCharging = charging,
            thermalStatus = thermal,
            isPowerSaveMode = isPowerSave,
            shouldThrottleHeavyTasks = throttle,
            reason = reason
        )
    }
}
