package com.vyronai.mobile.models

import java.io.ByteArrayInputStream
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ModelAssetCatalogTest {
    @Test fun listsAndDeletesImportedModel() = runTest {
        val root = Files.createTempDirectory("vyron-catalog").toFile()
        try {
            val bytes = "catalog fixture".toByteArray()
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
}
