#include <android/log.h>
#include <android/multinetwork.h>
#include <netdb.h>
#include <shadowhook.h>

#include "core/jni.h"

#include <atomic>
#include <mutex>
#include <string>
#include <vector>

#define CHEESSEY_LOG_TAG "CheesseyAds"

#ifdef NDEBUG
#define CHEESSEY_LOGI(...) ((void)0)
#else
#define CHEESSEY_LOGI(...) __android_log_print(ANDROID_LOG_INFO, CHEESSEY_LOG_TAG, __VA_ARGS__)
#endif
#define CHEESSEY_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, CHEESSEY_LOG_TAG, __VA_ARGS__)

namespace {

using GetAddrInfo = int (*)(const char *, const char *, const struct addrinfo *, struct addrinfo **);
using GetAddrInfoForNet = int (*)(const char *, const char *, const struct addrinfo *, unsigned, unsigned,
                                  struct addrinfo **);
using GetAddrInfoForNetwork = int (*)(net_handle_t, const char *, const char *, const struct addrinfo *,
                                      struct addrinfo **);

GetAddrInfo original_resolve = nullptr;
GetAddrInfo original_resolve_android = nullptr;
GetAddrInfoForNet original_resolve_fornet = nullptr;
GetAddrInfoForNetwork original_resolve_network = nullptr;

void *stub_resolve = nullptr;
void *stub_resolve_android = nullptr;
void *stub_resolve_fornet = nullptr;
void *stub_resolve_network = nullptr;

jclass receiver_class = nullptr;
jmethodID receiver_blocked = nullptr;

std::atomic<bool> enabled{false};
std::atomic<bool> initialized{false};
std::mutex rules_mutex;
std::vector<std::string> rules;

bool matches(const std::string &host) {
    for (const std::string &rule : rules) {
        if (host.size() < rule.size()) {
            continue;
        }
        if (host.compare(host.size() - rule.size(), rule.size(), rule) != 0) {
            continue;
        }
        if (host.size() == rule.size() || host[host.size() - rule.size() - 1] == '.') {
            return true;
        }
    }
    return false;
}

bool blocked(const char *node) {
    if (!enabled.load(std::memory_order_relaxed) || node == nullptr || node[0] == '\0') {
        return false;
    }
    std::string host(node);
    for (char &item : host) {
        if (item >= 'A' && item <= 'Z') {
            item = static_cast<char>(item - 'A' + 'a');
        }
    }
    std::lock_guard<std::mutex> guard(rules_mutex);
    return matches(host);
}

void report(const char *node) {
    if (receiver_class == nullptr || !cheessey_enter()) {
        return;
    }
    Attach attach;
    if (!attach.ok()) {
        cheessey_leave();
        return;
    }
    JNIEnv *env = attach.env();
    jstring host = env->NewStringUTF(node);
    env->CallStaticVoidMethod(receiver_class, receiver_blocked, host);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
    }
    if (host != nullptr) {
        env->DeleteLocalRef(host);
    }
    cheessey_leave();
}

int cheessey_resolve(const char *node, const char *service, const struct addrinfo *hints, struct addrinfo **result) {
    if (blocked(node)) {
        report(node);
        return EAI_NONAME;
    }
    return original_resolve == nullptr ? EAI_FAIL : original_resolve(node, service, hints, result);
}

int cheessey_resolve_android(const char *node, const char *service, const struct addrinfo *hints,
                             struct addrinfo **result) {
    if (blocked(node)) {
        report(node);
        return EAI_NONAME;
    }
    return original_resolve_android == nullptr ? EAI_FAIL
                                               : original_resolve_android(node, service, hints, result);
}

int cheessey_resolve_fornet(const char *node, const char *service, const struct addrinfo *hints,
                            unsigned net_id, unsigned mark, struct addrinfo **result) {
    if (blocked(node)) {
        report(node);
        return EAI_NONAME;
    }
    return original_resolve_fornet == nullptr ? EAI_FAIL
                                              : original_resolve_fornet(node, service, hints, net_id, mark, result);
}

int cheessey_resolve_network(net_handle_t network, const char *node, const char *service,
                             const struct addrinfo *hints, struct addrinfo **result) {
    if (blocked(node)) {
        report(node);
        return EAI_NONAME;
    }
    return original_resolve_network == nullptr ? EAI_FAIL
                                               : original_resolve_network(network, node, service, hints, result);
}

void hook_symbol(const char *symbol, void *proxy, void **origin, void **stub) {
    *stub = shadowhook_hook_sym_name("libc.so", symbol, proxy, origin);
    if (*stub == nullptr) {
        CHEESSEY_LOGI("hook %s unavailable: %s", symbol, shadowhook_to_errmsg(shadowhook_get_errno()));
    } else {
        CHEESSEY_LOGI("hook %s at %p", symbol, *origin);
    }
}

bool start_hooks() {
    if (!initialized.load()) {
        if (!cheessey_shadowhook_ready()) {
            return false;
        }
        initialized.store(true);
        hook_symbol("getaddrinfo", reinterpret_cast<void *>(cheessey_resolve),
                    reinterpret_cast<void **>(&original_resolve), &stub_resolve);
        hook_symbol("android_getaddrinfo", reinterpret_cast<void *>(cheessey_resolve_android),
                    reinterpret_cast<void **>(&original_resolve_android), &stub_resolve_android);
        hook_symbol("android_getaddrinfofornet", reinterpret_cast<void *>(cheessey_resolve_fornet),
                    reinterpret_cast<void **>(&original_resolve_fornet), &stub_resolve_fornet);
        hook_symbol("android_getaddrinfofornetwork", reinterpret_cast<void *>(cheessey_resolve_network),
                    reinterpret_cast<void **>(&original_resolve_network), &stub_resolve_network);
    }
    enabled.store(stub_resolve != nullptr || stub_resolve_android != nullptr || stub_resolve_fornet != nullptr
                  || stub_resolve_network != nullptr);
    return enabled.load();
}

void stop_hooks() {
    enabled.store(false);
    if (stub_resolve != nullptr) {
        shadowhook_unhook(stub_resolve);
        stub_resolve = nullptr;
    }
    if (stub_resolve_android != nullptr) {
        shadowhook_unhook(stub_resolve_android);
        stub_resolve_android = nullptr;
    }
    if (stub_resolve_fornet != nullptr) {
        shadowhook_unhook(stub_resolve_fornet);
        stub_resolve_fornet = nullptr;
    }
    if (stub_resolve_network != nullptr) {
        shadowhook_unhook(stub_resolve_network);
        stub_resolve_network = nullptr;
    }
    std::lock_guard<std::mutex> guard(rules_mutex);
    rules.clear();
}

}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_ads_CheesseyAds_nativeStart(JNIEnv *env, jclass, jclass receiver, jobjectArray suffixes) {
    if (receiver == nullptr || suffixes == nullptr) {
        return JNI_FALSE;
    }
    if (receiver_class == nullptr) {
        receiver_class = static_cast<jclass>(env->NewGlobalRef(receiver));
        receiver_blocked = env->GetStaticMethodID(receiver_class, "onBlocked", "(Ljava/lang/String;)V");
        if (receiver_blocked == nullptr) {
            env->ExceptionClear();
            CHEESSEY_LOGE("receiver method missing");
            return JNI_FALSE;
        }
    }
    {
        std::lock_guard<std::mutex> guard(rules_mutex);
        rules.clear();
        jsize count = env->GetArrayLength(suffixes);
        for (jsize index = 0; index < count; index++) {
            auto entry = static_cast<jstring>(env->GetObjectArrayElement(suffixes, index));
            if (entry == nullptr) {
                continue;
            }
            const char *chars = env->GetStringUTFChars(entry, nullptr);
            if (chars != nullptr) {
                std::string value(chars);
                for (char &item : value) {
                    if (item >= 'A' && item <= 'Z') {
                        item = static_cast<char>(item - 'A' + 'a');
                    }
                }
                if (!value.empty()) {
                    rules.push_back(value);
                }
                env->ReleaseStringUTFChars(entry, chars);
            }
            env->DeleteLocalRef(entry);
        }
        CHEESSEY_LOGI("rules loaded: %zu", rules.size());
    }
    if (!start_hooks()) {
        CHEESSEY_LOGE("dns hooks unavailable");
        return JNI_FALSE;
    }
    CHEESSEY_LOGI("dns hooks active, shadowhook %s", shadowhook_get_version());
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_ads_CheesseyAds_nativeStop(JNIEnv *, jclass) {
    stop_hooks();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_ads_CheesseyAds_nativeActive(JNIEnv *, jclass) {
    return enabled.load() ? JNI_TRUE : JNI_FALSE;
}
