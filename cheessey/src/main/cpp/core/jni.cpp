#include "core/jni.h"

#include <android/log.h>
#include <shadowhook.h>
#include <unistd.h>

#include <atomic>
#include <chrono>
#include <mutex>
#include <string>

namespace {

JavaVM *shared_vm = nullptr;
std::atomic<bool> shadowhook_state{false};
thread_local bool busy = false;

std::mutex debug_mutex;
std::string debug_path;
std::atomic<bool> debug_enabled{false};
std::atomic<long long> debug_checked{0};

constexpr long long DEBUG_CACHE_MS = 1000;

long long now_ms() {
    using namespace std::chrono;
    return duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count();
}

}

JavaVM *cheessey_vm() {
    return shared_vm;
}

void cheessey_bind_debug(const char *path) {
    std::lock_guard<std::mutex> guard(debug_mutex);
    debug_path = path == nullptr ? std::string() : std::string(path);
    debug_checked.store(0);
    debug_enabled.store(false);
}

bool cheessey_debug() {
    if (debug_enabled.load()) {
        return true;
    }
    const long long now = now_ms();
    if (now - debug_checked.load() < DEBUG_CACHE_MS) {
        return false;
    }
    debug_checked.store(now);
    std::string path;
    {
        std::lock_guard<std::mutex> guard(debug_mutex);
        path = debug_path;
    }
    if (path.empty()) {
        return false;
    }
    const bool value = access(path.c_str(), F_OK) == 0;
    debug_enabled.store(value);
    return value;
}

bool cheessey_shadowhook_ready() {
    if (shadowhook_state.load()) {
        return true;
    }
    if (shadowhook_init(SHADOWHOOK_MODE_UNIQUE, false) != 0) {
        __android_log_print(ANDROID_LOG_ERROR, "Cheessey", "shadowhook init failed: %s",
                            shadowhook_to_errmsg(shadowhook_get_errno()));
        return false;
    }
    shadowhook_state.store(true);
    return true;
}

bool cheessey_enter() {
    if (busy) {
        return false;
    }
    busy = true;
    return true;
}

void cheessey_leave() {
    busy = false;
}

Attach::Attach() : env_(nullptr), attached_(false) {
    if (shared_vm == nullptr) {
        return;
    }
    jint state = shared_vm->GetEnv(reinterpret_cast<void **>(&env_), JNI_VERSION_1_6);
    if (state == JNI_EDETACHED) {
        if (shared_vm->AttachCurrentThread(&env_, nullptr) == JNI_OK) {
            attached_ = true;
        } else {
            env_ = nullptr;
        }
    } else if (state != JNI_OK) {
        env_ = nullptr;
    }
}

Attach::~Attach() {
    if (attached_) {
        shared_vm->DetachCurrentThread();
    }
}

JNIEnv *Attach::env() const {
    return env_;
}

bool Attach::ok() const {
    return env_ != nullptr;
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *java_vm, void *reserved) {
    shared_vm = java_vm;
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_CheesseyDebug_nativeBind(JNIEnv *env, jclass, jstring path) {
    if (path == nullptr) {
        cheessey_bind_debug(nullptr);
        return;
    }
    const char *chars = env->GetStringUTFChars(path, nullptr);
    cheessey_bind_debug(chars);
    if (chars != nullptr) {
        env->ReleaseStringUTFChars(path, chars);
    }
}
