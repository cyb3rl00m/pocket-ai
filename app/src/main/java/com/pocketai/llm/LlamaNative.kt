package com.pocketai.llm

/** JNI surface of app/src/main/cpp/pocket_llm.cpp. Call only from [LlamaEngine]'s single thread. */
object LlamaNative {
    init {
        System.loadLibrary("pocketllm")
    }

    external fun init(nativeLibDir: String)
    external fun load(path: String, nCtx: Int, nThreads: Int): Int
    external fun contextSize(): Int
    external fun contextUsed(): Int
    external fun generatedCount(): Int
    external fun modelInfo(): String
    external fun startCompletion(roles: Array<String>, contents: Array<String>, nPredict: Int): Int
    external fun nextToken(): ByteArray?
    external fun setSampling(temp: Float, topK: Int, topP: Float)
    external fun flush()
    external fun unload()
}
