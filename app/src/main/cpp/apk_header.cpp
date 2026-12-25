#include <jni.h>
extern "C" JNIEXPORT jboolean JNICALL
Java_com_mux_packageinstaller_MainActivity_nativeHasZipSignature(JNIEnv* env, jobject, jbyteArray prefix) {
    if (!prefix || env->GetArrayLength(prefix) < 4) return JNI_FALSE;
    jbyte b[4]{};
    env->GetByteArrayRegion(prefix, 0, 4, b);
    const auto a = static_cast<unsigned char>(b[0]);
    const auto p = static_cast<unsigned char>(b[1]);
    const auto c = static_cast<unsigned char>(b[2]);
    const auto d = static_cast<unsigned char>(b[3]);
    return (a == 0x50 && p == 0x4B &&
        ((c == 0x03 && d == 0x04) || (c == 0x05 && d == 0x06) || (c == 0x07 && d == 0x08)))
        ? JNI_TRUE : JNI_FALSE;
}