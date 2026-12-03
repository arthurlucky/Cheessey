#include <android/log.h>
#include <shadowhook.h>

#include "core/jni.h"

#include <atomic>
#include <mutex>
#include <string>
#include <unordered_map>

#define CHEESSEY_LOG_TAG "CheesseyNet"
#define CHEESSEY_CAPTURE_CAP 16384
#define CHEESSEY_HOST_CAP 512

#ifdef NDEBUG
#define CHEESSEY_LOGI(...) ((void)0)
#else
#define CHEESSEY_LOGI(...) __android_log_print(ANDROID_LOG_INFO, CHEESSEY_LOG_TAG, __VA_ARGS__)
#endif
#define CHEESSEY_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, CHEESSEY_LOG_TAG, __VA_ARGS__)

struct ssl_st;

namespace {

using SslWrite = int (*)(ssl_st *, const void *, int);
using SslRead = int (*)(ssl_st *, void *, int);
using SslSni = int (*)(ssl_st *, const char *);
using SslFree = void (*)(ssl_st *);

SslWrite original_write = nullptr;
SslRead original_read = nullptr;
SslSni original_sni = nullptr;
SslFree original_free = nullptr;

void *stub_write = nullptr;
void *stub_read = nullptr;
void *stub_sni = nullptr;
void *stub_free = nullptr;

jclass receiver_class = nullptr;
jmethodID receiver_event = nullptr;

std::atomic<bool> enabled{false};
std::atomic<bool> initialized{false};
std::mutex host_mutex;
std::unordered_map<ssl_st *, std::string> hosts;

std::string host_of(ssl_st *ssl) {
    std::lock_guard<std::mutex> guard(host_mutex);
    auto entry = hosts.find(ssl);
    return entry == hosts.end() ? std::string() : entry->second;
}

void remember_host(ssl_st *ssl, const char *name) {
    std::lock_guard<std::mutex> guard(host_mutex);
    if (hosts.size() > CHEESSEY_HOST_CAP) {
        hosts.clear();
    }
    hosts[ssl] = std::string(name);
}

void forget_host(ssl_st *ssl) {
    std::lock_guard<std::mutex> guard(host_mutex);
    hosts.erase(ssl);
}

void publish(ssl_st *ssl, int direction, const void *data, int length) {
    if (!enabled.load(std::memory_order_relaxed) || length <= 0 || data == nullptr) {
        return;
    }
    if (!cheessey_enter()) {
        return;
    }
    Attach attach;
    if (!attach.ok()) {
        cheessey_leave();
        return;
    }
    JNIEnv *env = attach.env();
    jint captured = length > CHEESSEY_CAPTURE_CAP ? CHEESSEY_CAPTURE_CAP : length;
    jbyteArray payload = env->NewByteArray(captured);
    if (payload != nullptr) {
        env->SetByteArrayRegion(payload, 0, captured, static_cast<const jbyte *>(data));
        std::string host = host_of(ssl);
        jstring label = env->NewStringUTF(host.c_str());
        env->CallStaticVoidMethod(receiver_class, receiver_event, static_cast<jlong>(reinterpret_cast<uintptr_t>(ssl)),
                label, direction, payload, length);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
        if (label != nullptr) {
            env->DeleteLocalRef(label);
        }
        env->DeleteLocalRef(payload);
    }
    cheessey_leave();
}

int cheessey_sni(ssl_st *ssl, const char *name) {
    if (original_sni != nullptr && name != nullptr) {
        remember_host(ssl, name);
    }
    return original_sni == nullptr ? 0 : original_sni(ssl, name);
}

void cheessey_free(ssl_st *ssl) {
    forget_host(ssl);
    if (original_free != nullptr) {
        original_free(ssl);
    }
}

int cheessey_write(ssl_st *ssl, const void *data, int length) {
    int written = original_write == nullptr ? -1 : original_write(ssl, data, length);
    if (written > 0) {
        publish(ssl, 1, data, written);
    }
    return written;
}

int cheessey_read(ssl_st *ssl, void *data, int length) {
    int read = original_read == nullptr ? -1 : original_read(ssl, data, length);
    if (read > 0) {
        publish(ssl, 0, data, read);
    }
    return read;
}

void hook_symbol(const char *symbol, void *proxy, void **origin, void **stub) {
    *stub = shadowhook_hook_sym_name("libssl.so", symbol, proxy, origin);
    if (*stub == nullptr) {
        CHEESSEY_LOGE("hook %s failed: %s", symbol, shadowhook_to_errmsg(shadowhook_get_errno()));
    } else {
        CHEESSEY_LOGI("hook %s at %p", symbol, *origin);
    }
}

bool start_hooks() {
    if (initialized.load()) {
        return enabled.load();
    }
    if (!cheessey_shadowhook_ready()) {
        return false;
    }
    initialized.store(true);
    hook_symbol("SSL_set_tlsext_host_name", reinterpret_cast<void *>(cheessey_sni),
            reinterpret_cast<void **>(&original_sni), &stub_sni);
    hook_symbol("SSL_free", reinterpret_cast<void *>(cheessey_free),
            reinterpret_cast<void **>(&original_free), &stub_free);
    hook_symbol("SSL_write", reinterpret_cast<void *>(cheessey_write),
            reinterpret_cast<void **>(&original_write), &stub_write);
    hook_symbol("SSL_read", reinterpret_cast<void *>(cheessey_read),
            reinterpret_cast<void **>(&original_read), &stub_read);
    enabled.store(stub_write != nullptr || stub_read != nullptr);
    return enabled.load();
}

void stop_hooks() {
    enabled.store(false);
    if (stub_write != nullptr) {
        shadowhook_unhook(stub_write);
        stub_write = nullptr;
    }
    if (stub_read != nullptr) {
        shadowhook_unhook(stub_read);
        stub_read = nullptr;
    }
    if (stub_sni != nullptr) {
        shadowhook_unhook(stub_sni);
        stub_sni = nullptr;
    }
    if (stub_free != nullptr) {
        shadowhook_unhook(stub_free);
        stub_free = nullptr;
    }
    std::lock_guard<std::mutex> guard(host_mutex);
    hosts.clear();
}

}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_CheesseyNet_nativeStart(JNIEnv *env, jclass, jclass receiver) {
    if (receiver == nullptr) {
        return JNI_FALSE;
    }
    if (receiver_class == nullptr) {
        receiver_class = static_cast<jclass>(env->NewGlobalRef(receiver));
        receiver_event = env->GetStaticMethodID(receiver_class, "onSslEvent", "(JLjava/lang/String;I[BI)V");
        if (receiver_event == nullptr) {
            env->ExceptionClear();
            CHEESSEY_LOGE("receiver method missing");
            return JNI_FALSE;
        }
    }
    if (!start_hooks()) {
        CHEESSEY_LOGE("net hooks unavailable");
        return JNI_FALSE;
    }
    CHEESSEY_LOGI("net hooks active, shadowhook %s", shadowhook_get_version());
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_CheesseyNet_nativeStop(JNIEnv *, jclass) {
    stop_hooks();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_CheesseyNet_nativeActive(JNIEnv *, jclass) {
    return enabled.load() ? JNI_TRUE : JNI_FALSE;
}
