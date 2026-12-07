package com.vyronai.mobile.inference

import com.vyronai.mobile.models.ModelAssetCatalog
import com.vyronai.mobile.models.ModelAssetMetadata
import com.vyronai.mobile.models.ModelAssetVerification
import com.vyronai.mobile.runtime.AndroidRuntimeDeviceMetricsSource
import com.vyronai.mobile.runtime.ModelRuntimeManifest
import com.vyronai.mobile.runtime.ModelRuntimeManifestParseResult
import com.vyronai.mobile.runtime.ModelRuntimeManifestParser
import com.vyronai.mobile.runtime.RuntimeCompatibilityEvaluator
import com.vyronai.mobile.runtime.RuntimeCompatibilityStatus
import com.vyronai.mobile.runtime.RuntimeDeviceProfileCollector
import com.vyronai.mobile.runtime.RuntimeDeviceMetricsSource
import java.io.File

sealed interface ModelRuntimeActivationResult {
    data class Activated(
        val manifest: ModelRuntimeManifest,
        val modelFile: File,
        val provider: LiteRtLmInferenceProvider
    ) : ModelRuntimeActivationResult

    data class Rejected(val reason: String) : ModelRuntimeActivationResult
}

/**
 * The single gate between imported model bytes and native runtime construction.
 * The manifest is supplied explicitly and is never treated as publisher-authenticated.
 */
class ModelRuntimeActivationService(
    modelsDirectory: File,
    private val metricsSource: RuntimeDeviceMetricsSource,
    private val cacheDirectory: File
) {
    private val catalog = ModelAssetCatalog(modelsDirectory)
    private val canonicalModelsDirectory = modelsDirectory.canonicalFile

    suspend fun activate(
        metadata: ModelAssetMetadata,
        manifestText: String
    ): ModelRuntimeActivationResult {
        val verification = catalog.verify(metadata)
        if (verification != ModelAssetVerification.VERIFIED) {
            return ModelRuntimeActivationResult.Rejected("Model integrity verification failed: $verification.")
        }

        val modelDirectory = File(canonicalModelsDirectory, metadata.id).canonicalFile
        if (modelDirectory.parentFile != canonicalModelsDirectory) {
            return ModelRuntimeActivationResult.Rejected("Model path is outside private model storage.")
        }
        val modelFile = File(modelDirectory, "model.bin").canonicalFile
        if (modelFile.parentFile != modelDirectory || !modelFile.isFile) {
            return ModelRuntimeActivationResult.Rejected("Imported model file is unavailable.")
        }

        val parsed = ModelRuntimeManifestParser.parse(manifestText, metadata.sha256)
        if (parsed !is ModelRuntimeManifestParseResult.Valid) {
            val reason = (parsed as ModelRuntimeManifestParseResult.Invalid).reason
            return ModelRuntimeActivationResult.Rejected("Runtime manifest rejected: $reason")
        }
        val manifest = parsed.manifest
        if (manifest.modelFormat != "LITERT_LM" || manifest.runtimeId != "litert-lm") {
            return ModelRuntimeActivationResult.Rejected(
                "This activation path accepts only LITERT_LM models using litert-lm."
            )
        }

        val device = try {
            RuntimeDeviceProfileCollector(metricsSource).collect()
        } catch (error: Exception) {
            return ModelRuntimeActivationResult.Rejected(
                "Could not read device readiness metrics: ${error.message ?: "unknown error"}."
            )
        }
        val assessment = RuntimeCompatibilityEvaluator.evaluate(
            device,
            manifest,
            ModelAssetVerification.VERIFIED
        )
        if (assessment.status != RuntimeCompatibilityStatus.PREFLIGHT_READY) {
            return ModelRuntimeActivationResult.Rejected(
                "Device does not meet model requirements: ${assessment.issues.joinToString()}."
            )
        }

        return ModelRuntimeActivationResult.Activated(
            manifest = manifest,
            modelFile = modelFile,
            provider = LiteRtLmInferenceProvider(modelFile, cacheDirectory)
        )
    }
}
