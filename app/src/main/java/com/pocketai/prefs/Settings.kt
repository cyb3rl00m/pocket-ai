package com.pocketai.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** App settings in SharedPreferences, exposed as StateFlows for Compose. */
class Settings(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    inner class Pref<T>(private val key: String, private val default: T) {
        private val flow = MutableStateFlow(read())
        val state: StateFlow<T> = flow
        val value: T get() = flow.value

        @Suppress("UNCHECKED_CAST")
        private fun read(): T = when (default) {
            is Float -> p.getFloat(key, default)
            is Int -> p.getInt(key, default)
            is Boolean -> p.getBoolean(key, default)
            is String -> p.getString(key, default)
            is Set<*> -> p.getStringSet(key, default as Set<String>)?.toSet()
            else -> error("unsupported pref type")
        } as T

        @Suppress("UNCHECKED_CAST")
        fun set(v: T) {
            flow.value = v
            p.edit().apply {
                when (v) {
                    is Float -> putFloat(key, v)
                    is Int -> putInt(key, v)
                    is Boolean -> putBoolean(key, v)
                    is String -> putString(key, v)
                    is Set<*> -> putStringSet(key, v as Set<String>)
                }
            }.apply()
        }

        fun reset() = set(default)
    }

    // AI engine
    val temperature = Pref("temperature", 0.7f)
    val topK = Pref("top_k", 64)
    val topP = Pref("top_p", 0.95f)
    val maxTokens = Pref("max_tokens", 2048)

    // AI skills / voice
    val artifactMode = Pref("artifact_mode", true)
    val autoReadAloud = Pref("auto_read_aloud", false)
    val speechRate = Pref("speech_rate", 1.0f)

    // Hub
    val downloadSource = Pref("download_source", "huggingface.co")
    val hideTooHeavy = Pref("hide_too_heavy", true)
    val bookmarks = Pref("bookmarks", emptySet<String>())

    /** Model key used by the + button and Studio tools. Empty = first installed model. */
    val activeModel = Pref("active_model", "")

    fun resetEngine() {
        temperature.reset(); topK.reset(); topP.reset(); maxTokens.reset()
    }

    fun toggleBookmark(id: String) {
        val b = bookmarks.value
        bookmarks.set(if (id in b) b - id else b + id)
    }
}
