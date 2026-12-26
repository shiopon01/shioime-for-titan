package com.google.android.apps.inputmethod.libs.mozc.session

// The native entry point binds to this exact class and registers the other methods.
internal object MozcJni {
    @JvmStatic external fun initialize(): Boolean
    @JvmStatic external fun onPostLoad(profile: String, dictionary: String): Boolean
    @JvmStatic external fun getDataVersion(): String
    @JvmStatic external fun evalCommand(command: ByteArray): ByteArray
}
