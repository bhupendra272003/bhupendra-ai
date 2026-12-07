package com.vyronai.mobile.runtime

data class RuntimeDeviceProfile(
    val androidApiLevel: Int,
    val abi: String,
    val availableRamBytes: Long,
    val availableStorageBytes: Long
)

data class RuntimeModelRequirements(
    val minimumAndroidApi: Int,
    val supportedAbis: Set<String>,
    val minimumAvailableRamBytes: Long,
    val requiredFreeStorageBytes: Long
)

enum class RuntimeReadinessIssue {
    UNSUPPORTED_ANDROID_VERSION,
    UNSUPPORTED_ABI,
    INSUFFICIENT_AVAILABLE_RAM,
    INSUFFICIENT_FREE_STORAGE
}

data class RuntimeReadiness(
    val ready: Boolean,
    val issues: Set<RuntimeReadinessIssue>
)

object RuntimeReadinessEvaluator {
    fun evaluate(
        device: RuntimeDeviceProfile,
        model: RuntimeModelRequirements
    ): RuntimeReadiness {
        val issues = buildSet {
            if (device.androidApiLevel < model.minimumAndroidApi) {
                add(RuntimeReadinessIssue.UNSUPPORTED_ANDROID_VERSION)
            }
            if (model.supportedAbis.isNotEmpty() && device.abi !in model.supportedAbis) {
                add(RuntimeReadinessIssue.UNSUPPORTED_ABI)
            }
            if (device.availableRamBytes < model.minimumAvailableRamBytes) {
                add(RuntimeReadinessIssue.INSUFFICIENT_AVAILABLE_RAM)
            }
            if (device.availableStorageBytes < model.requiredFreeStorageBytes) {
                add(RuntimeReadinessIssue.INSUFFICIENT_FREE_STORAGE)
            }
        }
        return RuntimeReadiness(ready = issues.isEmpty(), issues = issues)
    }
}
