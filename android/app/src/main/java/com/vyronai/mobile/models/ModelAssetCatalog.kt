package com.vyronai.mobile.models

import java.io.File
import java.security.MessageDigest
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ModelAssetVerification {
    VERIFIED,
    MISSING,
    SIZE_MISMATCH,
    HASH_MISMATCH,
    INVALID_ASSET,
}

class ModelAssetCatalog(private val modelsDirectory: File) {
    fun listInstalled(): List<ModelAssetMetadata> {
        if (!modelsDirectory.isDirectory) return emptyList()
        val root = runCatching { modelsDirectory.canonicalFile }.getOrNull() ?: return emptyList()
        return modelsDirectory.listFiles().orEmpty().asSequence()
            .filter { candidate ->
                if (java.nio.file.Files.isSymbolicLink(candidate.toPath()) ||
                    !candidate.isDirectory || candidate.name.startsWith(".")) return@filter false
                runCatching {
                    val canonical = candidate.canonicalFile
                    canonical.parentFile == root && canonical != root
                }.getOrDefault(false)
            }
            .mapNotNull(::readMetadata)
            .sortedByDescending { it.installedAtEpochMillis }.toList()
    }

    suspend fun verify(metadata: ModelAssetMetadata): ModelAssetVerification = withContext(Dispatchers.IO) {
        if (!UUID_PATTERN.matches(metadata.id) || !SHA256_PATTERN.matches(metadata.sha256) || metadata.sizeBytes <= 0) {
            return@withContext ModelAssetVerification.INVALID_ASSET
        }
        try {
            val root = modelsDirectory.canonicalFile
            val requestedDirectory = File(root, metadata.id)
            if (java.nio.file.Files.isSymbolicLink(requestedDirectory.toPath())) {
                return@withContext ModelAssetVerification.INVALID_ASSET
            }
            val directory = requestedDirectory.canonicalFile
            if (directory.parentFile != root) return@withContext ModelAssetVerification.INVALID_ASSET
            val requestedModelFile = File(directory, "model.bin")
            if (java.nio.file.Files.isSymbolicLink(requestedModelFile.toPath())) {
                return@withContext ModelAssetVerification.INVALID_ASSET
            }
            val modelFile = requestedModelFile.canonicalFile
            if (modelFile.parentFile != directory) return@withContext ModelAssetVerification.INVALID_ASSET
            if (!modelFile.isFile) return@withContext ModelAssetVerification.MISSING
            if (modelFile.length() != metadata.sizeBytes) return@withContext ModelAssetVerification.SIZE_MISMATCH

            val digest = MessageDigest.getInstance("SHA-256")
            modelFile.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) digest.update(buffer, 0, count)
                }
            }
            val actual = digest.digest()
            val expected = metadata.sha256.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            if (MessageDigest.isEqual(expected, actual)) ModelAssetVerification.VERIFIED
            else ModelAssetVerification.HASH_MISMATCH
        } catch (_: java.io.FileNotFoundException) {
            ModelAssetVerification.MISSING
        } catch (_: Exception) {
            ModelAssetVerification.INVALID_ASSET
        }
    }

    fun delete(modelId: String): Boolean {
        if (!UUID_PATTERN.matches(modelId)) return false
        val root = modelsDirectory.canonicalFile
        val requestedTarget = File(root, modelId)
        if (java.nio.file.Files.isSymbolicLink(requestedTarget.toPath())) return false
        val target = requestedTarget.canonicalFile
        if (target.parentFile != root || !target.isDirectory) return false
        return target.deleteRecursively()
    }

    private fun readMetadata(directory: File): ModelAssetMetadata? {
        return try {
            if (java.nio.file.Files.isSymbolicLink(directory.toPath())) return null
            val canonicalDirectory = directory.canonicalFile
            val requestedMetadataFile = File(canonicalDirectory, "metadata.properties")
            val requestedModelFile = File(canonicalDirectory, "model.bin")
            if (java.nio.file.Files.isSymbolicLink(requestedMetadataFile.toPath()) ||
                java.nio.file.Files.isSymbolicLink(requestedModelFile.toPath())) return null
            val metadataFile = requestedMetadataFile.canonicalFile
            val modelFile = requestedModelFile.canonicalFile
            if (metadataFile.parentFile != canonicalDirectory || modelFile.parentFile != canonicalDirectory) return null
            if (!metadataFile.isFile || !modelFile.isFile) return null
            val properties = Properties()
            metadataFile.inputStream().buffered().use { properties.load(it) }
            val id = properties.getProperty("id") ?: return null
            if (id != directory.name || !UUID_PATTERN.matches(id)) return null
            val size = properties.getProperty("size_bytes")?.toLongOrNull() ?: return null
            val digest = properties.getProperty("sha256") ?: return null
            val installedAt = properties.getProperty("installed_at_epoch_millis")?.toLongOrNull() ?: return null
            if (size <= 0 || modelFile.length() != size || !SHA256_PATTERN.matches(digest)) return null
            ModelAssetMetadata(
                id, properties.getProperty("display_name") ?: "Imported model",
                size, digest, installedAt,
                if (properties.getProperty("status") == "EXPECTED_SHA256_MATCHED") {
                    "EXPECTED_SHA256_MATCHED"
                } else {
                    // Older metadata called a locally calculated digest "VERIFIED".
                    // That records an integrity baseline, not independent provenance.
                    "SELF_HASHED_UNVERIFIED"
                }
            )
        } catch (_: Exception) { null }
    }

    private companion object {
        val UUID_PATTERN = Regex("^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$")
        val SHA256_PATTERN = Regex("^[a-f0-9]{64}$")
    }
}
