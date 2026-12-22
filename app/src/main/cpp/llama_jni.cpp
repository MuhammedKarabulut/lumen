#include <jni.h>
#include <android/log.h>

#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

#include <atomic>
#include <chrono>
#include <cstring>
#include <fcntl.h>
#include <mutex>
#include <string>
#include <sys/resource.h>
#include <sys/stat.h>
#include <thread>
#include <unistd.h>
#include <vector>

#define TAG "LumenNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)

namespace {

struct Session {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    mtmd_context * mctx = nullptr;
    const llama_vocab * vocab = nullptr;
    std::atomic<bool> stop{false};
    int n_ctx = 0;
    // KV cache'te tam sırasıyla duran tokenlar (son turda önbellek yeniden
    // kullanımı için). Her başarılı decode bu vektörü büyütür; bellek
    // her temizlendiğinde boşaltılır.
    std::vector<llama_token> kv_tokens;
};

// Arka planda model dosyasını sayfa önbelleğine ısıt (UFS ardışık okuma çok
// hızlıdır; ilk token gecikmesi ve sayfa hataları azalır). Strata'nın
// SSD'deki tabloyu OS cache üzerinden okumasının mobil karşılığı.
void prefetch_file(const std::string & path) {
    std::thread([path]() {
        setpriority(PRIO_PROCESS, 0, 10);
        const int fd = ::open(path.c_str(), O_RDONLY);
        if (fd < 0) return;
        struct stat st {};
        if (::fstat(fd, &st) == 0 && st.st_size > 0) {
            const off_t chunk = 8 * 1024 * 1024;
            for (off_t off = 0; off < st.st_size; off += chunk) {
                const off_t len = std::min(chunk, st.st_size - off);
                ::posix_fadvise(fd, off, len, POSIX_FADV_WILLNEED);
            }
        }
        ::close(fd);
    }).detach();
}

void clear_kv(Session * s) {
    if (s->ctx) llama_memory_clear(llama_get_memory(s->ctx), true);
    s->kv_tokens.clear();
}

std::once_flag g_backend_once;

void ensure_backend() {
    std::call_once(g_backend_once, []() {
        llama_backend_init();
        LOGI("llama backend initialized");
    });
}

std::string jstr_to_utf8(JNIEnv * env, jstring s) {
    if (s == nullptr) return {};
    const jchar * chars = env->GetStringChars(s, nullptr);
    if (chars == nullptr) return {};
    const jsize len = env->GetStringLength(s);
    std::string out;
    out.reserve((size_t) len);
    for (jsize i = 0; i < len; ++i) {
        uint32_t cp = chars[i];
        if (cp >= 0xD800 && cp <= 0xDBFF && i + 1 < len) {
            const uint32_t lo = chars[i + 1];
            if (lo >= 0xDC00 && lo <= 0xDFFF) {
                cp = 0x10000u + ((cp - 0xD800u) << 10) + (lo - 0xDC00u);
                ++i;
            }
        }
        if (cp < 0x80) {
            out.push_back((char) cp);
        } else if (cp < 0x800) {
            out.push_back((char) (0xC0 | (cp >> 6)));
            out.push_back((char) (0x80 | (cp & 0x3F)));
        } else if (cp < 0x10000) {
            out.push_back((char) (0xE0 | (cp >> 12)));
            out.push_back((char) (0x80 | ((cp >> 6) & 0x3F)));
            out.push_back((char) (0x80 | (cp & 0x3F)));
        } else {
            out.push_back((char) (0xF0 | (cp >> 18)));
            out.push_back((char) (0x80 | ((cp >> 12) & 0x3F)));
            out.push_back((char) (0x80 | ((cp >> 6) & 0x3F)));
            out.push_back((char) (0x80 | (cp & 0x3F)));
        }
    }
    env->ReleaseStringChars(s, chars);
    return out;
}

// Kismi UTF-8 dizilerini (cok baytli karakter ortasinda) kesmemek icin
// tamamlanmis son kod noktasina kadar olan guvenli oneki dondurur.
size_t utf8_safe_prefix(const std::string & s) {
    const size_t n = s.size();
    if (n == 0) return 0;
    size_t start = n;
    for (size_t k = 1; k <= 4 && k <= n; ++k) {
        const unsigned char c = (unsigned char) s[n - k];
        if ((c & 0xC0) != 0x80) {
            start = n - k;
            break;
        }
    }
    if (start == n) return n;
    const unsigned char c = (unsigned char) s[start];
    size_t need = 1;
    if (c < 0x80) need = 1;
    else if ((c & 0xE0) == 0xC0) need = 2;
    else if ((c & 0xF0) == 0xE0) need = 3;
    else if ((c & 0xF8) == 0xF0) need = 4;
    return (n - start >= need) ? n : start;
}

struct Callback {
    JNIEnv * env;
    jobject obj;
    jmethodID onToken;
    jmethodID onDone;
    jmethodID onError;
    bool failed = false;

    void emit(const std::string & text) {
        if (text.empty() || failed) return;
        jbyteArray arr = env->NewByteArray((jsize) text.size());
        if (arr == nullptr) {
            failed = true;
            env->ExceptionClear();
            return;
        }
        env->SetByteArrayRegion(arr, 0, (jsize) text.size(), (const jbyte *) text.data());
        env->CallVoidMethod(obj, onToken, arr);
        env->DeleteLocalRef(arr);
        if (env->ExceptionCheck()) {
            failed = true;
            env->ExceptionClear();
        }
    }

    void done(int tokens, float tps) {
        if (failed) return;
        env->CallVoidMethod(obj, onDone, (jint) tokens, (jfloat) tps);
        if (env->ExceptionCheck()) {
            failed = true;
            env->ExceptionClear();
        }
    }

    void error(const std::string & msg) {
        if (failed) return;
        jstring s = env->NewStringUTF(msg.c_str());
        env->CallVoidMethod(obj, onError, s);
        if (s) env->DeleteLocalRef(s);
        if (env->ExceptionCheck()) {
            failed = true;
            env->ExceptionClear();
        }
    }
};

std::string fallback_chatml(const std::vector<std::pair<std::string, std::string>> & msgs,
                            bool add_assistant) {
    std::string out;
    for (const auto & m : msgs) {
        out += "<|im_start|>";
        out += m.first;
        out += "\n";
        out += m.second;
        out += "<|im_end|>\n";
    }
    if (add_assistant) out += "<|im_start|>assistant\n";
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeLoad(JNIEnv * env, jobject /*thiz*/,
                                                jstring jpath, jstring jmmproj,
                                                jint n_ctx, jint n_threads,
                                                jint n_threads_batch, jint n_batch, jint n_ubatch,
                                                jboolean kv_quant, jboolean flash_attn,
                                                jboolean prefetch) {
    ensure_backend();

    const std::string path = jstr_to_utf8(env, jpath);
    const std::string mmproj = jstr_to_utf8(env, jmmproj);
    if (path.empty()) return 0;

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;
    // Ağırlıklar RAM'e kopyalanmaz: dosya eşlenir, sıcak sayfalar OS sayfa
    // önbelleğinde kalır, soğuklar UFS'ten okunur (Strata'nın SSD katmanı).
    mparams.load_mode = LLAMA_LOAD_MODE_MMAP;
    // Uygulama indirme sonrası zaten GGUF imzasını doğruluyor; açılışta
    // tüm tensor checksum'larını okumak saniyeler kaybettiriyor.
    mparams.check_tensors = false;

    const auto t0 = std::chrono::steady_clock::now();
    llama_model * model = llama_model_load_from_file(path.c_str(), mparams);
    if (model == nullptr) {
        LOGE("model load failed: %s", path.c_str());
        return 0;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = (uint32_t) n_ctx;
    cparams.n_threads = n_threads;
    cparams.n_threads_batch = n_threads_batch > 0 ? n_threads_batch : n_threads;
    cparams.n_batch = (uint32_t) n_batch;
    cparams.n_ubatch = (uint32_t) (n_ubatch > 0 ? n_ubatch : n_batch);
    cparams.n_seq_max = 1;
    cparams.no_perf = true;
    // KV önbelleği Q8_0: F16'ya göre yarı boyutta; sayfa önbelleğine ve KV'ye
    // daha çok yer kalır, uzun bağlamda bellek baskısı düşer.
    if (kv_quant) {
        cparams.type_k = GGML_TYPE_Q8_0;
        cparams.type_v = GGML_TYPE_Q8_0;
    }
    cparams.flash_attn_type = flash_attn ? LLAMA_FLASH_ATTN_TYPE_ENABLED
                                         : LLAMA_FLASH_ATTN_TYPE_DISABLED;

    llama_context * ctx = llama_init_from_model(model, cparams);
    if (ctx == nullptr) {
        LOGE("context init failed (kv_quant=%d flash=%d)", (int) kv_quant, (int) flash_attn);
        llama_model_free(model);
        return 0;
    }

    auto * s = new Session();
    s->model = model;
    s->ctx = ctx;
    s->vocab = llama_model_get_vocab(model);
    s->n_ctx = (int) llama_n_ctx(ctx);

    if (!mmproj.empty()) {
        mtmd_context_params mctx_params = mtmd_context_params_default();
        mctx_params.use_gpu = false;
        mctx_params.print_timings = false;
        mctx_params.n_threads = cparams.n_threads_batch;
        mctx_params.flash_attn_type = cparams.flash_attn_type;
        mctx_params.warmup = false;
        mctx_params.image_max_tokens = 512;
        s->mctx = mtmd_init_from_file(mmproj.c_str(), model, mctx_params);
        if (s->mctx != nullptr) {
            LOGI("mtmd vision projector loaded: %s (vision=%d)", mmproj.c_str(),
                 (int) mtmd_support_vision(s->mctx));
        } else {
            LOGW("mtmd vision projector failed to load: %s", mmproj.c_str());
        }
    }

    const auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - t0).count();
    LOGI("model loaded in %lld ms, n_ctx=%d, threads=%d/%d, ubatch=%d, kvq8=%d, flash=%d, vision=%d",
         (long long) ms, s->n_ctx, (int) n_threads, (int) cparams.n_threads_batch,
         (int) cparams.n_ubatch, (int) kv_quant, (int) flash_attn, (int) (s->mctx != nullptr));

    if (prefetch) prefetch_file(path);

    return (jlong) s;
}

JNIEXPORT void JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeFree(JNIEnv * /*env*/, jobject /*thiz*/, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr) return;
    if (s->mctx) mtmd_free(s->mctx);
    if (s->ctx) llama_free(s->ctx);
    if (s->model) llama_model_free(s->model);
    delete s;
}

JNIEXPORT jboolean JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeHasVision(JNIEnv * /*env*/, jobject /*thiz*/, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    return (s != nullptr && s->mctx != nullptr && mtmd_support_vision(s->mctx)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeMediaMarker(JNIEnv * env, jobject /*thiz*/) {
    const char * m = mtmd_default_marker();
    return env->NewStringUTF(m ? m : "<__media__>");
}

JNIEXPORT void JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeStop(JNIEnv * /*env*/, jobject /*thiz*/, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s) s->stop.store(true);
}

JNIEXPORT jstring JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeTemplate(JNIEnv * env, jobject /*thiz*/, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr || s->model == nullptr) return env->NewStringUTF("");
    const char * tmpl = llama_model_chat_template(s->model, nullptr);
    return env->NewStringUTF(tmpl ? tmpl : "");
}

JNIEXPORT jbyteArray JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeApplyTemplate(JNIEnv * env, jobject /*thiz*/, jlong handle,
                                                         jobjectArray roles, jobjectArray contents,
                                                         jboolean add_assistant) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr || s->model == nullptr) {
        return env->NewByteArray(0);
    }

    const jsize n = env->GetArrayLength(roles);
    std::vector<std::string> role_store((size_t) n);
    std::vector<std::string> content_store((size_t) n);
    std::vector<llama_chat_message> msgs((size_t) n);
    size_t total = 0;
    for (jsize i = 0; i < n; ++i) {
        auto jr = (jstring) env->GetObjectArrayElement(roles, i);
        auto jc = (jstring) env->GetObjectArrayElement(contents, i);
        role_store[(size_t) i] = jstr_to_utf8(env, jr);
        content_store[(size_t) i] = jstr_to_utf8(env, jc);
        msgs[(size_t) i].role = role_store[(size_t) i].c_str();
        msgs[(size_t) i].content = content_store[(size_t) i].c_str();
        total += role_store[(size_t) i].size() + content_store[(size_t) i].size();
        env->DeleteLocalRef(jr);
        env->DeleteLocalRef(jc);
    }

    const char * tmpl = llama_model_chat_template(s->model, nullptr);
    int32_t needed = 0;
    std::string result;
    if (tmpl != nullptr) {
        std::vector<char> buf(total * 2 + 2048);
        needed = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), add_assistant,
                                           buf.data(), (int32_t) buf.size());
        if (needed > 0 && (size_t) needed > buf.size()) {
            buf.resize((size_t) needed + 16);
            needed = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), add_assistant,
                                               buf.data(), (int32_t) buf.size());
        }
        if (needed > 0) result.assign(buf.data(), (size_t) needed);
    }

    if (result.empty()) {
        std::vector<std::pair<std::string, std::string>> v;
        v.reserve((size_t) n);
        for (jsize i = 0; i < n; ++i) v.emplace_back(role_store[(size_t) i], content_store[(size_t) i]);
        result = fallback_chatml(v, add_assistant);
    }

    jbyteArray out = env->NewByteArray((jsize) result.size());
    if (out != nullptr) {
        env->SetByteArrayRegion(out, 0, (jsize) result.size(), (const jbyte *) result.data());
    }
    return out;
}

JNIEXPORT jint JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeTokenCount(JNIEnv * env, jobject /*thiz*/, jlong handle,
                                                      jstring jtext) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr || s->vocab == nullptr) return 0;
    const std::string text = jstr_to_utf8(env, jtext);
    const int32_t n = llama_tokenize(s->vocab, text.c_str(), (int32_t) text.size(), nullptr, 0, true, true);
    return n < 0 ? -n : n;
}

JNIEXPORT void JNICALL
Java_com_lumen_ai_engine_LlamaBridge_nativeChat(JNIEnv * env, jobject /*thiz*/, jlong handle,
                                                jstring jprompt, jstring jimage_path,
                                                jint max_tokens, jfloat temp,
                                                jfloat top_p, jint top_k, jfloat repeat_penalty,
                                                jobject callback) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr || s->ctx == nullptr) return;

    jclass cb_class = env->GetObjectClass(callback);
    Callback cb{};
    cb.env = env;
    cb.obj = callback;
    cb.onToken = env->GetMethodID(cb_class, "onToken", "([B)V");
    cb.onDone = env->GetMethodID(cb_class, "onDone", "(IF)V");
    cb.onError = env->GetMethodID(cb_class, "onError", "(Ljava/lang/String;)V");
    if (!cb.onToken || !cb.onDone || !cb.onError) {
        env->ExceptionClear();
        LOGE("callback methods not found");
        return;
    }

    s->stop.store(false);

    const std::string prompt = jstr_to_utf8(env, jprompt);
    const std::string image_path = jstr_to_utf8(env, jimage_path);
    if (prompt.empty()) {
        cb.error("Bos istem");
        return;
    }

    const int max_out = std::max(16, (int) max_tokens);
    const int n_batch = (int) llama_n_batch(s->ctx);
    const auto prompt_start = std::chrono::steady_clock::now();

    const bool use_vision = (s->mctx != nullptr) && mtmd_support_vision(s->mctx) && !image_path.empty();
    if (use_vision) {
        clear_kv(s);
        std::string vprompt = prompt;
        const std::string marker = mtmd_default_marker();
        if (vprompt.find(marker) == std::string::npos) {
            vprompt = marker + "\n" + vprompt;
        }

        auto opt = mtmd_helper_init_opt_default();
        auto bmp_wrap = mtmd_helper_bitmap_init_from_file(s->mctx, image_path.c_str(), false, opt);
        if (bmp_wrap.bitmap == nullptr) {
            cb.error("Gorsel okunamadi");
            return;
        }
        mtmd_input_chunks * chunks = mtmd_input_chunks_init();
        mtmd_input_text inp_text{};
        inp_text.text = vprompt.c_str();
        inp_text.text_len = vprompt.size();
        inp_text.add_special = true;
        inp_text.parse_special = true;

        const mtmd_bitmap * bitmaps[1] = { bmp_wrap.bitmap };
        const int32_t tok_rc = mtmd_tokenize(s->mctx, chunks, &inp_text, bitmaps, 1);
        mtmd_bitmap_free(bmp_wrap.bitmap);
        if (tok_rc != 0) {
            mtmd_input_chunks_free(chunks);
            cb.error("Gorsel istemi islenemedi (kod " + std::to_string(tok_rc) + ")");
            return;
        }

        llama_pos new_n_past = 0;
        const int32_t eval_rc = mtmd_helper_eval_chunks(
                s->mctx, s->ctx, chunks, 0, 0, n_batch, true, &new_n_past);
        mtmd_input_chunks_free(chunks);
        if (eval_rc != 0) {
            clear_kv(s);
            cb.error("Gorsel bellege alinamadi (kod " + std::to_string(eval_rc) + ")");
            return;
        }
        const auto prompt_done = std::chrono::steady_clock::now();
        LOGI("vision prompt eval: n_past=%d, %lld ms", (int) new_n_past,
             (long long) std::chrono::duration_cast<std::chrono::milliseconds>(prompt_done - prompt_start).count());
    } else {
        std::vector<llama_token> tokens(prompt.size() + 64);
        int32_t n_tokens = llama_tokenize(s->vocab, prompt.c_str(), (int32_t) prompt.size(),
                                          tokens.data(), (int32_t) tokens.size(), true, true);
        if (n_tokens < 0) {
            tokens.resize((size_t) (-n_tokens));
            n_tokens = llama_tokenize(s->vocab, prompt.c_str(), (int32_t) prompt.size(),
                                      tokens.data(), (int32_t) tokens.size(), true, true);
        }
        if (n_tokens <= 0) {
            cb.error("Istem tokenlestirilemedi");
            return;
        }
        tokens.resize((size_t) n_tokens);

        const int budget = s->n_ctx - max_out - 8;
        if (budget < 32) {
            cb.error("Baglam penceresi cok kucuk");
            return;
        }

        size_t decode_from = 0;
        bool reuse = false;
        if ((int) tokens.size() <= budget && !s->kv_tokens.empty()) {
            size_t common = 0;
            const size_t cap = std::min(s->kv_tokens.size(), tokens.size());
            while (common < cap && s->kv_tokens[common] == tokens[common]) ++common;
            if (common >= 32 && common > 0) {
                const size_t keep = std::min(common, tokens.size() - 1);
                bool ok = true;
                if (keep < s->kv_tokens.size()) {
                    ok = llama_memory_seq_rm(llama_get_memory(s->ctx), 0, (llama_pos) keep, -1);
                }
                if (ok) {
                    decode_from = keep;
                    reuse = true;
                    LOGI("kv reuse: %zu/%zu token, %zu yeni", keep, tokens.size(),
                         tokens.size() - keep);
                } else {
                    LOGW("kv seq_rm failed, full re-decode");
                }
            }
        }

        if (!reuse) {
            clear_kv(s);
            decode_from = 0;
            if ((int) tokens.size() > budget) {
                const int drop = (int) tokens.size() - budget;
                tokens.erase(tokens.begin(), tokens.begin() + drop);
                LOGW("prompt truncated by %d tokens", drop);
            }
        }

        bool aborted = false;
        for (size_t i = decode_from; i < tokens.size(); i += (size_t) n_batch) {
            if (s->stop.load()) { aborted = true; break; }
            const int chunk = (int) std::min<size_t>((size_t) n_batch, tokens.size() - i);
            llama_batch batch = llama_batch_get_one(tokens.data() + i, chunk);
            const int rc = llama_decode(s->ctx, batch);
            if (rc != 0) {
                clear_kv(s);
                cb.error("Baglam islenemedi (kod " + std::to_string(rc) + ")");
                return;
            }
        }
        if (aborted) {
            clear_kv(s);
            cb.done(0, 0.f);
            return;
        }
        s->kv_tokens = tokens;

        const auto prompt_done = std::chrono::steady_clock::now();
        LOGI("prompt: %d token (%zu yeni), %lld ms", (int) tokens.size(), tokens.size() - decode_from,
             (long long) std::chrono::duration_cast<std::chrono::milliseconds>(prompt_done - prompt_start).count());
    }

    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    sparams.no_perf = true;
    llama_sampler * smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(llama_vocab_n_tokens(s->vocab), 96,
                                                               repeat_penalty, 0.0f, 0.0f));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(top_k));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(top_p, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temp));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string pending;
    int generated = 0;
    const auto t0 = std::chrono::steady_clock::now();

    char piece_buf[512];
    while (generated < max_out) {
        if (s->stop.load()) break;
        const llama_token id = llama_sampler_sample(smpl, s->ctx, -1);
        if (llama_vocab_is_eog(s->vocab, id)) break;

        int n_piece = llama_token_to_piece(s->vocab, id, piece_buf, (int) sizeof(piece_buf), 0, false);
        if (n_piece < 0) {
            std::vector<char> big((size_t) (-n_piece) + 8);
            n_piece = llama_token_to_piece(s->vocab, id, big.data(), (int) big.size(), 0, false);
            if (n_piece > 0) pending.append(big.data(), (size_t) n_piece);
        } else if (n_piece > 0) {
            pending.append(piece_buf, (size_t) n_piece);
        }

        const size_t safe = utf8_safe_prefix(pending);
        if (safe > 0) {
            cb.emit(pending.substr(0, safe));
            pending.erase(0, safe);
        }
        if (cb.failed) break;

        llama_sampler_accept(smpl, id);
        ++generated;

        llama_batch batch = llama_batch_get_one(const_cast<llama_token *>(&id), 1);
        const int rc = llama_decode(s->ctx, batch);
        if (rc != 0) {
            LOGW("decode returned %d", rc);
            clear_kv(s);
            break;
        }
        if (!use_vision) s->kv_tokens.push_back(id);
    }

    if (!pending.empty()) cb.emit(pending);

    const double secs = std::chrono::duration<double>(std::chrono::steady_clock::now() - t0).count();
    const float tps = secs > 0.0 ? (float) (generated / secs) : 0.f;
    LOGI("generated: %d token, %.2f token/sn", generated, tps);
    cb.done(generated, tps);
    llama_sampler_free(smpl);
}

} // extern "C"
