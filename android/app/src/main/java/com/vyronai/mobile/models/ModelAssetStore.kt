package com.vyronai.mobile.models

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Properties
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class ModelAssetMetadata(
    val id: String,
    val displayName: String,
    val sizeBytes: Long,
    val sha256: String,
    val installedAtEpochMillis: Long,
    val status: String = "SELF_HASHED_UNVERIFIED",
)

sealed interface ModelImportResult {
    data class Imported(val metadata: ModelAssetMetadata, val modelFile: File) : ModelImportResult
    data class Rejected(val reason: RejectionReason) : ModelImportResult
    data class Failed(val message: String) : ModelImportResult
}

enum class RejectionReason {
    EMPTY_FILE,
    MODEL_TOO_LARGE,
    INSUFFICIENT_STORAGE,
    INVALID_EXPECTED_SHA256,
    SHA256_MISMATCH,
    UNSUPPORTED_MODEL_FORMAT,
    INVALID_GGUF_HEADER,
}

/**
 * Stores user-selected model bytes under app-private storage.
 *
 * This class verifies bytes and records metadata only. It does not parse, load,
 * execute, or claim runtime compatibility for a model.
 */
class ModelAssetStore(
    private val modelsDirectory: File,
    private val maximumModelBytes: Long,
    private val minimumFreeBytes: Long,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    init {
        require(maximumModelBytes > 0) { "maximumModelBytes must be positive" }
        require(minimumFreeBytes >= 0) { "minimumFreeBytes cannot be negative" }
    }

    suspend fun import(
        input: InputStream,
        sourceName: String,
        declaredSizeBytes: Long? = null,
        expectedSha256: String? = null,
    ): ModelImportResult = withContext(Dispatchers.IO) {
        input.use { stream ->
            if (declaredSizeBytes != null && declaredSizeBytes < 0) {
                return@withContext ModelImportResult.Failed("Invalid source size")
            }
            if (declaredSizeBytes != null && declaredSizeBytes > maximumModelBytes) {
                return@withContext ModelImportResult.Rejected(RejectionReason.MODEL_TOO_LARGE)
            }
            val expected = expectedSha256?.lowercase()
            if (expected != null && !SHA256_PATTERN.matches(expected)) {
                return@withContext ModelImportResult.Rejected(RejectionReason.INVALID_EXPECTED_SHA256)
            }

            if (!modelsDirectory.exists() && !modelsDirectory.mkdirs()) {
                return@withContext ModelImportResult.Failed("Unable to create private model directory")
            }
            val requiredBytes = try {
                Math.addExact(declaredSizeBytes ?: 0L, minimumFreeBytes)
            } catch (_: ArithmeticException) {
                return@withContext ModelImportResult.Rejected(RejectionReason.INSUFFICIENT_STORAGE)
            }
            if (modelsDirectory.usableSpace < requiredBytes) {
                return@withContext ModelImportResult.Rejected(RejectionReason.INSUFFICIENT_STORAGE)
            }

            val id = UUID.randomUUID().toString()
            val stagingDirectory = File(modelsDirectory, ".$id.importing")
            val finalDirectory = File(modelsDirectory, id)
            if (!stagingDirectory.mkdir()) {
                return@withContext ModelImportResult.Failed("Unable to create staging directory")
            }

            try {
                val stagedModel = File(stagingDirectory, "model.bin")
                val digest = MessageDigest.getInstance("SHA-256")
                var copiedBytes = 0L
                stagedModel.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = stream.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        if (copiedBytes > maximumModelBytes - count.toLong()) {
                            return@withContext ModelImportResult.Rejected(RejectionReason.MODEL_TOO_LARGE)
                        }
                        copiedBytes += count
                        val requiredReserve = try {
                            Math.addExact(minimumFreeBytes, count.toLong())
                        } catch (_: ArithmeticException) {
                            return@withContext ModelImportResult.Rejected(RejectionReason.INSUFFICIENT_STORAGE)
                        }
                        if (modelsDirectory.usableSpace < requiredReserve) {
                            return@withContext ModelImportResult.Rejected(RejectionReason.INSUFFICIENT_STORAGE)
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }

                if (copiedBytes == 0L) {
                    return@withContext ModelImportResult.Rejected(RejectionReason.EMPTY_FILE)
                }
                val headerRejection = validateGgufHeader(stagedModel)
                if (headerRejection != null) {
                    return@withContext ModelImportResult.Rejected(headerRejection)
                }
                if (declaredSizeBytes != null && copiedBytes != declaredSizeBytes) {
                    return@withContext ModelImportResult.Failed("Source size changed during import")
                }
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (expected != null && actualSha256 != expected) {
                    return@withContext ModelImportResult.Rejected(RejectionReason.SHA256_MISMATCH)
                }

                val metadata = ModelAssetMetadata(
                    id = id,
                    displayName = sanitizeDisplayName(sourceName),
                    sizeBytes = copiedBytes,
                    sha256 = actualSha256,
                    installedAtEpochMillis = clockMillis(),
                    status = if (expected != null) "EXPECTED_SHA256_MATCHED" else "SELF_HASHED_UNVERIFIED",
                )
                writeMetadataAtomically(stagingDirectory, metadata)
                moveDirectoryAtomically(stagingDirectory, finalDirectory)
                ModelImportResult.Imported(metadata, File(finalDirectory, "model.bin"))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ModelImportResult.Failed(error.message ?: "Model import failed")
            } finally {
                if (stagingDirectory.exists()) stagingDirectory.deleteRecursively()
            }
        }
    }

    private fun validateGgufHeader(file: File): RejectionReason? {
        // llama.cpp v1.1.1 supports GGUF v2 and v3. This bounded preflight
        // recognizes the header only; the native runtime must parse the full model.
        if (file.length() < 4L) return RejectionReason.INVALID_GGUF_HEADER

        return try {
            RandomAccessFile(file, "r").use { reader ->
                val magic = ByteArray(4)
                reader.readFully(magic)
                if (!magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))) {
                    return RejectionReason.UNSUPPORTED_MODEL_FORMAT
                }
                if (reader.length() < 24L) return RejectionReason.INVALID_GGUF_HEADER

                val remainingHeader = ByteArray(20)
                reader.readFully(remainingHeader)
                val buffer = ByteBuffer.wrap(remainingHeader).order(ByteOrder.LITTLE_ENDIAN)
                val version = buffer.getInt(0)
                val tensorCount = buffer.getLong(4)
                val metadataCount = buffer.getLong(12)
                val remainingBytes = reader.length() - 24L

                if (version !in 2..3 || tensorCount <= 0 || metadataCount < 0) {
                    return RejectionReason.INVALID_GGUF_HEADER
                }

                // Bound declared record counts by the smallest possible serialized
                // records before accepting them as a plausible GGUF header.
                if (tensorCount > remainingBytes / 33L) {
                    return RejectionReason.INVALID_GGUF_HEADER
                }
                val remainingAfterTensorRecords = remainingBytes - tensorCount * 33L
                if (metadataCount > remainingAfterTensorRecords / 14L) {
                    return RejectionReason.INVALID_GGUF_HEADER
                }
                null
            }
        } catch (_: java.io.IOException) {
            RejectionReason.INVALID_GGUF_HEADER
        }
    }

    private fun writeMetadataAtomically(directory: File, metadata: ModelAssetMetadata) {
        val properties = Properties().apply {
            setProperty("id", metadata.id)
            setProperty("display_name", metadata.displayName)
            setProperty("size_bytes", metadata.sizeBytes.toString())
            setProperty("sha256", metadata.sha256)
            setProperty("installed_at_epoch_millis", metadata.installedAtEpochMillis.toString())
            setProperty("status", metadata.status)
        }
        val temporary = File(directory, "metadata.properties.tmp")
        val destination = File(directory, "metadata.properties")
        temporary.outputStream().buffered().use { properties.store(it, "VYRON model asset metadata") }
        check(temporary.renameTo(destination)) { "Unable to finalize model metadata" }
    }

    private fun moveDirectoryAtomically(source: File, destination: File) {
        try {
            java.nio.file.Files.move(
                source.toPath(),
                destination.toPath(),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            check(source.renameTo(destination)) { "Unable to finalize model import" }
        }
    }

    private fun sanitizeDisplayName(value: String): String {
        val leaf = value.substringAfterLast('/').substringAfterLast('\\')
        val safe = leaf.filter { it >= ' ' && it != '\u007f' }.trim().take(80)
        return safe.ifBlank { "Imported model" }
    }

    private companion object {
        val SHA256_PATTERN = Regex("^[a-f0-9]{64}$")
    }
}
