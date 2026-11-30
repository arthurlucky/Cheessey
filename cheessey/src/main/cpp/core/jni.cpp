#include "core/jni.h"

#include <android/log.h>
#include <shadowhook.h>

#include <atomic>

namespace {

JavaVM *shared_vm = nullptr;
std::atomic<bool> shadowhook_state{false};
thread_local bool busy = false;

}

JavaVM *cheessey_vm() {
    return shared_vm;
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
