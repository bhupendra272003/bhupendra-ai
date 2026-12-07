package com.vyronai.mobile.chat

import java.io.File
import java.nio.file.Files
import java.util.UUID
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalConversationStoreTest {
    private class TestKeyProvider : ConversationKeyProvider {
        private var key: SecretKey? = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
        var deleted = false

        override fun getOrCreateKey(): SecretKey {
            return key ?: SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES").also { key = it }
        }

        override fun getExistingKey(): SecretKey? = key

        override fun deleteKey() {
            key = null
            deleted = true
        }
    }

    private fun fixtureDirectory(): File = Files.createTempDirectory("vyron-chat-test").toFile()

    private fun fixtureConversation() = LocalConversation(
        id = UUID.randomUUID().toString(),
        title = "Local test conversation",
        createdAtEpochMs = 100L,
        updatedAtEpochMs = 200L,
        messages = listOf(
            LocalChatMessage(UUID.randomUUID().toString(), LocalMessageRole.USER, "Keep this on device", 110L),
            LocalChatMessage(UUID.randomUUID().toString(), LocalMessageRole.ASSISTANT, "Stored with encryption", 120L)
        )
    )

    @Test
    fun savesAndReadsEncryptedConversation() = runTest {
        val root = fixtureDirectory()
        try {
            val keys = TestKeyProvider()
            val store = LocalConversationStore(root, AesGcmConversationCipher(keys))
            val expected = fixtureConversation()
            store.save(expected)

            val file = File(root, "${expected.id}.vchat")
            assertTrue(file.isFile)
            assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("Keep this on device"))
            assertEquals(expected, store.read(expected.id))
            assertEquals(listOf(expected), store.readAll())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsTamperedCiphertext() = runTest {
        val root = fixtureDirectory()
        try {
            val store = LocalConversationStore(root, AesGcmConversationCipher(TestKeyProvider()))
            val conversation = fixtureConversation()
            store.save(conversation)
            val file = File(root, "${conversation.id}.vchat")
            val bytes = file.readBytes()
            bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x01).toByte()
            file.writeBytes(bytes)

            assertThrows(Exception::class.java) { kotlinx.coroutines.runBlocking { store.read(conversation.id) } }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsUnsafeConversationIdentifier() = runTest {
        val root = fixtureDirectory()
        try {
            val store = LocalConversationStore(root, AesGcmConversationCipher(TestKeyProvider()))
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { store.read("../../private") }
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun deleteOneConversationKeepsOtherConversation() = runTest {
        val root = fixtureDirectory()
        try {
            val store = LocalConversationStore(root, AesGcmConversationCipher(TestKeyProvider()))
            val first = fixtureConversation()
            val second = fixtureConversation()
            store.save(first)
            store.save(second)
            store.delete(first.id)

            assertNull(store.read(first.id))
            assertNotNull(store.read(second.id))
        } finally {
            root.deleteRecursively()
        }
    }


    @Test
    fun failsClosedWhenEncryptionKeyIsMissing() = runTest {
        val root = fixtureDirectory()
        try {
            val keys = TestKeyProvider()
            val store = LocalConversationStore(root, AesGcmConversationCipher(keys))
            val conversation = fixtureConversation()
            store.save(conversation)
            keys.deleteKey()

            assertThrows(IllegalStateException::class.java) {
                kotlinx.coroutines.runBlocking { store.read(conversation.id) }
            }
            assertTrue(File(root, "${conversation.id}.vchat").isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun deleteAllRemovesFilesAndErasesEncryptionKey() = runTest {
        val root = fixtureDirectory()
        try {
            val keys = TestKeyProvider()
            val store = LocalConversationStore(root, AesGcmConversationCipher(keys))
            store.save(fixtureConversation())
            store.deleteAll()

            assertTrue(root.listFiles().orEmpty().isEmpty())
            assertTrue(keys.deleted)
        } finally {
            root.deleteRecursively()
        }
    }
}
