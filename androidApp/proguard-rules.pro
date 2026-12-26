# Project-specific R8 / ProGuard rules for MionMobile.
# Release builds enable R8 minification (see androidApp/build.gradle.kts).
# Verify Cast, BiometricPrompt, WorkManager, and Navigation 3 routes
# on a release build whenever these rules change.

# Preserve source file names and line numbers for readable crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Google Cast OptionsProvider is instantiated reflectively from AndroidManifest.xml metadata.
-keep public class com.rmc8.mionmobile.CastOptionsProvider {
    public <init>();
    public *;
}

# Navigation 3 routes and kotlinx.serialization metadata.
-keepattributes *Annotation*,InnerClasses
-keepclassmembers class com.rmc8.mionmobile.**$$serializer {
    *;
}
-keep @kotlinx.serialization.Serializable class com.rmc8.mionmobile.** {
    *;
}
-if @kotlinx.serialization.Serializable class com.rmc8.mionmobile.**
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Room database implementations are instantiated reflectively (e.g. WorkManager's WorkDatabase_Impl).
# Room 2.6.1's consumer rule only keeps the class and strips its no-arg constructor.
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}

# WorkManager workers instantiated reflectively by WorkerFactory.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Prevent stripping Media3 / Cast reflection warnings if R8 is enabled.
-dontwarn com.google.android.gms.cast.**
-dontwarn androidx.media3.**
-dontwarn androidx.biometric.**
