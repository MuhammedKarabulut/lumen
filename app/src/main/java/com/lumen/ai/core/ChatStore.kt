package com.lumen.ai.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val streaming: Boolean = false,
    val tokensPerSecond: Float = 0f,
    val attachmentName: String? = null,
    val attachmentText: String? = null,
    val imagePath: String? = null
) {
    /** Modele gönderilecek tam metin (ek dosya varsa bağlam olarak eklenir). */
    fun promptContent(): String {
        val attachment = attachmentText
        return if (attachment.isNullOrBlank()) content else {
            "Kullanıcının eklediği dosya (${attachmentName ?: "dosya"}):\n```\n$attachment\n```\n\n$content"
        }
    }
}

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Yeni sohbet",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

data class ConversationMeta(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messageCount: Int
)

class ChatStore(context: Context) {

    private val file = File(context.filesDir, "conversations.json")
    private val legacyFile = File(context.filesDir, "conversation.json")

    fun loadAll(): List<Conversation> {
        val result = mutableListOf<Conversation>()
        if (file.exists()) {
            runCatching {
                val root = JSONObject(file.readText())
                val arr = root.optJSONArray("conversations") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    result += parseConversation(arr.getJSONObject(i))
                }
            }
        }
        if (result.isEmpty()) {
            result += migrateLegacy()
        }
        return result.filter { it.messages.isNotEmpty() }
            .sortedByDescending { it.updatedAt }
    }

    fun saveAll(conversations: List<Conversation>) {
        runCatching {
            val arr = JSONArray()
            conversations.take(60).forEach { conversation ->
                arr.put(serializeConversation(conversation))
            }
            file.writeText(JSONObject().put("conversations", arr).toString())
        }
    }

    fun clear() {
        runCatching { file.delete() }
        runCatching { legacyFile.delete() }
    }

    private fun migrateLegacy(): List<Conversation> {
        if (!legacyFile.exists()) return emptyList()
        return runCatching {
            val root = JSONObject(legacyFile.readText())
            val arr = root.optJSONArray("messages") ?: return emptyList()
            val messages = mutableListOf<ChatMessage>()
            for (i in 0 until arr.length()) {
                messages += parseMessage(arr.getJSONObject(i))
            }
            if (messages.isEmpty()) return emptyList()
            val title = messages.firstOrNull { it.role == "user" }?.content?.take(42) ?: "Geçmiş sohbet"
            listOf(Conversation(title = title, messages = messages))
        }.getOrDefault(emptyList())
    }

    private fun parseConversation(obj: JSONObject): Conversation {
        val arr = obj.optJSONArray("messages") ?: JSONArray()
        val messages = mutableListOf<ChatMessage>()
        for (i in 0 until arr.length()) {
            messages += parseMessage(arr.getJSONObject(i))
        }
        return Conversation(
            id = obj.optString("id", UUID.randomUUID().toString()),
            title = obj.optString("title", "Sohbet"),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
            messages = messages
        )
    }

    private fun parseMessage(o: JSONObject): ChatMessage = ChatMessage(
        id = o.optString("id", UUID.randomUUID().toString()),
        role = o.optString("role", "user"),
        content = o.optString("content", ""),
        timestamp = o.optLong("ts", System.currentTimeMillis()),
        tokensPerSecond = o.optDouble("tps", 0.0).toFloat(),
        attachmentName = o.optString("attachmentName", "").ifBlank { null },
        attachmentText = o.optString("attachmentText", "").ifBlank { null },
        imagePath = o.optString("imagePath", "").ifBlank { null }
    )

    private fun serializeConversation(conversation: Conversation): JSONObject {
        val arr = JSONArray()
        conversation.messages.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("role", m.role)
                    put("content", m.content)
                    put("ts", m.timestamp)
                    put("tps", m.tokensPerSecond.toDouble())
                    if (m.attachmentName != null) put("attachmentName", m.attachmentName)
                    if (m.attachmentText != null) put("attachmentText", m.attachmentText)
                    if (m.imagePath != null) put("imagePath", m.imagePath)
                }
            )
        }
        return JSONObject().apply {
            put("id", conversation.id)
            put("title", conversation.title)
            put("createdAt", conversation.createdAt)
            put("updatedAt", conversation.updatedAt)
            put("messages", arr)
        }
    }
}
