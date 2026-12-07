package com.vyronai.mobile.chat

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class EncryptedConversationPayload(val nonce: ByteArray, val ciphertext: ByteArray)

interface ConversationKeyProvider {
    fun getOrCreateKey(): SecretKey
    fun getExistingKey(): SecretKey?
    fun deleteKey()
}

class AndroidKeystoreConversationKeyProvider(
    private val alias: String = "vyron_ai_local_conversation_v1"
) : ConversationKeyProvider {
    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    override fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(alias, null) as? SecretKey
    }

    override fun deleteKey() {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }
}

class AesGcmConversationCipher(
    private val keyProvider: ConversationKeyProvider
) {
    fun encrypt(plaintext: ByteArray, authenticatedData: ByteArray): EncryptedConversationPayload {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey())
        cipher.updateAAD(authenticatedData)
        return EncryptedConversationPayload(cipher.iv, cipher.doFinal(plaintext))
    }

    fun destroyKey() = keyProvider.deleteKey()

    fun decrypt(
        nonce: ByteArray,
        ciphertext: ByteArray,
        authenticatedData: ByteArray
    ): ByteArray {
        require(nonce.size == GCM_NONCE_BYTES) { "Invalid conversation nonce" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            keyProvider.getExistingKey() ?: throw IllegalStateException("Local conversation encryption key is unavailable"),
            GCMParameterSpec(GCM_TAG_BITS, nonce)
        )
        cipher.updateAAD(authenticatedData)
        return cipher.doFinal(ciphertext)
    }

    companion object {
        const val GCM_NONCE_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }
}
