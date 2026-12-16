package com.pocketai.ui.chat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketai.PocketApp
import com.pocketai.attach.ReadAttachment
import com.pocketai.data.ChatMessage
import com.pocketai.data.Conversation
import com.pocketai.llm.GenEvent
import com.pocketai.llm.GenStats
import com.pocketai.llm.LlmMessage
import com.pocketai.llm.Sampling
import com.pocketai.studio.StudioTool
import com.pocketai.studio.ToolInput
import com.pocketai.studio.Tools
import com.pocketai.voice.SpeechInput
import com.pocketai.voice.Speaker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VoiceState { OFF, LISTENING, THINKING, SPEAKING }

data class ChatUi(
    val conversation: Conversation? = null,
    val modelLoading: Boolean = false,
    val modelReady: Boolean = false,
    val generating: Boolean = false,
    val streaming: String = "",
    val error: String? = null,
)

private const val SYSTEM_PROMPT =
    "You are Pocket AI, a helpful assistant running fully offline on the user's phone. " +
        "Answer clearly and keep replies reasonably short. When the user shares a file or image, " +
        "its extracted text is included in their message."

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val pocket = app as PocketApp
    private val engine = pocket.engine
    private val store = pocket.chats
    private val settings = pocket.settings

    val installed = pocket.models.models
    val artifactMode = pocket.settings.artifactMode.state
    val conversations = store.conversations

    val ui = MutableStateFlow(ChatUi())
    val input = MutableStateFlow("")
    val pending = MutableStateFlow<List<ReadAttachment>>(emptyList())
    val readingAttachment = MutableStateFlow(false)
    val dictating = MutableStateFlow(false)

    val voice = MutableStateFlow(VoiceState.OFF)
    val voiceHeard = MutableStateFlow("")
    val voiceLevel = MutableStateFlow(0f)
    val voiceReply = MutableStateFlow("")

    private val speech = SpeechInput(app)
    private val speaker = Speaker(app)
    private var voiceOn = false
    private var voiceFailures = 0

    /** Studio tool of the open chat, if any. */
    val tool: StudioTool? get() = Tools.byId(ui.value.conversation?.toolId)

    init {
        speaker.setOnIdle { if (voiceOn && !ui.value.generating) listenVoice() }
    }

    fun modelName(key: String?) =
        pocket.models.find(key)?.displayName ?: key?.substringAfterLast('/')?.removeSuffix(".gguf") ?: "No model"

    // ---- conversations ----

    fun newChat(modelKey: String, toolId: String? = null) {
        reset()
        val t = Tools.byId(toolId)
        ui.value = ChatUi(conversation = Conversation(modelKey = modelKey, toolId = toolId, title = t?.title ?: "New chat"))
        ensureModel(modelKey)
    }

    fun open(id: String) {
        val c = store.get(id) ?: return
        reset()
        ui.value = ChatUi(conversation = c)
        ensureModel(c.modelKey)
    }

    fun close() {
        reset()
        ui.value = ChatUi()
    }

    fun switchModel(key: String) {
        val c = ui.value.conversation ?: return
        val updated = c.copy(modelKey = key)
        ui.update { it.copy(conversation = updated) }
        store.save(updated)
        ensureModel(key)
    }

    fun delete(id: String) = store.delete(id)
    fun clearAll() = store.clearAll()
    fun dismissError() = ui.update { it.copy(error = null) }

    private fun reset() {
        stopVoice()
        engine.stop()
        speech.stop()
        dictating.value = false
        input.value = ""
        pending.value = emptyList()
    }

    private fun ensureModel(key: String) {
        val m = pocket.models.find(key)
        if (m == null || !m.done || !pocket.models.fileOf(m).exists()) {
            ui.update { it.copy(modelReady = false, error = "This chat's model is not installed. Pick another model at the top.") }
            return
        }
        ui.update { it.copy(modelLoading = true, modelReady = false) }
        viewModelScope.launch {
            val r = runCatching { engine.load(pocket.models.fileOf(m).absolutePath) }
            ui.update {
                it.copy(modelLoading = false, modelReady = r.isSuccess, error = r.exceptionOrNull()?.message)
            }
        }
    }

    // ---- attachments ----

    fun addAttachment(uri: Uri) {
        readingAttachment.value = true
        viewModelScope.launch {
            runCatching { pocket.attachments.read(uri, maxChars = pocket.device.contextTokens * 2) }
                .onSuccess { pending.value = pending.value + it }
                .onFailure { e -> ui.update { it.copy(error = "Could not read that file: ${e.message}") } }
            readingAttachment.value = false
        }
    }

    fun removeAttachment(index: Int) {
        pending.value = pending.value.filterIndexed { i, _ -> i != index }
    }

    // ---- sending ----

    fun send() {
        val text = input.value.trim()
        if (text.isEmpty() && pending.value.isEmpty()) return
        input.value = ""
        val url = Regex("https?://\\S+").find(text)?.value
        if (tool?.input == ToolInput.URL && url != null && pending.value.none { it.attachment.kind == "web" }) {
            // Web Article Summarizer: download the page first, then send it with the message.
            readingAttachment.value = true
            viewModelScope.launch {
                runCatching { pocket.attachments.readUrl(url, maxChars = pocket.device.contextTokens * 2) }
                    .onSuccess { pending.value = pending.value + it }
                    .onFailure { e -> ui.update { it.copy(error = "Could not open the page: ${e.message}") } }
                readingAttachment.value = false
                sendText(text, voiceMode = false)
            }
            return
        }
        sendText(text, voiceMode = false)
    }

    fun stopGenerating() = engine.stop()

    private fun sendText(text: String, voiceMode: Boolean) {
        val c = ui.value.conversation ?: return
        if (!ui.value.modelReady || ui.value.generating) return
        val atts = pending.value
        pending.value = emptyList()
        val user = ChatMessage(
            role = "user",
            text = text,
            attachments = atts.map { it.attachment },
            extracted = atts.joinToString("\n\n") { it.text },
        )
        val title = if (c.messages.isEmpty()) (text.ifBlank { atts.firstOrNull()?.attachment?.name ?: "Chat" }).take(48) else c.title
        val conv = c.copy(title = title, messages = c.messages + user, updatedAt = System.currentTimeMillis())
        ui.update { it.copy(conversation = conv, generating = true, streaming = "") }
        store.save(conv)
        generate(conv, voiceMode)
    }

    private fun generate(conv: Conversation, voiceMode: Boolean) {
        val system = Tools.byId(conv.toolId)?.systemPrompt ?: SYSTEM_PROMPT
        val prompt = listOf(LlmMessage("system", system)) +
            conv.messages.filter { !it.error }.map { LlmMessage(it.role, it.promptText) }
        if (voiceMode) {
            voice.value = VoiceState.THINKING
            voiceReply.value = ""
        }
        viewModelScope.launch {
            val out = StringBuilder()
            var spoken = 0
            var stats: GenStats? = null
            val result = runCatching {
                val sampling = Sampling(settings.temperature.value, settings.topK.value, settings.topP.value)
                engine.generate(prompt, settings.maxTokens.value, sampling).collect { ev ->
                    when (ev) {
                        is GenEvent.Text -> {
                            out.append(ev.chunk)
                            val shown = out.toString()
                            if (ui.value.conversation?.id == conv.id) ui.update { it.copy(streaming = shown) }
                            if (voiceMode && voiceOn) {
                                val visible = visibleAnswer(shown)
                                voiceReply.value = visible
                                val end = lastSentenceEnd(visible, spoken)
                                if (end > spoken) {
                                    speaker.speak(visible.substring(spoken, end))
                                    spoken = end
                                    voice.value = VoiceState.SPEAKING
                                }
                            }
                        }
                        is GenEvent.Done -> stats = ev.stats
                    }
                }
            }
            val failed = result.exceptionOrNull()
            val reply = ChatMessage(
                role = "assistant",
                text = failed?.message?.let { "⚠ $it" } ?: out.toString().trim(),
                stats = stats,
                error = failed != null,
            )
            val latest = (store.get(conv.id) ?: conv)
            val done = latest.copy(messages = latest.messages + reply, updatedAt = System.currentTimeMillis())
            store.save(done)
            if (ui.value.conversation?.id == conv.id) ui.update { it.copy(conversation = done, generating = false, streaming = "") }
            else ui.update { it.copy(generating = false) }

            if (!voiceMode && failed == null && settings.autoReadAloud.value) {
                speaker.setRate(settings.speechRate.value)
                speaker.speak(visibleAnswer(out.toString()))
            }
            if (voiceMode && voiceOn) {
                val visible = visibleAnswer(out.toString())
                if (spoken < visible.length) {
                    speaker.speak(visible.substring(spoken))
                    voice.value = VoiceState.SPEAKING
                }
                if (!speaker.isSpeaking) listenVoice()
            }
        }
    }

    // ---- dictation (mic button) ----

    fun toggleDictation() {
        if (dictating.value) {
            speech.stop()
            dictating.value = false
            return
        }
        val base = input.value.trimEnd()
        fun join(s: String) = if (base.isEmpty()) s else "$base $s"
        dictating.value = true
        speech.listen(
            onPartial = { input.value = join(it) },
            onResult = { if (it.isNotBlank()) input.value = join(it); dictating.value = false },
            onFail = { dictating.value = false },
        )
    }

    // ---- voice conversation mode ----

    fun startVoice() {
        if (!ui.value.modelReady) {
            ui.update { it.copy(error = "Wait for the model to load first.") }
            return
        }
        if (!speech.available) {
            ui.update { it.copy(error = "Speech recognition is not available on this phone.") }
            return
        }
        voiceOn = true
        voiceFailures = 0
        speaker.setRate(settings.speechRate.value)
        listenVoice()
    }

    fun stopVoice() {
        if (!voiceOn && voice.value == VoiceState.OFF) return
        voiceOn = false
        voice.value = VoiceState.OFF
        speech.stop()
        speaker.stop()
        if (ui.value.generating) engine.stop()
    }

    /** Tap while the AI talks: cut it off and listen. */
    fun interruptVoice() {
        if (!voiceOn) return
        speaker.stop()
        if (ui.value.generating) engine.stop() else listenVoice()
    }

    private fun listenVoice() {
        if (!voiceOn) return
        voice.value = VoiceState.LISTENING
        voiceHeard.value = ""
        voiceLevel.value = 0f
        speech.listen(
            onLevel = { voiceLevel.value = it },
            onPartial = { voiceHeard.value = it },
            onResult = { heard ->
                if (!voiceOn) return@listen
                voiceFailures = 0
                if (heard.isBlank()) listenVoice() else {
                    voiceHeard.value = heard
                    sendText(heard, voiceMode = true)
                }
            },
            onFail = { code ->
                if (!voiceOn) return@listen
                if (SpeechInput.isSilence(code) || ++voiceFailures <= 3) {
                    viewModelScope.launch { delay(300); listenVoice() }
                } else {
                    ui.update { it.copy(error = "Speech recognition stopped (error $code).") }
                    stopVoice()
                }
            },
        )
    }

    override fun onCleared() {
        speech.stop()
        speaker.shutdown()
    }
}

/** Answer text without any <think>…</think> reasoning block (also while it is still open). */
fun visibleAnswer(raw: String): String {
    var s = raw
    if ("</think>" in s && "<think>" !in s) s = s.substringAfter("</think>")
    s = s.replace(Regex("(?s)<think>.*?</think>"), "")
    val open = s.indexOf("<think>")
    if (open >= 0) s = s.substring(0, open)
    return s.trimStart()
}

/** Index just after the last finished sentence in [text] beyond [from], or [from] if none. */
private fun lastSentenceEnd(text: String, from: Int): Int {
    var end = from
    for (i in from until text.length - 1) {
        if (text[i] in ".!?…\n" && text[i + 1].isWhitespace()) end = i + 1
    }
    return end
}
