package com.vyronai.mobile.runtime

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

/**
 * Raw, non-identifying device capacity values used by the local runtime readiness gate.
 * No serial number, account identifier, location, or network information is collected.
 */
data class RuntimeDeviceMetrics(
    val androidApiLevel: Int,
    val primaryAbi: String,
    val availableRamBytes: Long,
    val availableStorageBytes: Long
)

fun interface RuntimeDeviceMetricsSource {
    fun read(): RuntimeDeviceMetrics
}

class AndroidRuntimeDeviceMetricsSource(
    context: Context
) : RuntimeDeviceMetricsSource {
    private val appContext = context.applicationContext

    override fun read(): RuntimeDeviceMetrics {
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: throw IllegalStateException("Android activity service is unavailable")

        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val filesPath = appContext.filesDir
            ?: throw IllegalStateException("App-private storage is unavailable")
        val storage = StatFs(filesPath.absolutePath)

        return RuntimeDeviceMetrics(
            androidApiLevel = Build.VERSION.SDK_INT,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
            availableRamBytes = memoryInfo.availMem.coerceAtLeast(0L),
            availableStorageBytes = storage.availableBytes.coerceAtLeast(0L)
        )
    }
}

/** Converts platform metrics into the runtime evaluator's stable, platform-neutral profile. */
class RuntimeDeviceProfileCollector(
    private val source: RuntimeDeviceMetricsSource
) {
    fun collect(): RuntimeDeviceProfile {
        val metrics = source.read()
        return RuntimeDeviceProfile(
            androidApiLevel = metrics.androidApiLevel,
            abi = metrics.primaryAbi,
            availableRamBytes = metrics.availableRamBytes,
            availableStorageBytes = metrics.availableStorageBytes
        )
    }
}
