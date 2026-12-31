#include <jni.h>
#include <dlfcn.h>
#include <stdio.h>
JNIEXPORT jstring JNICALL Java_qos_emu_Main_probe(JNIEnv *env, jclass c, jstring path) {
    const char *p = (*env)->GetStringUTFChars(env, path, 0);
    char out[1024];
    void *h = dlopen(p, RTLD_NOW | RTLD_LOCAL);
    if (!h) snprintf(out, sizeof out, "ERR %s", dlerror());
    else snprintf(out, sizeof out, "%s", dlsym(h, "qemu_ios_main") ? "ENGINE" : "lib");
    (*env)->ReleaseStringUTFChars(env, path, p);
    return (*env)->NewStringUTF(env, out);
}
