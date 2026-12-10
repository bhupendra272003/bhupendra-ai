package com.vyronai.mobile.models

import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ModelAssetCatalogTest {
private fun ggufFixture(payload: ByteArray = byteArrayOf(1, 2, 3)): ByteArray {
    val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("GGUF".toByteArray(Charsets.US_ASCII))
        putInt(3)
        putLong(1L)
        putLong(0L)
    }.array()
    val tensorInfo = ByteBuffer.allocate(33 + payload.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        putLong(1L) // tensor-name length
        put('x'.code.toByte())
        putInt(1) // dimension count
        putLong(1L)
        putInt(0) // GGML_TYPE_F32
        putLong(0L) // tensor-data offset
        put(payload)
    }.array()
    return header + tensorInfo
}

    @Test fun listsAndDeletesImportedModel() = runTest {
        val root = Files.createTempDirectory("vyron-catalog").toFile()
        try {
            val bytes = ggufFixture()
            val result = ModelAssetStore(root, 1024, 0) { 500L }
                .import(ByteArrayInputStream(bytes), "fixture.gguf", bytes.size.toLong())
            assertTrue(result is ModelImportResult.Imported)
            val metadata = (result as ModelImportResult.Imported).metadata
            val catalog = ModelAssetCatalog(root)
            assertEquals(listOf(metadata), catalog.listInstalled())
            assertTrue(catalog.delete(metadata.id))
            assertTrue(catalog.listInstalled().isEmpty())
        } finally { root.deleteRecursively() }
    }

    @Test fun ignoresIncompleteMetadataAndRejectsUnsafeIds() {
        val root = Files.createTempDirectory("vyron-catalog-invalid").toFile()
        try {
            assertTrue(java.io.File(root, "00000000-0000-0000-0000-000000000000").mkdir())
            val catalog = ModelAssetCatalog(root)
            assertFalse(catalog.delete("../outside"))
            assertTrue(catalog.listInstalled().isEmpty())
        } finally { root.deleteRecursively() }
    }
    @Test fun verifiesImportedModelAndDetectsSameSizeCorruption() = runTest {
        val root = Files.createTempDirectory("vyron-catalog-verify").toFile()
        try {
            val bytes = ggufFixture("integrity fixture".toByteArray())
            val result = ModelAssetStore(root, 1024, 0) { 700L }
                .import(ByteArrayInputStream(bytes), "fixture.gguf", bytes.size.toLong())
            assertTrue(result is ModelImportResult.Imported)
            val imported = result as ModelImportResult.Imported
            val catalog = ModelAssetCatalog(root)
            assertEquals(ModelAssetVerification.VERIFIED, catalog.verify(imported.metadata))

            val tamperedBytes = bytes.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() }
            imported.modelFile.writeBytes(tamperedBytes)
            assertEquals(bytes.size.toLong(), imported.modelFile.length())
            assertEquals(ModelAssetVerification.HASH_MISMATCH, catalog.verify(imported.metadata))
        } finally { root.deleteRecursively() }
    }

    @Test fun detectsMissingModelFile() = runTest {
        val root = Files.createTempDirectory("vyron-catalog-missing").toFile()
        try {
            val bytes = ggufFixture("missing fixture".toByteArray())
            val result = ModelAssetStore(root, 1024, 0)
                .import(ByteArrayInputStream(bytes), "fixture.gguf", bytes.size.toLong())
            assertTrue(result is ModelImportResult.Imported)
            val imported = result as ModelImportResult.Imported
            imported.modelFile.delete()
            assertEquals(ModelAssetVerification.MISSING, ModelAssetCatalog(root).verify(imported.metadata))
        } finally { root.deleteRecursively() }
    }


    @Test fun rejectsMalformedUuidEvenWhenLengthAndCharactersLookSafe() = runTest {
        val root = Files.createTempDirectory("vyron-catalog-malformed-id").toFile()
        try {
            val malformed = "zzzzzzzz-0000-0000-0000-000000000000"
            val folder = java.io.File(root, malformed)
            assertTrue(folder.mkdir())
            val bytes = "malformed model".toByteArray()
            java.io.File(folder, "model.bin").writeBytes(bytes)
            val properties = java.util.Properties().apply {
                setProperty("id", malformed)
                setProperty("size_bytes", bytes.size.toString())
                setProperty("sha256", java.security.MessageDigest.getInstance("SHA-256")
                    .digest(bytes).joinToString("") { "%02x".format(it) })
                setProperty("installed_at_epoch_millis", "1")
            }
            java.io.File(folder, "metadata.properties").outputStream().use { properties.store(it, null) }
            val catalog = ModelAssetCatalog(root)
            assertTrue(catalog.listInstalled().isEmpty())
            assertFalse(catalog.delete(malformed))
        } finally { root.deleteRecursively() }
    }

    @Test fun doesNotListModelDirectorySymlinkedOutsidePrivateRoot() {
        val root = Files.createTempDirectory("vyron-catalog-symlink-root")
        val outside = Files.createTempDirectory("vyron-catalog-symlink-outside")
        try {
            val id = "00000000-0000-0000-0000-000000000001"
            val bytes = "external model".toByteArray()
            Files.write(outside.resolve("model.bin"), bytes)
            val properties = java.util.Properties().apply {
                setProperty("id", id)
                setProperty("size_bytes", bytes.size.toString())
                setProperty("sha256", java.security.MessageDigest.getInstance("SHA-256")
                    .digest(bytes).joinToString("") { "%02x".format(it) })
                setProperty("installed_at_epoch_millis", "1")
            }
            Files.newOutputStream(outside.resolve("metadata.properties")).use { properties.store(it, null) }
            Files.createSymbolicLink(root.resolve(id), outside)
            assertTrue(ModelAssetCatalog(root.toFile()).listInstalled().isEmpty())
        } finally {
            root.toFile().deleteRecursively()
            outside.toFile().deleteRecursively()
        }
    }

    @Test fun ignoresModelPayloadSymlinkEscapingAssetFolder() = runTest {
        val root = Files.createTempDirectory("vyron-catalog-file-symlink-root")
        val outside = Files.createTempDirectory("vyron-catalog-file-symlink-outside")
        try {
            val id = "00000000-0000-0000-0000-000000000002"
            val folder = Files.createDirectory(root.resolve(id))
            val bytes = "external payload".toByteArray()
            val externalModel = Files.write(outside.resolve("model.bin"), bytes)
            Files.createSymbolicLink(folder.resolve("model.bin"), externalModel)
            val properties = java.util.Properties().apply {
                setProperty("id", id)
                setProperty("size_bytes", bytes.size.toString())
                setProperty("sha256", java.security.MessageDigest.getInstance("SHA-256")
                    .digest(bytes).joinToString("") { "%02x".format(it) })
                setProperty("installed_at_epoch_millis", "1")
            }
            Files.newOutputStream(folder.resolve("metadata.properties")).use { properties.store(it, null) }
            val catalog = ModelAssetCatalog(root.toFile())
            assertTrue(catalog.listInstalled().isEmpty())
            val metadata = ModelAssetMetadata(
                id = id,
                displayName = "external payload",
                sizeBytes = bytes.size.toLong(),
                sha256 = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(bytes).joinToString("") { "%02x".format(it) },
                installedAtEpochMillis = 1L,
            )
            assertEquals(ModelAssetVerification.INVALID_ASSET, catalog.verify(metadata))
        } finally {
            root.toFile().deleteRecursively()
            outside.toFile().deleteRecursively()
        }
    }


    @Test fun refusesInternalSymlinkAliasesForListingVerificationAndDeletion() = runTest {
        val root = Files.createTempDirectory("vyron-catalog-internal-alias").toFile()
        try {
            val bytes = ggufFixture("real model directory".toByteArray())
            val importedResult = ModelAssetStore(root, 1024, 0)
                .import(ByteArrayInputStream(bytes), "real.gguf", bytes.size.toLong())
            assertTrue(importedResult is ModelImportResult.Imported)
            val metadata = (importedResult as ModelImportResult.Imported).metadata
            val aliasId = "00000000-0000-0000-0000-000000000003"
            Files.createSymbolicLink(
                root.toPath().resolve(aliasId),
                root.toPath().resolve(metadata.id),
            )

            val catalog = ModelAssetCatalog(root)
            assertEquals(listOf(metadata), catalog.listInstalled())
            assertEquals(
                ModelAssetVerification.INVALID_ASSET,
                catalog.verify(metadata.copy(id = aliasId)),
            )
            assertFalse(catalog.delete(aliasId))
            assertTrue(importedResult.modelFile.isFile)
            assertTrue(java.io.File(root, metadata.id).isDirectory)
        } finally {
            root.deleteRecursively()
        }
    }


    @Test fun downgradesLegacyLocallyHashedVerifiedStatusToUnverified() {
        val root = Files.createTempDirectory("vyron-catalog-legacy-status").toFile()
        try {
            val id = "00000000-0000-0000-0000-000000000004"
            val bytes = "legacy status fixture".toByteArray()
            val folder = java.io.File(root, id)
            assertTrue(folder.mkdir())
            java.io.File(folder, "model.bin").writeBytes(bytes)
            val properties = java.util.Properties().apply {
                setProperty("id", id)
                setProperty("display_name", "legacy.gguf")
                setProperty("size_bytes", bytes.size.toString())
                setProperty("sha256", java.security.MessageDigest.getInstance("SHA-256")
                    .digest(bytes).joinToString("") { "%02x".format(it) })
                setProperty("installed_at_epoch_millis", "10")
                setProperty("status", "VERIFIED")
            }
            java.io.File(folder, "metadata.properties").outputStream().use { properties.store(it, null) }

            val listed = ModelAssetCatalog(root).listInstalled()
            assertEquals(1, listed.size)
            assertEquals("SELF_HASHED_UNVERIFIED", listed.single().status)
        } finally {
            root.deleteRecursively()
        }
    }

}
