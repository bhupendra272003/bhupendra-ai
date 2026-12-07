package com.vyronai.mobile.chat

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalConversationStore(
    private val directory: File,
    private val cipher: AesGcmConversationCipher
) {
    suspend fun save(conversation: LocalConversation) = withContext(Dispatchers.IO) {
        validate(conversation)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Unable to create private conversation storage")
        }
        val plain = encode(conversation)
        val aad = authenticatedData(conversation.id)
        val encrypted = cipher.encrypt(plain, aad)
        val target = File(directory, "${conversation.id}.vchat")
        val temporary = File(directory, ".${conversation.id}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                DataOutputStream(stream).use { output ->
                    output.writeInt(MAGIC)
                    output.writeInt(FORMAT_VERSION)
                    output.writeUTF(conversation.id)
                    output.writeInt(encrypted.nonce.size)
                    output.write(encrypted.nonce)
                    output.writeInt(encrypted.ciphertext.size)
                    output.write(encrypted.ciphertext)
                    output.flush()
                    stream.fd.sync()
                }
            }
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    suspend fun readAll(): List<LocalConversation> = withContext(Dispatchers.IO) {
        if (!directory.exists()) return@withContext emptyList()
        directory.listFiles { file -> file.isFile && file.name.endsWith(FILE_EXTENSION) }
            .orEmpty()
            .map { readFile(it) }
            .sortedByDescending { it.updatedAtEpochMs }
    }

    suspend fun read(id: String): LocalConversation? = withContext(Dispatchers.IO) {
        val safeId = canonicalId(id)
        val file = File(directory, "$safeId$FILE_EXTENSION")
        if (!file.isFile) null else readFile(file)
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val safeId = canonicalId(id)
        val file = File(directory, "$safeId$FILE_EXTENSION")
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("Unable to delete local conversation")
        }
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        if (directory.exists()) {
            directory.listFiles().orEmpty().forEach { file ->
                if (file.isFile && (file.name.endsWith(FILE_EXTENSION) || file.name.endsWith(".tmp"))) {
                    if (!file.delete()) throw IllegalStateException("Unable to delete local conversation data")
                }
            }
        }
        cipherKeyDeletion()
    }

    private fun cipherKeyDeletion() {
        // Key deletion is exposed by the key provider through the explicit erase method below.
        keyDeletion?.invoke()
    }

    private var keyDeletion: (() -> Unit)? = null

    fun setKeyDeletionAction(action: () -> Unit) {
        keyDeletion = action
    }

    private fun readFile(file: File): LocalConversation {
        require(file.length() in MIN_ENVELOPE_BYTES..MAX_ENVELOPE_BYTES) { "Invalid conversation file size" }
        DataInputStream(file.inputStream().buffered()).use { input ->
            require(input.readInt() == MAGIC) { "Invalid conversation file" }
            require(input.readInt() == FORMAT_VERSION) { "Unsupported conversation format" }
            val id = canonicalId(input.readUTF())
            require(file.name == "$id$FILE_EXTENSION") { "Conversation identifier does not match file" }
            val nonceSize = input.readInt()
            require(nonceSize == AesGcmConversationCipher.GCM_NONCE_BYTES) { "Invalid nonce size" }
            val nonce = ByteArray(nonceSize).also(input::readFully)
            val ciphertextSize = input.readInt()
            require(ciphertextSize in GCM_TAG_BYTES..MAX_ENVELOPE_BYTES) { "Invalid encrypted payload size" }
            val ciphertext = ByteArray(ciphertextSize).also(input::readFully)
            require(input.read() == -1) { "Unexpected trailing conversation data" }
            val plaintext = cipher.decrypt(nonce, ciphertext, authenticatedData(id))
            return decode(plaintext).also { require(it.id == id) { "Conversation identity mismatch" } }
        }
    }

    private fun encode(value: LocalConversation): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeUTF(value.id)
            output.writeUTF(value.title)
            output.writeLong(value.createdAtEpochMs)
            output.writeLong(value.updatedAtEpochMs)
            output.writeInt(value.messages.size)
            value.messages.forEach { message ->
                output.writeUTF(message.id)
                output.writeUTF(message.role.name)
                output.writeUTF(message.text)
                output.writeLong(message.createdAtEpochMs)
            }
        }
        return bytes.toByteArray().also { require(it.size <= MAX_PLAINTEXT_BYTES) { "Conversation is too large" } }
    }

    private fun decode(bytes: ByteArray): LocalConversation {
        require(bytes.size <= MAX_PLAINTEXT_BYTES) { "Conversation is too large" }
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val id = canonicalId(input.readUTF())
            val title = input.readUTF()
            val created = input.readLong()
            val updated = input.readLong()
            val count = input.readInt()
            require(count in 0..MAX_MESSAGES) { "Invalid message count" }
            val messages = List(count) {
                LocalChatMessage(
                    id = input.readUTF(),
                    role = LocalMessageRole.valueOf(input.readUTF()),
                    text = input.readUTF(),
                    createdAtEpochMs = input.readLong()
                )
            }
            require(input.read() == -1) { "Unexpected trailing conversation content" }
            return LocalConversation(id, title, created, updated, messages).also(::validate)
        }
    }

    private fun validate(value: LocalConversation) {
        canonicalId(value.id)
        require(value.title.length <= MAX_TITLE_CHARS) { "Conversation title is too long" }
        require(value.messages.size <= MAX_MESSAGES) { "Conversation has too many messages" }
        value.messages.forEach {
            canonicalId(it.id)
            require(it.text.length <= MAX_MESSAGE_CHARS) { "Message is too long" }
        }
    }

    private fun authenticatedData(id: String): ByteArray =
        "$MAGIC:$FORMAT_VERSION:$id".toByteArray(Charsets.UTF_8)

    private fun canonicalId(value: String): String {
        val parsed = UUID.fromString(value)
        require(parsed.toString() == value.lowercase()) { "Invalid conversation identifier" }
        return parsed.toString()
    }

    companion object {
        private const val MAGIC = 0x56594348
        private const val FORMAT_VERSION = 1
        private const val FILE_EXTENSION = ".vchat"
        private const val GCM_TAG_BYTES = 16
        private const val MIN_ENVELOPE_BYTES = 4 + 4 + 2 + 12 + 4 + GCM_TAG_BYTES
        private const val MAX_ENVELOPE_BYTES = 2 * 1024 * 1024
        private const val MAX_PLAINTEXT_BYTES = 1024 * 1024
        private const val MAX_MESSAGES = 100
        private const val MAX_TITLE_CHARS = 200
        private const val MAX_MESSAGE_CHARS = 10_000
    }
}
