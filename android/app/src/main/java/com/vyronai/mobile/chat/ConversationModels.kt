package com.vyronai.mobile.chat

enum class LocalMessageRole { USER, ASSISTANT }

data class LocalChatMessage(
    val id: String,
    val role: LocalMessageRole,
    val text: String,
    val createdAtEpochMs: Long
)

data class LocalConversation(
    val id: String,
    val title: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val messages: List<LocalChatMessage>
)
