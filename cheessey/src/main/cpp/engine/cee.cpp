#include <jni.h>
#include <android/log.h>

#include "core/jni.h"
#include <dlfcn.h>

#include <mutex>
#include <string>

#define CEE_LOG_TAG "CheesseyInit"
#define CEE_LOGI(...) do { if (cheessey_debug()) __android_log_print(ANDROID_LOG_INFO, CEE_LOG_TAG, __VA_ARGS__); } while (0)
#define CEE_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, CEE_LOG_TAG, __VA_ARGS__)

namespace {

using InitWithOpts = void (*)(unsigned, unsigned);
using NewFeature = int (*)(int, int, const void *, int);
using RunFeature = int (*)(int, bool);
using GetUpdate = int (*)(int, void *, int, bool);
using StopFeature = void (*)(int, bool);
using DisposeFeature = void (*)(int);
using DisposeGame = void (*)(int);
using SetLogFile = bool (*)(const char *);
using EnableLog = void (*)();
using GetLastError = const char *(*)();
using IsValidGamePoint = bool (*)(int);

struct Api {
    void *handle = nullptr;
    std::string path;
    InitWithOpts init = nullptr;
    NewFeature new_feature = nullptr;
    RunFeature run = nullptr;
    GetUpdate update = nullptr;
    StopFeature stop = nullptr;
    DisposeFeature dispose_feature = nullptr;
    DisposeGame dispose_game = nullptr;
    SetLogFile set_log_file = nullptr;
    EnableLog enable_log = nullptr;
    GetLastError last_error = nullptr;
    IsValidGamePoint valid_game_point = nullptr;
};

Api api;
std::mutex guard;

template <typename T>
T bind(const char *name) {
    auto *symbol = dlsym(api.handle, name);
    if (symbol == nullptr) {
        CEE_LOGE("missing symbol %s", name);
        return nullptr;
    }
    return reinterpret_cast<T>(symbol);
}

bool bind_all() {
    api.init = bind<InitWithOpts>("CEE_InitWithOpts");
    api.new_feature = bind<NewFeature>("CEE_NewFeature");
    api.run = bind<RunFeature>("CEE_Run");
    api.update = bind<GetUpdate>("CEE_GetUpdate");
    api.stop = bind<StopFeature>("CEE_Stop");
    api.dispose_feature = bind<DisposeFeature>("CEE_DisposeFeature");
    api.dispose_game = bind<DisposeGame>("CEE_DisposeGame");
    api.set_log_file = bind<SetLogFile>("CEE_SetLogFile");
    api.enable_log = bind<EnableLog>("CEE_EnableLog");
    api.last_error = bind<GetLastError>("CEE_GetLastError");
    api.valid_game_point = bind<IsValidGamePoint>("CEE_IsValidGamePoint");
    return api.init != nullptr && api.new_feature != nullptr && api.run != nullptr
            && api.update != nullptr;
}

std::string text(JNIEnv *env, jstring value) {
    if (value == nullptr) {
        return {};
    }
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) {
        return {};
    }
    std::string copy(chars);
    env->ReleaseStringUTFChars(value, chars);
    return copy;
}

}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeLoad(JNIEnv *env, jclass, jstring path) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.handle != nullptr) {
        return JNI_TRUE;
    }
    std::string file = text(env, path);
    void *handle = dlopen(file.c_str(), RTLD_NOW | RTLD_LOCAL);
    if (handle == nullptr) {
        const char *error = dlerror();
        CEE_LOGE("dlopen failed %s: %s", file.c_str(), error == nullptr ? "?" : error);
        return JNI_FALSE;
    }
    api.handle = handle;
    api.path = file;
    if (!bind_all()) {
        CEE_LOGE("libcee symbols incomplete in %s", file.c_str());
        return JNI_FALSE;
    }
    CEE_LOGI("libcee loaded %s", file.c_str());
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeReady(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(guard);
    return api.handle != nullptr ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeInit(JNIEnv *, jclass, jint processors,
                                                      jint pool) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.init == nullptr) {
        return;
    }
    api.init(static_cast<unsigned>(processors), static_cast<unsigned>(pool));
    CEE_LOGI("cee init processors=%d pool=%d", processors, pool);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeSetLogFile(JNIEnv *env, jclass, jstring path) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.set_log_file == nullptr) {
        return JNI_FALSE;
    }
    std::string file = text(env, path);
    return api.set_log_file(file.c_str()) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeEnableLog(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.enable_log != nullptr) {
        api.enable_log();
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeNewFeature(JNIEnv *env, jclass, jint game_point,
                                                            jint feature, jbyteArray data) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.new_feature == nullptr) {
        return -1;
    }
    jsize length = data == nullptr ? 0 : env->GetArrayLength(data);
    if (length == 0) {
        return api.new_feature(game_point, feature, nullptr, 0);
    }
    jbyte *bytes = env->GetByteArrayElements(data, nullptr);
    int handle = api.new_feature(game_point, feature, bytes, static_cast<int>(length));
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return handle;
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeRun(JNIEnv *, jclass, jint handle,
                                                     jboolean async) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.run == nullptr) {
        return -1;
    }
    return api.run(handle, async == JNI_TRUE);
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeUpdate(JNIEnv *env, jclass, jint handle,
                                                        jbyteArray out, jboolean non_blocking) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.update == nullptr || out == nullptr) {
        return -1;
    }
    jsize length = env->GetArrayLength(out);
    jbyte *bytes = env->GetByteArrayElements(out, nullptr);
    int written = api.update(handle, bytes, static_cast<int>(length), non_blocking == JNI_TRUE);
    env->ReleaseByteArrayElements(out, bytes, 0);
    return written;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeStop(JNIEnv *, jclass, jint handle,
                                                      jboolean non_blocking) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.stop != nullptr) {
        api.stop(handle, non_blocking == JNI_TRUE);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeDisposeFeature(JNIEnv *, jclass, jint handle) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.dispose_feature != nullptr) {
        api.dispose_feature(handle);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeDisposeGame(JNIEnv *, jclass, jint game_point) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.dispose_game != nullptr) {
        api.dispose_game(game_point);
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeIsValidGamePoint(JNIEnv *, jclass,
                                                                 jint game_point) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.valid_game_point == nullptr) {
        return JNI_FALSE;
    }
    return api.valid_game_point(game_point) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeLastError(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> lock(guard);
    if (api.last_error == nullptr) {
        return nullptr;
    }
    const char *error = api.last_error();
    if (error == nullptr) {
        return nullptr;
    }
    return env->NewStringUTF(error);
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeLibDir(JNIEnv *env, jclass) {
    Dl_info info;
    if (dladdr(reinterpret_cast<void *>(&Java_dev_xzyyysh_cheessey_engine_CeeEngine_nativeLibDir),
               &info) == 0 || info.dli_fname == nullptr) {
        return nullptr;
    }
    std::string path(info.dli_fname);
    size_t slash = path.rfind('/');
    if (slash == std::string::npos) {
        return nullptr;
    }
    return env->NewStringUTF(path.substr(0, slash).c_str());
}
