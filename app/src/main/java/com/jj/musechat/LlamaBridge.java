package com.jj.musechat;

// Optional llama.cpp JNI bridge (M5). The native library
// (libllama_jni.so, arm64) is NOT bundled in the APK to control size;
// it is delivered with the on-demand model pack / a future native
// build. When absent, available() is false and routing falls through
// to cloud exactly as before M5. Native side contract:
//   nativeLoad(modelPath, nCtx, nThreads) -> handle (0 = fail)
//   nativeComplete(handle, prompt, grammarGbnf, maxTokens, temp)
//       -> generated text (GBNF-constrained JSON)
//   nativeFree(handle)
final class LlamaBridge {
    private static boolean tried;
    private static boolean loaded;

    private LlamaBridge() { }

    static synchronized boolean available() {
        if (!tried) {
            tried = true;
            try {
                System.loadLibrary("llama_jni");
                loaded = true;
            } catch (Throwable t) {
                loaded = false;
            }
        }
        return loaded;
    }

    static native long nativeLoad(String modelPath, int nCtx, int nThreads);
    static native String nativeComplete(long handle, String prompt,
                                        String grammar, int maxTokens,
                                        float temperature);
    static native void nativeFree(long handle);
}
