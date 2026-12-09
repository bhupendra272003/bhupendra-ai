package com.vyronai.mobile.runtime

/**
 * Describes the runtime capabilities required by a model.
 *
 * This is metadata validation only. It does not load a model, discover an
 * installed native runtime, or establish that a model is trustworthy.
 */
data class ModelRuntimeManifest(
    val runtimeId: String,
    val minimumRuntimeVersion: String,
    val modelFormat: String,
    val deviceRequirements: RuntimeModelRequirements,
) {
    init {
        require(runtimeId.isNotBlank()) { "runtimeId must not be blank" }
        require(modelFormat.isNotBlank()) { "modelFormat must not be blank" }
        require(RuntimeVersion.parse(minimumRuntimeVersion) != null) {
            "minimumRuntimeVersion must be a dotted numeric version"
        }
    }
}

/** Capabilities reported by a concrete runtime adapter. */
data class RuntimeDescriptor(
    val runtimeId: String,
    val version: String,
    val supportedModelFormats: Set<String>,
) {
    init {
        require(runtimeId.isNotBlank()) { "runtimeId must not be blank" }
        require(supportedModelFormats.none { it.isBlank() }) {
            "supportedModelFormats cannot contain blank values"
        }
        require(RuntimeVersion.parse(version) != null) {
            "version must be a dotted numeric version"
        }
    }
}

enum class RuntimeCompatibilityIssue {
    RUNTIME_ID_MISMATCH,
    RUNTIME_VERSION_TOO_OLD,
    UNSUPPORTED_MODEL_FORMAT,
    UNSUPPORTED_ANDROID_VERSION,
    UNSUPPORTED_ABI,
    INSUFFICIENT_AVAILABLE_RAM,
    INSUFFICIENT_FREE_STORAGE,
}

data class RuntimeCompatibility(
    val compatible: Boolean,
    val issues: Set<RuntimeCompatibilityIssue>,
)

/**
 * Compares declared model requirements with an adapter descriptor and a
 * measured device profile. It never selects, downloads, or starts a runtime.
 */
object RuntimeCompatibilityEvaluator {
    fun evaluate(
        manifest: ModelRuntimeManifest,
        runtime: RuntimeDescriptor,
        device: RuntimeDeviceProfile,
    ): RuntimeCompatibility {
        val issues = buildSet {
            if (!manifest.runtimeId.equals(runtime.runtimeId, ignoreCase = true)) {
                add(RuntimeCompatibilityIssue.RUNTIME_ID_MISMATCH)
            }
            val actualVersion = RuntimeVersion.parse(runtime.version)
            val minimumVersion = RuntimeVersion.parse(manifest.minimumRuntimeVersion)
            if (actualVersion != null && minimumVersion != null &&
                actualVersion < minimumVersion
            ) {
                add(RuntimeCompatibilityIssue.RUNTIME_VERSION_TOO_OLD)
            }
            if (manifest.modelFormat !in runtime.supportedModelFormats) {
                add(RuntimeCompatibilityIssue.UNSUPPORTED_MODEL_FORMAT)
            }

            val readiness = RuntimeReadinessEvaluator.evaluate(device, manifest.deviceRequirements)
            readiness.issues.forEach { issue ->
                add(
                    when (issue) {
                        RuntimeReadinessIssue.UNSUPPORTED_ANDROID_VERSION ->
                            RuntimeCompatibilityIssue.UNSUPPORTED_ANDROID_VERSION
                        RuntimeReadinessIssue.UNSUPPORTED_ABI ->
                            RuntimeCompatibilityIssue.UNSUPPORTED_ABI
                        RuntimeReadinessIssue.INSUFFICIENT_AVAILABLE_RAM ->
                            RuntimeCompatibilityIssue.INSUFFICIENT_AVAILABLE_RAM
                        RuntimeReadinessIssue.INSUFFICIENT_FREE_STORAGE ->
                            RuntimeCompatibilityIssue.INSUFFICIENT_FREE_STORAGE
                    }
                )
            }
        }
        return RuntimeCompatibility(compatible = issues.isEmpty(), issues = issues)
    }
}

/** Numeric dotted versions, compared component-by-component (1.10 > 1.9). */
internal data class RuntimeVersion private constructor(
    private val components: List<Int>,
) : Comparable<RuntimeVersion> {
    override fun compareTo(other: RuntimeVersion): Int {
        val count = maxOf(components.size, other.components.size)
        for (index in 0 until count) {
            val left = components.getOrElse(index) { 0 }
            val right = other.components.getOrElse(index) { 0 }
            if (left != right) return left.compareTo(right)
        }
        return 0
    }

    companion object {
        private val VERSION_PATTERN = Regex("^[0-9]+(?:\\.[0-9]+)*$")

        fun parse(value: String): RuntimeVersion? {
            if (!VERSION_PATTERN.matches(value)) return null
            val components = value.split('.').map { it.toIntOrNull() ?: return null }
            return RuntimeVersion(components)
        }
    }
}
