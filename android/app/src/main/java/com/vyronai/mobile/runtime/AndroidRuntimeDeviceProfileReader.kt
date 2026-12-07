package com.vyronai.mobile.runtime

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

/**
 * Reads a point-in-time device snapshot for model preflight checks.
 * Available RAM is volatile and must be sampled again immediately before model loading.
 */
object AndroidRuntimeDeviceProfileReader {
    fun read(context: Context): RuntimeDeviceProfile {
        val appContext = context.applicationContext
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        val storage = StatFs(appContext.filesDir.absolutePath)

        return RuntimeDeviceProfile(
            androidApiLevel = Build.VERSION.SDK_INT,
            abi = primaryAbi(Build.SUPPORTED_ABIS.toList()),
            availableRamBytes = memoryInfo.availMem.coerceAtLeast(0L),
            availableStorageBytes = storage.availableBytes.coerceAtLeast(0L)
        )
    }

    internal fun primaryAbi(supportedAbis: List<String>): String =
        supportedAbis.firstOrNull().orEmpty()
}
