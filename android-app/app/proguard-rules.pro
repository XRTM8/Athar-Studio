# Proguard / R8 rules for Athar Studio
# Keep BuildConfig and enum values used via Enum.valueOf / .name in JSON codecs
-keep class app.xrtm8.athar.BuildConfig { *; }
-keepclassmembers enum app.xrtm8.athar.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum app.xrtm8.athar.project.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve Compose runtime annotations
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}

# Coroutines & Lifecycle warnings suppression
-dontwarn kotlinx.coroutines.**

# Keep line numbers for crash stack traces in release builds
-keepattributes SourceFile,LineNumberTable,*Annotation*
