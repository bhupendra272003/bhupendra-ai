package com.vyronai.mobile.inference

import com.vyronai.mobile.models.ModelAssetMetadata
import com.vyronai.mobile.models.ModelAssetStore
import com.vyronai.mobile.runtime.RuntimeDeviceMetrics
import com.vyronai.mobile.runtime.RuntimeDeviceMetricsSource
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelRuntimeActivationServiceTest {
    @Test
    fun refusesManifestWithMismatchedModelHash() = runBlocking {
        withImportedModel { root, metadata ->
            val service = service(root, RuntimeDeviceMetrics(35, "arm64-v8a", 4_000_000_000, 4_000_000_000))
            val result = service.activate(metadata, manifest("b".repeat(64)))
            assertTrue(result is ModelRuntimeActivationResult.Rejected)
        }
    }

    @Test
    fun refusesDeviceThatDoesNotMeetManifestRequirements() = runBlocking {
        withImportedModel { root, metadata ->
            val service = service(root, RuntimeDeviceMetrics(25, "x86", 128, 128))
            val result = service.activate(metadata, manifest(metadata.sha256))
            assertTrue(result is ModelRuntimeActivationResult.Rejected)
        }
    }

    @Test
    fun activatesOnlyAfterIntegrityManifestAndDeviceChecksPass() = runBlocking {
        withImportedModel { root, metadata ->
            val service = service(root, RuntimeDeviceMetrics(35, "arm64-v8a", 4_000_000_000, 4_000_000_000))
            val result = service.activate(metadata, manifest(metadata.sha256))
            assertTrue(result is ModelRuntimeActivationResult.Activated)
            (result as ModelRuntimeActivationResult.Activated).provider.close()
        }
    }

    @Test
    fun refusesNonLiteRtManifest() = runBlocking {
        withImportedModel { root, metadata ->
            val service = service(root, RuntimeDeviceMetrics(35, "arm64-v8a", 4_000_000_000, 4_000_000_000))
            val result = service.activate(metadata, manifest(metadata.sha256).replace("LITERT_LM", "GGUF").replace("litert-lm", "llama.cpp"))
            assertTrue(result is ModelRuntimeActivationResult.Rejected)
        }
    }

    private suspend fun withImportedModel(block: suspend (File, ModelAssetMetadata) -> Unit) {
        val root = Files.createTempDirectory("vyron-m41-").toFile()
        try {
            val models = File(root, "models")
            val store = ModelAssetStore(models, 1024 * 1024, 0)
            val imported = store.import(ByteArrayInputStream("tiny model test bytes".toByteArray()), "test.litertlm")
            val metadata = (imported as com.vyronai.mobile.models.ModelImportResult.Imported).metadata
            block(root, metadata)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun service(root: File, metrics: RuntimeDeviceMetrics): ModelRuntimeActivationService =
        ModelRuntimeActivationService(
            File(root, "models"),
            RuntimeDeviceMetricsSource { metrics },
            File(root, "cache")
        )

    private fun manifest(hash: String) = """
        schema_version=1
        model_format=LITERT_LM
        runtime_id=litert-lm
        model_sha256=$hash
        minimum_android_api=26
        supported_abis=arm64-v8a
        minimum_available_ram_bytes=1073741824
        required_free_storage_bytes=536870912
    """.trimIndent()
}
