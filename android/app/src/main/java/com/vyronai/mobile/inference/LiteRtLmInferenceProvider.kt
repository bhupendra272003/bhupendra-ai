package com.vyronai.mobile.inference

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

/**
 * CPU-first, fully local LiteRT-LM adapter.
 *
 * The caller must pass a model file that has already passed integrity and
 * compatibility preflight. This adapter never downloads models or calls a server.
 */
class LiteRtLmInferenceProvider(
    private val modelFile: File,
    private val cacheDirectory: File,
    private val systemInstruction: String = "You are VYRON AI, a helpful on-device assistant."
) : InferenceProvider, AutoCloseable {
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "vyron-litertlm").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    @Volatile private var closed = false

    override suspend fun generateReply(prompt: String): InferenceResult {
        if (prompt.isBlank()) return InferenceResult.Success("")
        if (closed) return InferenceResult.ModelNotReady
        return withContext(dispatcher) {
            if (closed || !modelFile.isFile || modelFile.length() <= 0L) {
                return@withContext InferenceResult.ModelNotReady
            }
            try {
                if (conversation == null) initialize()
                val output = StringBuilder()
                // The published 0.19.1 Android artifact exposes the Flow overload as sendMessageAsync(text).
                checkNotNull(conversation).sendMessageAsync(prompt).collect { chunk ->
                    output.append(chunk.toString())
                }
                val reply = output.toString().trim()
                if (reply.isEmpty()) InferenceResult.RuntimeFailure
                else InferenceResult.Success(reply)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: OutOfMemoryError) {
                releaseEngineOnWorker()
                InferenceResult.InsufficientResources
            } catch (_: Exception) {
                InferenceResult.RuntimeFailure
            }
        }
    }

    override suspend fun restoreConversation(history: List<InferenceTurn>) {
        if (closed) return
        withContext(dispatcher) {
            if (closed || !modelFile.isFile || modelFile.length() <= 0L) return@withContext
            try {
                if (engine == null) {
                    initialize(history)
                } else {
                    conversation?.close()
                    conversation = checkNotNull(engine).createConversation(conversationConfig(history))
                }
            } catch (_: OutOfMemoryError) {
                releaseEngineOnWorker()
            } catch (_: Exception) {
                conversation = null
            }
        }
    }

    private fun conversationConfig(history: List<InferenceTurn>) = ConversationConfig(
        systemInstruction = Contents.of(systemInstruction),
        // Restore a bounded recent window to avoid unbounded prompt growth on low-memory phones.
        initialMessages = history
            .filter { it.text.isNotBlank() }
            .takeLast(12)
            .map { if (it.fromUser) Message.user(it.text) else Message.model(it.text) }
    )

    private fun initialize(history: List<InferenceTurn> = emptyList()) {
        check(!closed) { "Inference provider is closed." }
        if (!cacheDirectory.exists() && !cacheDirectory.mkdirs()) {
            error("Unable to create the private inference cache.")
        }
        val candidate = Engine(
            EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                cacheDir = cacheDirectory.absolutePath
            )
        )
        // Keep ownership local until both native initialization and conversation creation succeed.
        try {
            candidate.initialize()
            val createdConversation = candidate.createConversation(conversationConfig(history))
            engine = candidate
            conversation = createdConversation
        } catch (error: OutOfMemoryError) {
            try { candidate.close() } catch (_: Exception) { }
            throw error
        } catch (error: Exception) {
            try { candidate.close() } catch (_: Exception) { }
            throw error
        }
    }

    private fun releaseEngineOnWorker() {
        try {
            conversation?.close()
        } catch (_: Exception) {
        } finally {
            conversation = null
            try {
                engine?.close()
            } catch (_: Exception) {
            } finally {
                engine = null
            }
        }
    }

    /**
     * Queues cleanup behind any active generation so native objects are never
     * closed while a token stream is using them. Call from a lifecycle owner.
     */
    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        try {
            executor.execute { releaseEngineOnWorker() }
        } finally {
            dispatcher.close()
            executor.shutdown()
        }
    }
}
