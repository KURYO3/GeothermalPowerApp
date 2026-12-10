package ua.kpi.practical_example_1.pw6.lab26.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock

// Показники ресурсів пристрою на момент опитування.
data class DeviceResourceSnapshot(
    val cpuPercent: Float = 0f,
    val memoryPercent: Float = 0f,
    val usedRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val batteryPercent: Float = 0f,
    val batteryTempC: Float = 0f,
    val isCharging: Boolean = false,
    val networkPercent: Float = 0f,
    val networkSpeedKbS: Float = 0f,
    val storagePercent: Float = 0f,
    val freeStorageGb: Float = 0f,
    val totalStorageGb: Float = 0f
)

// Зчитує ресурси пристрою через Android API.
class DeviceResourceMonitor(private val context: Context) {

    private var lastCpuTimeMs: Long = Process.getElapsedCpuTime()
    private var lastWallTimeMs: Long = SystemClock.elapsedRealtime()
    private var lastNetworkBytes: Long = currentTotalNetworkBytes()
    private var lastNetTimeMs: Long = SystemClock.elapsedRealtime()

    fun collectSnapshot(): DeviceResourceSnapshot {
        val cpu = readProcessCpuPercent()
        val (memPct, usedRamMb, totalRamMb) = readMemoryStats()
        val (battPct, battTemp, charging) = readBatteryStats()
        val (netPct, netKbS) = readNetworkActivity()
        val (storagePct, freeGb, totalGb) = readStorageStats()

        return DeviceResourceSnapshot(
            cpuPercent = cpu,
            memoryPercent = memPct,
            usedRamMb = usedRamMb,
            totalRamMb = totalRamMb,
            batteryPercent = battPct,
            batteryTempC = battTemp,
            isCharging = charging,
            networkPercent = netPct,
            networkSpeedKbS = netKbS,
            storagePercent = storagePct,
            freeStorageGb = freeGb,
            totalStorageGb = totalGb
        )
    }

    // Оцінює завантаження CPU застосунком за зміною процесорного часу між вимірами.
    private fun readProcessCpuPercent(): Float {
        val nowCpu = Process.getElapsedCpuTime()
        val nowWall = SystemClock.elapsedRealtime()
        val cpuDelta = (nowCpu - lastCpuTimeMs).coerceAtLeast(0L)
        val wallDelta = (nowWall - lastWallTimeMs).coerceAtLeast(1L)

        lastCpuTimeMs = nowCpu
        lastWallTimeMs = nowWall

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val rawPercent = (cpuDelta.toFloat() / (wallDelta * cores).toFloat()) * 100f
        return rawPercent.coerceIn(0f, 100f)
    }

    private fun readMemoryStats(): Triple<Float, Long, Long> {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        val totalMb = (info.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = info.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val pct = ((usedMb.toFloat() / totalMb.toFloat()) * 100f).coerceIn(0f, 100f)
        return Triple(pct, usedMb, totalMb)
    }

    private fun readBatteryStats(): Triple<Float, Float, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) ?: 250
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1

        val pct = if (level >= 0 && scale > 0) (level * 100f / scale).coerceIn(0f, 100f) else 0f
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        return Triple(pct, tempTenths / 10f, charging)
    }

    private fun currentTotalNetworkBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        val tx = TrafficStats.getTotalTxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        return (rx + tx).coerceAtLeast(0L)
    }

    private fun readNetworkActivity(): Pair<Float, Float> {
        val nowBytes = currentTotalNetworkBytes()
        val nowTime = SystemClock.elapsedRealtime()
        val deltaBytes = (nowBytes - lastNetworkBytes).coerceAtLeast(0L)
        val deltaSec = ((nowTime - lastNetTimeMs).coerceAtLeast(100L)) / 1000f

        lastNetworkBytes = nowBytes
        lastNetTimeMs = nowTime

        val speedKbS = (deltaBytes / 1024f) / deltaSec
        // Нормалізація до шкали 0..100% (100% відповідає 512 КБ/с)
        val normalizedPct = ((speedKbS / 512f) * 100f).coerceIn(0f, 100f)
        return normalizedPct to speedKbS
    }

    private fun readStorageStats(): Triple<Float, Float, Float> {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.blockCountLong * stat.blockSizeLong
        val freeBytes = stat.availableBlocksLong * stat.blockSizeLong
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val pct = if (totalBytes > 0L) ((usedBytes.toFloat() / totalBytes.toFloat()) * 100f).coerceIn(0f, 100f) else 0f
        val gbDiv = 1024f * 1024f * 1024f
        return Triple(pct, freeBytes / gbDiv, totalBytes / gbDiv)
    }
}