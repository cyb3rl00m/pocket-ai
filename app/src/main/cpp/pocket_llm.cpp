// Pocket AI native bridge to llama.cpp.
// One model + one context at a time. Kotlin calls everything from a single thread.

#include <android/log.h>
#include <jni.h>
#include <unistd.h>

#include <algorithm>
#include <string>
#include <vector>

#include "chat.h"
#include "common.h"
#include "llama.h"
#include "sampling.h"

#define TAG "PocketLLM"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static llama_model *g_model = nullptr;
static llama_context *g_ctx = nullptr;
static common_sampler *g_smpl = nullptr;
static common_chat_templates_ptr g_tmpls;
static common_batch g_batch;
static int g_n_batch = 512;

static std::vector<llama_token> g_cache;  // tokens currently held in the KV cache, in order
static std::string g_pending;              // bytes of an incomplete UTF-8 sequence
static int g_n_gen = 0;
static int g_n_predict = 0;
static float g_temp = 0.7f, g_top_p = 0.95f;
static int g_top_k = 64;

static void make_sampler() {
    if (g_smpl) common_sampler_free(g_smpl);
    common_params_sampling sp;
    sp.temp = g_temp;
    sp.top_k = g_top_k;
    sp.top_p = g_top_p;
    sp.penalty_repeat = 1.1f;
    g_smpl = common_sampler_init(g_model, sp);
}

static void log_cb(ggml_log_level level, const char *text, void *) {
    __android_log_print(level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO, TAG, "%s", text);
}

static std::string jstr(JNIEnv *env, jstring s) {
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

static void free_all() {
    if (g_smpl) { common_sampler_free(g_smpl); g_smpl = nullptr; }
    g_tmpls.reset();
    g_batch = common_batch();
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }
    g_cache.clear();
    g_pending.clear();
}

// Length of the longest prefix of s that is complete UTF-8.
static size_t utf8_complete_prefix(const std::string &s) {
    size_t i = 0, n = s.size();
    while (i < n) {
        unsigned char c = s[i];
        size_t len = c < 0x80 ? 1 : (c >> 5) == 0x6 ? 2 : (c >> 4) == 0xE ? 3 : (c >> 3) == 0x1E ? 4 : 1;
        if (i + len > n) break;
        i += len;
    }
    return i;
}

static int decode_range(const std::vector<llama_token> &tokens, size_t from) {
    for (size_t i = from; i < tokens.size(); i += g_n_batch) {
        const size_t n = std::min((size_t) g_n_batch, tokens.size() - i);
        g_batch.clear();
        for (size_t j = 0; j < n; j++) {
            const bool last = (i + j == tokens.size() - 1);
            g_batch.add(tokens[i + j], (llama_pos) (i + j), 0, last);
        }
        if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) return 1;
    }
    return 0;
}

static std::string format_prompt(const std::vector<common_chat_msg> &msgs) {
    common_chat_templates_inputs in;
    in.messages = msgs;
    in.add_generation_prompt = true;
    try {
        in.use_jinja = true;
        return common_chat_templates_apply(g_tmpls.get(), in).prompt.str();
    } catch (const std::exception &e) {
        LOGE("jinja template failed: %s", e.what());
    }
    try {
        in.use_jinja = false;
        return common_chat_templates_apply(g_tmpls.get(), in).prompt.str();
    } catch (const std::exception &e) {
        LOGE("legacy template failed: %s", e.what());
    }
    std::string p;
    for (auto &m: msgs) p += m.role + ": " + m.content + "\n";
    return p + "assistant: ";
}

extern "C" {

JNIEXPORT void JNICALL
Java_com_pocketai_llm_LlamaNative_init(JNIEnv *env, jobject, jstring libDir) {
    llama_log_set(log_cb, nullptr);
    ggml_backend_load_all_from_path(jstr(env, libDir).c_str());
    llama_backend_init();
    LOGI("%s", llama_print_system_info());
}

// Returns 0 on success, 1 = model load failed, 2 = context failed.
JNIEXPORT jint JNICALL
Java_com_pocketai_llm_LlamaNative_load(JNIEnv *env, jobject, jstring path, jint nCtx, jint nThreads) {
    free_all();
    llama_model_params mp = llama_model_default_params();
    g_model = llama_model_load_from_file(jstr(env, path).c_str(), mp);
    if (!g_model) return 1;

    llama_context_params cp = llama_context_default_params();
    const int train = llama_model_n_ctx_train(g_model);
    cp.n_ctx = (uint32_t) std::min((int) nCtx, train > 0 ? train : (int) nCtx);
    cp.n_batch = g_n_batch;
    cp.n_ubatch = g_n_batch;
    cp.n_threads = nThreads;
    cp.n_threads_batch = nThreads;
    g_ctx = llama_init_from_model(g_model, cp);
    if (!g_ctx) { free_all(); return 2; }

    g_batch = common_batch(g_ctx);
    g_tmpls = common_chat_templates_init(g_model, "");
    make_sampler();
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_pocketai_llm_LlamaNative_contextSize(JNIEnv *, jobject) {
    return g_ctx ? (jint) llama_n_ctx(g_ctx) : 0;
}

JNIEXPORT jint JNICALL
Java_com_pocketai_llm_LlamaNative_contextUsed(JNIEnv *, jobject) {
    return (jint) g_cache.size();
}

JNIEXPORT jint JNICALL
Java_com_pocketai_llm_LlamaNative_generatedCount(JNIEnv *, jobject) {
    return g_n_gen;
}

JNIEXPORT jstring JNICALL
Java_com_pocketai_llm_LlamaNative_modelInfo(JNIEnv *env, jobject) {
    if (!g_model) return env->NewStringUTF("");
    char desc[256];
    llama_model_desc(g_model, desc, sizeof(desc));
    return env->NewStringUTF(desc);
}

// Formats the whole conversation, reuses the cached prefix, evaluates the rest.
// Returns prompt token count, -1 not loaded, -2 too long for context, -3 decode error.
JNIEXPORT jint JNICALL
Java_com_pocketai_llm_LlamaNative_startCompletion(JNIEnv *env, jobject, jobjectArray roles,
                                                  jobjectArray contents, jint nPredict) {
    if (!g_ctx) return -1;
    std::vector<common_chat_msg> msgs;
    const jsize n = env->GetArrayLength(roles);
    for (jsize i = 0; i < n; i++) {
        auto r = (jstring) env->GetObjectArrayElement(roles, i);
        auto c = (jstring) env->GetObjectArrayElement(contents, i);
        common_chat_msg m;
        m.role = jstr(env, r);
        m.content = jstr(env, c);
        msgs.push_back(m);
        env->DeleteLocalRef(r);
        env->DeleteLocalRef(c);
    }

    const std::string prompt = format_prompt(msgs);
    std::vector<llama_token> tokens = common_tokenize(g_ctx, prompt, true, true);
    const int n_ctx = (int) llama_n_ctx(g_ctx);
    if ((int) tokens.size() > n_ctx - 128) return -2;

    size_t keep = 0;
    while (keep < g_cache.size() && keep < tokens.size() && g_cache[keep] == tokens[keep]) keep++;
    if (keep == tokens.size()) keep--;  // need at least one token to get fresh logits

    llama_memory_t mem = llama_get_memory(g_ctx);
    if (!llama_memory_seq_rm(mem, 0, (llama_pos) keep, -1)) {
        // some architectures (recurrent/hybrid) cannot drop a tail; start over
        llama_memory_clear(mem, true);
        keep = 0;
    }
    g_cache.assign(tokens.begin(), tokens.begin() + keep);
    if (decode_range(tokens, keep) != 0) {
        llama_memory_clear(mem, true);
        g_cache.clear();
        return -3;
    }
    g_cache = tokens;
    LOGI("prompt %zu tokens, reused %zu", tokens.size(), keep);

    common_sampler_reset(g_smpl);
    g_n_gen = 0;
    g_n_predict = std::min((int) nPredict, n_ctx - (int) tokens.size() - 1);
    g_pending.clear();
    return (jint) tokens.size();
}

// Next chunk of UTF-8 bytes, an empty array when the bytes are not complete yet, or null at the end.
JNIEXPORT jbyteArray JNICALL
Java_com_pocketai_llm_LlamaNative_nextToken(JNIEnv *env, jobject) {
    if (!g_ctx || g_n_gen >= g_n_predict) return nullptr;

    const llama_token id = common_sampler_sample(g_smpl, g_ctx, -1);
    common_sampler_accept(g_smpl, id, true);
    if (llama_vocab_is_eog(llama_model_get_vocab(g_model), id)) return nullptr;

    g_batch.clear();
    g_batch.add(id, (llama_pos) g_cache.size(), 0, true);
    if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) return nullptr;
    g_cache.push_back(id);
    g_n_gen++;

    g_pending += common_token_to_piece(g_ctx, id);
    const size_t ok = utf8_complete_prefix(g_pending);
    jbyteArray out = env->NewByteArray((jsize) ok);
    env->SetByteArrayRegion(out, 0, (jsize) ok, (const jbyte *) g_pending.data());
    g_pending.erase(0, ok);
    return out;
}

JNIEXPORT void JNICALL
Java_com_pocketai_llm_LlamaNative_setSampling(JNIEnv *, jobject, jfloat temp, jint topK, jfloat topP) {
    g_temp = temp;
    g_top_k = topK;
    g_top_p = topP;
    if (g_model) make_sampler();
}

// Drops everything in the KV cache; the next message re-reads the whole chat.
JNIEXPORT void JNICALL
Java_com_pocketai_llm_LlamaNative_flush(JNIEnv *, jobject) {
    if (g_ctx) llama_memory_clear(llama_get_memory(g_ctx), true);
    g_cache.clear();
}

JNIEXPORT void JNICALL
Java_com_pocketai_llm_LlamaNative_unload(JNIEnv *, jobject) {
    free_all();
}

}  // extern "C"
