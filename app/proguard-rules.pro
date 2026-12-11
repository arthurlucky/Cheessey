# Proguard rules for Cheessey Chess Engine

# Keep all native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep chess engine classes
-keep class dev.xzyyysh.chessengine.** { *; }
-keep class dev.xzyyysh.cheessey.** { *; }

# Keep UI classes
-keep class dev.xzyyysh.cheesseyloader.** { *; }

# Keep Material Design classes
-keep class com.google.android.material.** { *; }
-dontwarn com.google.android.material.**

# Keep AndroidX classes
-keep class androidx.** { *; }
-dontwarn androidx.**

# Keep Android system classes
-keep class android.** { *; }
-dontwarn android.**

# Keep enum classes
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Maia3 engine classes
-keep class dev.xzyyysh.chessengine.engine.ChessyMaia { *; }
-keep class dev.xzyyysh.chessengine.MaiaModelInitializer { *; }
-keep class dev.xzyyysh.chessengine.engine.ChessyEngineManager { *; }

# Keep callbacks and listeners
-keep interface * {
    <methods>;
}

# Keep annotations
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes Exceptions
-keepattributes SourceFile,LineNumberTable

# Preserve line numbers for debugging
-renamesourcefileattribute SourceFile

# Remove logging in release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
