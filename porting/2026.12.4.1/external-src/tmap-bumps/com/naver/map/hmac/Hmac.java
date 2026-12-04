package com.naver.map.hmac;
/** JNI entry points match the library in the user-supplied Naver APK. */
public final class Hmac {
 static { System.loadLibrary("navermaphmac"); }
 private static native String nativeGetMessageDigest(boolean real,String url,String timestamp);
 private static native String nativeGetEncryptUrl(String url);
 private static native void nativeSetCorrectionMillis(long value);
 public static String digest(String url,String timestamp) { return nativeGetMessageDigest(true,url,timestamp); }
 public static void c(String message) { android.util.Log.e("SafetyProbeNative",message); }
}
