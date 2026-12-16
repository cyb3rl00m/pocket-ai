package com.pocketai.llm

import android.content.Context
import com.pocketai.device.DeviceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

data class LlmMessage(val role: String, val content: String)

data class Sampling(val temperature: Float = 0.7f, val topK: Int = 64, val topP: Float = 0.95f)

data class GenStats(
    val tokensPerSec: Double,
    val seconds: Double,
    val contextPercent: Int,
    val tokens: Int,
)

sealed interface GenEvent {
    data class Text(val chunk: String) : GenEvent
    data class Done(val stats: GenStats) : GenEvent
}

/** Owns the single loaded model. All native calls run on one thread. */
@OptIn(ExperimentalCoroutinesApi::class)
class LlamaEngine(private val app: Context, private val device: DeviceProfile) {
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private var nativeReady = false

    private val _loadedPath = MutableStateFlow<String?>(null)
    val loadedPath: StateFlow<String?> = _loadedPath

    @Volatile
    private var stopRequested = false

    fun stop() {
        stopRequested = true
    }

    suspend fun load(path: String) = withContext(dispatcher) {
        if (_loadedPath.value == path) return@withContext
        if (!nativeReady) {
            LlamaNative.init(app.applicationInfo.nativeLibraryDir)
            nativeReady = true
        }
        _loadedPath.value = null
        val rc = LlamaNative.load(path, device.contextTokens, device.threads)
        if (rc == 1) error("Could not load this model. The file may be incomplete or its architecture is not supported yet.")
        if (rc != 0) error("Not enough memory to open this model. Try a smaller one.")
        _loadedPath.value = path
    }

    /** Empties the KV cache (Settings › Storage › Flush Context Cache). */
    suspend fun flush() = withContext(dispatcher) {
        if (nativeReady) LlamaNative.flush()
    }

    /** Context window of the loaded model in tokens, 0 when none is loaded. */
    suspend fun contextSize(): Int = withContext(dispatcher) { if (nativeReady) LlamaNative.contextSize() else 0 }

    suspend fun unload() = withContext(dispatcher) {
        if (nativeReady) LlamaNative.unload()
        _loadedPath.value = null
    }

    /** Streams the reply to [messages]. Oldest turns are dropped if the chat outgrows the context window. */
    fun generate(messages: List<LlmMessage>, maxTokens: Int = 1024, sampling: Sampling = Sampling()): Flow<GenEvent> = flow {
        stopRequested = false
        LlamaNative.setSampling(sampling.temperature, sampling.topK, sampling.topP)
        val start = System.nanoTime()
        var msgs = messages
        var rc: Int
        while (true) {
            rc = LlamaNative.startCompletion(
                msgs.map { it.role }.toTypedArray(),
                msgs.map { it.content }.toTypedArray(),
                maxTokens,
            )
            if (rc != -2) break
            val oldest = msgs.indexOfFirst { it.role != "system" }
            if (oldest < 0 || oldest >= msgs.lastIndex) {
                error("This message is too long for the model's context window (${LlamaNative.contextSize()} tokens).")
            }
            msgs = msgs.filterIndexed { i, _ -> i != oldest }
        }
        if (rc == -1) error("No model loaded.")
        if (rc < 0) error("The model failed while reading the prompt.")

        val genStart = System.nanoTime()
        while (currentCoroutineContext().isActive && !stopRequested) {
            val bytes = LlamaNative.nextToken() ?: break
            if (bytes.isNotEmpty()) emit(GenEvent.Text(String(bytes, Charsets.UTF_8)))
        }
        val end = System.nanoTime()
        val n = LlamaNative.generatedCount()
        val genSec = ((end - genStart) / 1e9).coerceAtLeast(1e-3)
        val size = LlamaNative.contextSize().coerceAtLeast(1)
        emit(
            GenEvent.Done(
                GenStats(
                    tokensPerSec = n / genSec,
                    seconds = (end - start) / 1e9,
                    contextPercent = (LlamaNative.contextUsed() * 100 / size).coerceIn(0, 100),
                    tokens = n,
                )
            )
        )
    }.flowOn(dispatcher)
}
