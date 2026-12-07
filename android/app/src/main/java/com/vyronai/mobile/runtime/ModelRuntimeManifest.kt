package com.vyronai.mobile.runtime

/**
 * User-supplied, locally stored preflight requirements. A matching hash binds the
 * manifest to these exact model bytes; it does NOT authenticate the publisher.
 */
data class ModelRuntimeManifest(
    val schemaVersion: Int,
    val modelFormat: String,
    val runtimeId: String,
    val modelSha256: String,
    val requirements: RuntimeModelRequirements
)

sealed interface ModelRuntimeManifestParseResult {
    data class Valid(val manifest: ModelRuntimeManifest) : ModelRuntimeManifestParseResult
    data class Invalid(val reason: String) : ModelRuntimeManifestParseResult
}

object ModelRuntimeManifestParser {
    private const val MAX_MANIFEST_CHARS = 16 * 1024
    private val allowedKeys = setOf(
        "schema_version", "model_format", "runtime_id", "model_sha256",
        "minimum_android_api", "supported_abis",
        "minimum_available_ram_bytes", "required_free_storage_bytes"
    )
    private val allowedAbis = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
    private val allowedFormats = setOf("GGUF", "LITERT_LM")
    private val allowedRuntimes = setOf("llama.cpp", "litert-lm")
    private val shaPattern = Regex("^[a-fA-F0-9]{64}$")

    fun parse(text: String, installedModelSha256: String): ModelRuntimeManifestParseResult {
        if (text.length > MAX_MANIFEST_CHARS) return invalid("Manifest exceeds 16 KiB.")
        if (!shaPattern.matches(installedModelSha256)) return invalid("Installed model hash is invalid.")

        val values = linkedMapOf<String, String>()
        text.lineSequence().forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) return@forEachIndexed
            val separator = line.indexOf('=')
            if (separator <= 0) return invalid("Invalid key/value syntax on line ${index + 1}.")
            val key = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            if (key !in allowedKeys) return invalid("Unknown manifest key: $key.")
            if (value.isEmpty()) return invalid("Empty value for $key.")
            if (values.put(key, value) != null) return invalid("Duplicate manifest key: $key.")
        }

        if (values.keys != allowedKeys) {
            val missing = allowedKeys - values.keys
            return invalid("Missing required fields: ${missing.sorted().joinToString()}.")
        }
        val version = values.getValue("schema_version").toIntOrNull()
            ?: return invalid("schema_version must be an integer.")
        if (version != 1) return invalid("Unsupported manifest schema version.")
        val format = values.getValue("model_format").uppercase()
        if (format !in allowedFormats) return invalid("Unsupported model_format.")
        val runtime = values.getValue("runtime_id")
        if (runtime !in allowedRuntimes) return invalid("Unsupported runtime_id.")
        val manifestHash = values.getValue("model_sha256").lowercase()
        if (!shaPattern.matches(manifestHash) || manifestHash != installedModelSha256.lowercase()) {
            return invalid("Manifest model_sha256 does not match the installed model.")
        }

        val api = values.getValue("minimum_android_api").toIntOrNull()
            ?: return invalid("minimum_android_api must be an integer.")
        if (api !in 26..100) return invalid("minimum_android_api is outside the supported range.")
        val abis = values.getValue("supported_abis").split(',').map { it.trim() }.toSet()
        if (abis.isEmpty() || abis.any { it !in allowedAbis }) return invalid("supported_abis contains an unsupported ABI.")
        val ram = values.getValue("minimum_available_ram_bytes").toLongOrNull()
            ?: return invalid("minimum_available_ram_bytes must be an integer.")
        val storage = values.getValue("required_free_storage_bytes").toLongOrNull()
            ?: return invalid("required_free_storage_bytes must be an integer.")
        val maximumBytes = 64L * 1024L * 1024L * 1024L
        // Zero explicitly means the model publisher did not declare this limit.
        // In that case the app does not invent a hardware requirement; native model
        // initialization remains the final compatibility and memory check.
        if (ram !in 0..maximumBytes || storage !in 0..maximumBytes) {
            return invalid("RAM and storage requirements must be between 0 and 64 GiB.")
        }

        return ModelRuntimeManifestParseResult.Valid(
            ModelRuntimeManifest(
                schemaVersion = version,
                modelFormat = format,
                runtimeId = runtime,
                modelSha256 = manifestHash,
                requirements = RuntimeModelRequirements(
                    minimumAndroidApi = api,
                    supportedAbis = abis,
                    minimumAvailableRamBytes = ram,
                    requiredFreeStorageBytes = storage
                )
            )
        )
    }

    private fun invalid(reason: String) =
        ModelRuntimeManifestParseResult.Invalid(reason)
}

enum class RuntimeCompatibilityStatus {
    PREFLIGHT_READY,
    DEVICE_NOT_READY,
    MODEL_INTEGRITY_NOT_VERIFIED
}

data class RuntimeCompatibilityAssessment(
    val status: RuntimeCompatibilityStatus,
    val issues: Set<RuntimeReadinessIssue> = emptySet()
)

object RuntimeCompatibilityEvaluator {
    fun evaluate(
        device: RuntimeDeviceProfile,
        manifest: ModelRuntimeManifest,
        integrity: com.vyronai.mobile.models.ModelAssetVerification
    ): RuntimeCompatibilityAssessment {
        if (integrity != com.vyronai.mobile.models.ModelAssetVerification.VERIFIED) {
            return RuntimeCompatibilityAssessment(RuntimeCompatibilityStatus.MODEL_INTEGRITY_NOT_VERIFIED)
        }
        val readiness = RuntimeReadinessEvaluator.evaluate(device, manifest.requirements)
        return RuntimeCompatibilityAssessment(
            status = if (readiness.ready) RuntimeCompatibilityStatus.PREFLIGHT_READY
                else RuntimeCompatibilityStatus.DEVICE_NOT_READY,
            issues = readiness.issues
        )
    }
}
