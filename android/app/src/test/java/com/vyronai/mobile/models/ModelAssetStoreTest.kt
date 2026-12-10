package com.vyronai.mobile.models

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssetStoreTest {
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

    private fun temporaryDirectory() = Files.createTempDirectory("vyron-model-test").toFile()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun importsBytesAndRecordsExpectedChecksumMatch() = runTest {
        val root = temporaryDirectory()
        try {
            val bytes = ggufFixture()
            val store = ModelAssetStore(root, maximumModelBytes = 1024, minimumFreeBytes = 0) { 1234L }
            val result = store.import(ByteArrayInputStream(bytes), "../untrusted/name.gguf", bytes.size.toLong(), sha256(bytes))
            assertTrue(result is ModelImportResult.Imported)
            val imported = result as ModelImportResult.Imported
            assertEquals("name.gguf", imported.metadata.displayName)
            assertEquals(bytes.size.toLong(), imported.metadata.sizeBytes)
            assertEquals(sha256(bytes), imported.metadata.sha256)
            assertEquals("EXPECTED_SHA256_MATCHED", imported.metadata.status)
            assertTrue(imported.modelFile.readBytes().contentEquals(bytes))
            assertTrue(java.io.File(imported.modelFile.parentFile, "metadata.properties").isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsEmptyFileAndLeavesNoStagingDirectory() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(root, 1024, 0)
            val result = store.import(ByteArrayInputStream(byteArrayOf()), "empty.gguf")
            assertEquals(ModelImportResult.Rejected(RejectionReason.EMPTY_FILE), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsFileLargerThanConfiguredLimit() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(root, maximumModelBytes = 3, minimumFreeBytes = 0)
            val result = store.import(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), "large.gguf")
            assertEquals(ModelImportResult.Rejected(RejectionReason.MODEL_TOO_LARGE), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsExpectedDigestMismatchAndCleansStagingFiles() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(root, 1024, 0)
            val result = store.import(ByteArrayInputStream(ggufFixture()), "wrong.gguf", expectedSha256 = "0".repeat(64))
            assertEquals(ModelImportResult.Rejected(RejectionReason.SHA256_MISMATCH), result)
            assertFalse(root.listFiles().orEmpty().any { it.name.endsWith(".importing") })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsInvalidExpectedDigestBeforeCopying() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(root, 1024, 0)
            val result = store.import(ByteArrayInputStream(byteArrayOf(1)), "model.gguf", expectedSha256 = "not-a-digest")
            assertEquals(ModelImportResult.Rejected(RejectionReason.INVALID_EXPECTED_SHA256), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsDeclaredSizeOverLimitBeforeCopying() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(root, maximumModelBytes = 10, minimumFreeBytes = 0)
            val result = store.import(ByteArrayInputStream(byteArrayOf(1)), "large.gguf", declaredSizeBytes = 11)
            assertEquals(ModelImportResult.Rejected(RejectionReason.MODEL_TOO_LARGE), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsStorageRequirementOverflowInsteadOfWrappingNegative() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(
                root,
                maximumModelBytes = Long.MAX_VALUE,
                minimumFreeBytes = Long.MAX_VALUE,
            )
            val result = store.import(
                ByteArrayInputStream(byteArrayOf(1)),
                "overflow.gguf",
                declaredSizeBytes = 1L,
            )
            assertEquals(ModelImportResult.Rejected(RejectionReason.INSUFFICIENT_STORAGE), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun importsWithoutPublisherDigestAsSelfHashedUnverified() = runTest {
        val root = temporaryDirectory()
        try {
            val bytes = ggufFixture("local hash is not provenance".toByteArray())
            val store = ModelAssetStore(root, maximumModelBytes = 1024, minimumFreeBytes = 0) { 2345L }
            val result = store.import(ByteArrayInputStream(bytes), "no-checksum.gguf", bytes.size.toLong())
            assertTrue(result is ModelImportResult.Imported)
            val imported = result as ModelImportResult.Imported
            assertEquals(sha256(bytes), imported.metadata.sha256)
            assertEquals("SELF_HASHED_UNVERIFIED", imported.metadata.status)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun acceptsUppercaseExpectedDigestButPersistsLowercaseCalculatedDigest() = runTest {
        val root = temporaryDirectory()
        try {
            val bytes = ggufFixture("uppercase checksum".toByteArray())
            val digest = sha256(bytes)
            val result = ModelAssetStore(root, 1024, 0)
                .import(ByteArrayInputStream(bytes), "uppercase.gguf", bytes.size.toLong(), digest.uppercase())
            assertTrue(result is ModelImportResult.Imported)
            val imported = result as ModelImportResult.Imported
            assertEquals(digest, imported.metadata.sha256)
            assertEquals("EXPECTED_SHA256_MATCHED", imported.metadata.status)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonGgufFileAndCleansStagingDirectory() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(root, 1024, 0)
            val result = store.import(ByteArrayInputStream("not a model".toByteArray()), "wrong.bin")
            assertEquals(ModelImportResult.Rejected(RejectionReason.UNSUPPORTED_MODEL_FORMAT), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsUnsupportedAndTruncatedGgufHeaders() = runTest {
        val root = temporaryDirectory()
        try {
            val store = ModelAssetStore(root, 1024, 0)
            val truncated = store.import(ByteArrayInputStream("GGUF".toByteArray()), "truncated.gguf")
            assertEquals(ModelImportResult.Rejected(RejectionReason.INVALID_GGUF_HEADER), truncated)

            val unsupportedVersion = ggufFixture().copyOf().also {
                ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 99)
            }
            val unsupported = store.import(ByteArrayInputStream(unsupportedVersion), "future.gguf")
            assertEquals(ModelImportResult.Rejected(RejectionReason.INVALID_GGUF_HEADER), unsupported)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsImplausibleTensorCountsInGgufHeader() = runTest {
        val root = temporaryDirectory()
        try {
            val bytes = ggufFixture().also {
                ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putLong(8, Long.MAX_VALUE)
            }
            val result = ModelAssetStore(root, 1024, 0)
                .import(ByteArrayInputStream(bytes), "impossible.gguf")
            assertEquals(ModelImportResult.Rejected(RejectionReason.INVALID_GGUF_HEADER), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }
    @Test
    fun rejectsCombinedTensorAndMetadataCountsThatCannotFitGgufHeader() = runTest {
        val root = temporaryDirectory()
        try {
            // The file has room for one minimum tensor record, but not
            // an additional tensor record plus two minimum metadata records.
            val bytes = ggufFixture().also {
                ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putLong(16, 2L)
            }
            val result = ModelAssetStore(root, 1024, 0)
                .import(ByteArrayInputStream(bytes), "combined-counts.gguf")
            assertEquals(ModelImportResult.Rejected(RejectionReason.INVALID_GGUF_HEADER), result)
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }
}
