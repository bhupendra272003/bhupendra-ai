package com.vyronai.mobile.runtime

data class RuntimeDeviceProfile(
    val androidApiLevel: Int,
    val abi: String,
    val availableRamBytes: Long,
    val availableStorageBytes: Long,
    /** All ABIs supported by the device, including secondary compatible ABIs. */
    val supportedAbis: Set<String> = setOf(abi)
) {
    init {
        require(androidApiLevel >= 1) { "androidApiLevel must be positive" }
        require(abi.isNotBlank()) { "abi must not be blank" }
        require(supportedAbis.isNotEmpty() && supportedAbis.none { it.isBlank() }) {
            "supportedAbis must contain at least one non-blank ABI"
        }
        require(abi in supportedAbis) { "primary abi must be included in supportedAbis" }
        require(availableRamBytes >= 0) { "availableRamBytes cannot be negative" }
        require(availableStorageBytes >= 0) { "availableStorageBytes cannot be negative" }
    }
}

data class RuntimeModelRequirements(
    val minimumAndroidApi: Int,
    val supportedAbis: Set<String>,
    val minimumAvailableRamBytes: Long,
    val requiredFreeStorageBytes: Long
) {
    init {
        require(minimumAndroidApi >= 1) { "minimumAndroidApi must be positive" }
        require(supportedAbis.none { it.isBlank() }) { "supportedAbis cannot contain blank values" }
        require(minimumAvailableRamBytes >= 0) { "minimumAvailableRamBytes cannot be negative" }
        require(requiredFreeStorageBytes >= 0) { "requiredFreeStorageBytes cannot be negative" }
    }
}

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
            if (model.supportedAbis.isNotEmpty() &&
                device.supportedAbis.intersect(model.supportedAbis).isEmpty()
            ) {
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
