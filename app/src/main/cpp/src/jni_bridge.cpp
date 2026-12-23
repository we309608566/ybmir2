#include <jni.h>
#include <android/log.h>
#include "scene_manager.h"
#include "login_state_machine.h"
#include <vector>
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR,"YBMir2",__VA_ARGS__)
static SceneManager gScene;
static LoginStateMachine gLogin;
extern "C" JNIEXPORT void JNICALL Java_com_ybmir2_game_GameView_nativeTap(JNIEnv*,jobject,jfloat x,jfloat y){gScene.handleTap(x,y);}
extern "C" JNIEXPORT jboolean JNICALL Java_com_ybmir2_game_GameView_nativeLogin(JNIEnv*e,jobject,jbyteArray aa,jbyteArray pp){
    if(!aa||!pp)return JNI_FALSE;
    jsize an=e->GetArrayLength(aa),pn=e->GetArrayLength(pp);
    if(an>16||pn>16)return JNI_FALSE;
    std::vector<uint8_t>a(static_cast<size_t>(an)),p(static_cast<size_t>(pn));
    e->GetByteArrayRegion(aa,0,an,reinterpret_cast<jbyte*>(a.data()));
    e->GetByteArrayRegion(pp,0,pn,reinterpret_cast<jbyte*>(p.data()));
    const bool ok=gLogin.startLogin("127.0.0.1",5000,a,p);
    if(!ok)LOGE("login failed: %s",gLogin.lastError.c_str());
    return ok?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jstring JNICALL Java_com_ybmir2_game_GameView_nativePoll(JNIEnv*e,jobject){gLogin.poll();return e->NewStringUTF(gLogin.lastError.c_str());}
