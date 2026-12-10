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
    INVALID_DEVICE_PROFILE,
    INVALID_MODEL_REQUIREMENTS,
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
        val invalidDevice = device.androidApiLevel <= 0 ||
            device.abi.isBlank() ||
            device.availableRamBytes < 0L ||
            device.availableStorageBytes < 0L
        val invalidModel = model.minimumAndroidApi <= 0 ||
            model.supportedAbis.any { it.isBlank() } ||
            model.minimumAvailableRamBytes <= 0L ||
            model.requiredFreeStorageBytes < 0L

        if (invalidDevice || invalidModel) {
            val invalidIssues = buildSet {
                if (invalidDevice) add(RuntimeReadinessIssue.INVALID_DEVICE_PROFILE)
                if (invalidModel) add(RuntimeReadinessIssue.INVALID_MODEL_REQUIREMENTS)
            }
            return RuntimeReadiness(ready = false, issues = invalidIssues)
        }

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
