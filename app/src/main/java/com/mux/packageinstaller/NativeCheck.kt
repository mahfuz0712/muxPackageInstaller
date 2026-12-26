package com.mux.packageinstaller

/** JNI: checks only that a file starts with a ZIP signature. It is not a security scan. */
object NativeCheck {
    init {
        System.loadLibrary("muxapkcheck")
    }

    external fun nativeHasZipSignature(prefix: ByteArray): Boolean
}
