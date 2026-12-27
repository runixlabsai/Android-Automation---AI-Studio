# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.example.model.**$$serializer { *; }
-keepclassmembers class com.example.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# Firebase / Credentials / Coroutines
-keepattributes EnclosingMethod
-keepclassmembers class * extends com.google.firebase.firestore.FirebaseFirestoreException { *; }
-keepclassmembers class com.example.data.** {
    public <init>(...);
}
-keep class com.example.domain.BackupAutomationWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.domain.GovernanceMonitorWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.domain.VectorIndexSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-dontwarn androidx.work.**

# Strip verbose debug logs in minified release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
