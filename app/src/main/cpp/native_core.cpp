#include <jni.h>
#include <android/log.h>

namespace {
constexpr char kLogTag[] = "ybmir2";
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    if (vm == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "JNI_OnLoad received null JavaVM");
        return JNI_ERR;
    }
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "Native scaffold loaded");
    return JNI_VERSION_1_6;
}
