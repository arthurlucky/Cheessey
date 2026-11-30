#pragma once

#include <jni.h>

JavaVM *cheessey_vm();

bool cheessey_shadowhook_ready();

bool cheessey_enter();

void cheessey_leave();

class Attach {

public:
    Attach();

    ~Attach();

    JNIEnv *env() const;

    bool ok() const;

private:
    JNIEnv *env_;
    bool attached_;
};
