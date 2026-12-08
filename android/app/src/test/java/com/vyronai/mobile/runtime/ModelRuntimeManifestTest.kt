package com.vyronai.mobile.runtime

import com.vyronai.mobile.models.ModelAssetVerification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelRuntimeManifestTest {
    private val hash = "a".repeat(64)
    private val valid = """
        schema_version=1
        model_format=GGUF
        runtime_id=llama.cpp
        model_sha256=$hash
        minimum_android_api=26
        supported_abis=arm64-v8a,armeabi-v7a
        minimum_available_ram_bytes=1073741824
        required_free_storage_bytes=536870912
    """.trimIndent()

    @Test
    fun parsesValidManifestAndBindsItToInstalledModelHash() {
        val result = ModelRuntimeManifestParser.parse(valid, hash)
        assertTrue(result is ModelRuntimeManifestParseResult.Valid)
        val manifest = (result as ModelRuntimeManifestParseResult.Valid).manifest
        assertEquals(setOf("arm64-v8a", "armeabi-v7a"), manifest.requirements.supportedAbis)
        assertEquals(1_073_741_824L, manifest.requirements.minimumAvailableRamBytes)
    }

    @Test
    fun rejectsManifestForDifferentModelBytes() {
        val result = ModelRuntimeManifestParser.parse(valid, "b".repeat(64))
        assertTrue(result is ModelRuntimeManifestParseResult.Invalid)
    }

    @Test
    fun rejectsUnknownAndDuplicateKeys() {
        val unknown = ModelRuntimeManifestParser.parse(valid + "\nnetwork_url=https://example.invalid", hash)
        val duplicate = ModelRuntimeManifestParser.parse(valid + "\nmodel_format=GGUF", hash)
        assertTrue(unknown is ModelRuntimeManifestParseResult.Invalid)
        assertTrue(duplicate is ModelRuntimeManifestParseResult.Invalid)
    }

    @Test
    fun rejectsUnsupportedAbiAndUnboundedRequirements() {
        val abi = ModelRuntimeManifestParser.parse(valid.replace("arm64-v8a,armeabi-v7a", "mips"), hash)
        val ram = ModelRuntimeManifestParser.parse(valid.replace("1073741824", "999999999999"), hash)
        assertTrue(abi is ModelRuntimeManifestParseResult.Invalid)
        assertTrue(ram is ModelRuntimeManifestParseResult.Invalid)
    }

    @Test
    fun acceptsUnspecifiedPublisherRamAndStorageRequirementsWithoutInventingLimits() {
        val noPublishedLimits = valid
            .replace("1073741824", "0")
            .replace("536870912", "0")
        val parsed = ModelRuntimeManifestParser.parse(noPublishedLimits, hash)
            as ModelRuntimeManifestParseResult.Valid
        val device = RuntimeDeviceProfile(30, "arm64-v8a", 0, 0)
        val result = RuntimeCompatibilityEvaluator.evaluate(
            device, parsed.manifest, ModelAssetVerification.VERIFIED
        )
        assertEquals(0L, parsed.manifest.requirements.minimumAvailableRamBytes)
        assertEquals(0L, parsed.manifest.requirements.requiredFreeStorageBytes)
        assertEquals(RuntimeCompatibilityStatus.PREFLIGHT_READY, result.status)
    }

    @Test
    fun evaluatorRequiresVerifiedModelBytesBeforePreflight() {
        val parsed = ModelRuntimeManifestParser.parse(valid, hash) as ModelRuntimeManifestParseResult.Valid
        val device = RuntimeDeviceProfile(30, "arm64-v8a", 2_000_000_000, 2_000_000_000)
        val blocked = RuntimeCompatibilityEvaluator.evaluate(
            device, parsed.manifest, ModelAssetVerification.HASH_MISMATCH
        )
        val ready = RuntimeCompatibilityEvaluator.evaluate(
            device, parsed.manifest, ModelAssetVerification.VERIFIED
        )
        assertEquals(RuntimeCompatibilityStatus.MODEL_INTEGRITY_NOT_VERIFIED, blocked.status)
        assertEquals(RuntimeCompatibilityStatus.PREFLIGHT_READY, ready.status)
    }

    @Test
    fun evaluatorReportsConcreteDeviceBlockers() {
        val parsed = ModelRuntimeManifestParser.parse(valid, hash) as ModelRuntimeManifestParseResult.Valid
        val device = RuntimeDeviceProfile(25, "x86", 128, 128)
        val result = RuntimeCompatibilityEvaluator.evaluate(
            device, parsed.manifest, ModelAssetVerification.VERIFIED
        )
        assertEquals(RuntimeCompatibilityStatus.DEVICE_NOT_READY, result.status)
        assertEquals(
            setOf(
                RuntimeReadinessIssue.UNSUPPORTED_ANDROID_VERSION,
                RuntimeReadinessIssue.UNSUPPORTED_ABI,
                RuntimeReadinessIssue.INSUFFICIENT_AVAILABLE_RAM,
                RuntimeReadinessIssue.INSUFFICIENT_FREE_STORAGE
            ),
            result.issues
        )
    }
}
