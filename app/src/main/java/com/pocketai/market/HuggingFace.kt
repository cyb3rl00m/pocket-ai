package com.pocketai.market

import com.pocketai.device.DeviceProfile
import com.pocketai.device.Fit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class HfModel(
    val id: String,
    val downloads: Long = 0,
    val likes: Long = 0,
    val paramsB: Double? = HuggingFace.parseParamsB(id),
    val blurb: String? = null,
    val tags: List<String> = emptyList(),
    val pipeline: String? = null,
    val createdAt: String? = null,
) {
    val name: String get() = id.substringAfter('/').removeSuffix("-GGUF").removeSuffix("-gguf")
    val author: String get() = id.substringBefore('/')

    /** Size of a typical 4-bit file, good enough to rate a model before its file list is fetched. */
    val estimatedBytes: Long? get() = paramsB?.let { (it * 0.62e9).toLong() }

    /** Weights plus KV cache and runtime buffers. */
    val estimatedRamBytes: Long? get() = estimatedBytes?.let { (it * 1.25 + 400e6).toLong() }
}

data class GgufFile(val path: String, val size: Long) {
    val fileName: String get() = path.substringAfterLast('/')
    val quant: String
        get() = QUANT.find(fileName)?.value?.uppercase() ?: "GGUF"

    companion object {
        private val QUANT = Regex("(?i)(IQ\\d_[A-Z]+|Q\\d_K_[SML]|Q\\d_K|Q\\d_\\d|BF16|F16|F32)")
    }
}

/** Public Hugging Face Hub API. No account needed for non-gated GGUF repos. */
object HuggingFace {
    /** "huggingface.co" or a mirror such as "hf-mirror.com" (Settings › Download source). */
    @Volatile
    var host = "huggingface.co"
    val BASE: String get() = "https://$host"

    /** Phone-friendly picks; shown in "For you" when the scanner says they fit. */
    val curated = listOf(
        HfModel("bartowski/Qwen2.5-0.5B-Instruct-GGUF", paramsB = 0.5, blurb = "Tiny and very fast. Fine for quick answers on any phone."),
        HfModel("bartowski/google_gemma-3-1b-it-GGUF", paramsB = 1.0, blurb = "Google Gemma 3, small and friendly."),
        HfModel("bartowski/Llama-3.2-1B-Instruct-GGUF", paramsB = 1.2, blurb = "Meta Llama 3.2, small and quick."),
        HfModel("bartowski/Qwen2.5-1.5B-Instruct-GGUF", paramsB = 1.5, blurb = "Good balance of speed and smarts."),
        HfModel("unsloth/Qwen3-1.7B-GGUF", paramsB = 1.7, blurb = "Qwen 3 with step-by-step thinking."),
        HfModel("bartowski/SmolLM2-1.7B-Instruct-GGUF", paramsB = 1.7, blurb = "Hugging Face SmolLM2, built for devices."),
        HfModel("bartowski/Qwen2.5-3B-Instruct-GGUF", paramsB = 3.1, blurb = "Strong all-rounder for mid-range phones."),
        HfModel("bartowski/Llama-3.2-3B-Instruct-GGUF", paramsB = 3.2, blurb = "Meta Llama 3.2, solid writing and chat."),
        HfModel("bartowski/Phi-3.5-mini-instruct-GGUF", paramsB = 3.8, blurb = "Microsoft Phi 3.5, good at reasoning."),
        HfModel("bartowski/google_gemma-3-4b-it-GGUF", paramsB = 3.9, blurb = "Gemma 3 4B, great quality per size."),
        HfModel("unsloth/Qwen3-4B-GGUF", paramsB = 4.0, blurb = "Qwen 3 4B, smart with thinking mode."),
        HfModel("bartowski/Qwen2.5-7B-Instruct-GGUF", paramsB = 7.6, blurb = "Desktop-class quality. Needs 12 GB+ RAM."),
        HfModel("bartowski/Meta-Llama-3.1-8B-Instruct-GGUF", paramsB = 8.0, blurb = "Llama 3.1 8B. Needs 12 GB+ RAM."),
        HfModel("unsloth/Qwen3-8B-GGUF", paramsB = 8.2, blurb = "Qwen 3 8B. Needs 12 GB+ RAM."),
    )

    enum class Sort(val api: String) { TRENDING("trendingScore"), POPULAR("downloads"), NEWEST("createdAt") }

    /** GGUF chat models, newest data from the Hub, filtered to what can run on [device]. */
    suspend fun list(sort: Sort, search: String?, device: DeviceProfile, includeTooHeavy: Boolean = false): List<HfModel> {
        val q = buildString {
            append("$BASE/api/models?filter=gguf&sort=${sort.api}&direction=-1&limit=200")
            if (!search.isNullOrBlank()) append("&search=").append(URLEncoder.encode(search.trim(), "UTF-8"))
        }
        val arr = JSONArray(get(q))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { o ->
                val tags = o.optJSONArray("tags")?.let { t -> (0 until t.length()).map { t.getString(it) } }.orEmpty()
                HfModel(
                    o.getString("id"), o.optLong("downloads"), o.optLong("likes"),
                    tags = tags.filter { t -> ':' !in t && t !in NOISE_TAGS }.take(5),
                    pipeline = o.optString("pipeline_tag").ifBlank { null },
                    createdAt = o.optString("createdAt").take(10).ifBlank { null },
                )
            }
            .filter { isChatModel(it.id) }
            .filter { m -> m.paramsB != null && (includeTooHeavy || m.paramsB <= device.maxParamsB) }
    }

    suspend fun files(repo: String): List<GgufFile> {
        val arr = JSONArray(get("$BASE/api/models/$repo/tree/main?recursive=true"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optString("type") == "file" }
            .map { o -> GgufFile(o.getString("path"), o.optJSONObject("lfs")?.optLong("size") ?: o.optLong("size")) }
            .filter { f ->
                f.path.endsWith(".gguf", true) &&
                    !f.path.contains("mmproj", true) &&
                    !SPLIT.containsMatchIn(f.path) // multi-part files are not supported by the single-file loader
            }
            .sortedBy { it.size }
    }

    fun downloadUrl(repo: String, path: String): String =
        "$BASE/$repo/resolve/main/" + path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private val PREFERRED = listOf(
        "Q4_K_M", "Q4_K_S", "IQ4_XS", "Q4_0", "IQ4_NL", "Q4_1", "Q5_K_M", "Q5_K_S",
        "Q3_K_L", "Q3_K_M", "Q6_K", "Q8_0", "IQ3_M", "IQ3_XS", "Q3_K_S", "Q2_K",
    )

    /** Best-quality 4-bit-ish file that still fits; otherwise the smallest one. */
    fun pickDefault(files: List<GgufFile>, device: DeviceProfile): GgufFile? {
        val fitting = files.filter { device.fit(it.size) != Fit.TOO_BIG }
        return PREFERRED.firstNotNullOfOrNull { q -> fitting.firstOrNull { it.quant == q } }
            ?: fitting.lastOrNull()
            ?: files.minByOrNull { it.size }
    }

    private val NOISE_TAGS = setOf("gguf", "endpoints_compatible", "conversational", "transformers", "safetensors", "imatrix")
    private val SPLIT = Regex("-\\d{5}-of-\\d{5}\\.gguf$", RegexOption.IGNORE_CASE)
    private val PARAMS = Regex("(?i)(?<![a-z0-9.])(?:(\\d+)x)?(\\d+(?:\\.\\d+)?)([bm])(?![a-z])")
    private val NOT_CHAT = Regex(
        "(?i)(^|[-_/.])(vl|embed\\w*|rerank\\w*|vision|tts|whisper|ocr|clip|asr|bge|gte|e5|mmproj|reward|guard|coder-?embed)([-_/.]|$)"
    )

    /** "Qwen2.5-7B" -> 7.0, "SmolLM2-360M" -> 0.36, "Mixtral-8x7B" -> 56.0; null when the name has no size. */
    fun parseParamsB(id: String): Double? {
        val name = id.substringAfter('/').replace('_', '-')
        return PARAMS.findAll(name).mapNotNull { m ->
            val n = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            val experts = m.groupValues[1].toDoubleOrNull() ?: 1.0
            experts * if (m.groupValues[3].equals("m", true)) n / 1000 else n
        }.maxOrNull()
    }

    fun isChatModel(id: String): Boolean = !NOT_CHAT.containsMatchIn(id.substringAfter('/'))

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "PocketAI-Android")
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        try {
            if (c.responseCode !in 200..299) error("Hugging Face answered HTTP ${c.responseCode}")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
