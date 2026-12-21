# ProGuard / R8 optimization and keep rules for Rolet Cam

# Keep line numbers and source file attribute minimally for actionable crash traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# CameraX reflection & provider safety (CameraX also bundles consumer rules)
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class androidx.camera.core.CameraXConfig$Provider { *; }
-dontwarn androidx.camera.core.**

# OkHttp / Coil optional TLS & annotation dependencies (bundled consumer rules handle the rest)
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn javax.annotation.**

# Play Services optional classes
-dontwarn com.google.android.gms.**

# Strip verbose and debug log calls from release builds while preserving Log.i/w/e
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
