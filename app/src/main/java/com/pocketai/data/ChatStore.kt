package com.pocketai.data

import android.content.Context
import com.pocketai.llm.GenStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Attachment(val name: String, val kind: String)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val text: String,
    val attachments: List<Attachment> = emptyList(),
    /** Text pulled out of attachments; sent to the model, not shown in the bubble. */
    val extracted: String = "",
    val stats: GenStats? = null,
    val error: Boolean = false,
) {
    val promptText: String get() = if (extracted.isBlank()) text else "$text\n\n$extracted"
}

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New chat",
    val modelKey: String,
    /** Studio tool this chat was started from, or null for a plain chat. */
    val toolId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList(),
)

/** Chat history, one JSON file per conversation in app-private storage. */
class ChatStore(context: Context) {
    private val dir = File(context.filesDir, "chats").apply { mkdirs() }

    private val _all = MutableStateFlow(load())
    val conversations: StateFlow<List<Conversation>> = _all

    fun get(id: String) = _all.value.firstOrNull { it.id == id }

    @Synchronized
    fun save(c: Conversation) {
        if (c.messages.isEmpty()) return
        File(dir, "${c.id}.json").writeText(toJson(c).toString())
        _all.value = (_all.value.filterNot { it.id == c.id } + c).sortedByDescending { it.updatedAt }
    }

    @Synchronized
    fun delete(id: String) {
        File(dir, "$id.json").delete()
        _all.value = _all.value.filterNot { it.id == id }
    }

    @Synchronized
    fun clearAll() {
        dir.listFiles()?.forEach { it.delete() }
        _all.value = emptyList()
    }

    /** All chats as one JSON array (Settings › Storage › Export All Chats). */
    fun exportAll(): String = JSONArray().apply { _all.value.forEach { put(toJson(it)) } }.toString(2)

    /** Adds chats from an export; existing chats with the same id are replaced. Returns how many were read. */
    fun importAll(json: String): Int {
        val arr = JSONArray(json)
        val list = (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
        list.forEach { save(it) }
        return list.size
    }

    private fun load(): List<Conversation> =
        (dir.listFiles() ?: emptyArray()).mapNotNull { f -> runCatching { fromJson(JSONObject(f.readText())) }.getOrNull() }
            .sortedByDescending { it.updatedAt }

    private fun toJson(c: Conversation) = JSONObject()
        .put("id", c.id).put("title", c.title).put("model", c.modelKey).put("tool", c.toolId ?: "").put("updated", c.updatedAt)
        .put("messages", JSONArray().apply {
            c.messages.forEach { m ->
                put(JSONObject().put("id", m.id).put("role", m.role).put("text", m.text)
                    .put("extracted", m.extracted).put("error", m.error)
                    .put("attachments", JSONArray().apply {
                        m.attachments.forEach { put(JSONObject().put("name", it.name).put("kind", it.kind)) }
                    })
                    .apply {
                        m.stats?.let { s ->
                            put("stats", JSONObject().put("tps", s.tokensPerSec).put("sec", s.seconds)
                                .put("ctx", s.contextPercent).put("tokens", s.tokens))
                        }
                    })
            }
        })

    private fun fromJson(o: JSONObject): Conversation {
        val msgs = o.getJSONArray("messages")
        return Conversation(
            id = o.getString("id"),
            title = o.optString("title", "Chat"),
            modelKey = o.optString("model"),
            toolId = o.optString("tool").ifBlank { null },
            updatedAt = o.optLong("updated"),
            messages = (0 until msgs.length()).map { msgs.getJSONObject(it) }.map { m ->
                val atts = m.optJSONArray("attachments") ?: JSONArray()
                ChatMessage(
                    id = m.getString("id"),
                    role = m.getString("role"),
                    text = m.optString("text"),
                    extracted = m.optString("extracted"),
                    error = m.optBoolean("error"),
                    attachments = (0 until atts.length()).map { atts.getJSONObject(it) }
                        .map { Attachment(it.getString("name"), it.getString("kind")) },
                    stats = m.optJSONObject("stats")?.let {
                        GenStats(it.getDouble("tps"), it.getDouble("sec"), it.getInt("ctx"), it.getInt("tokens"))
                    },
                )
            },
        )
    }
}
