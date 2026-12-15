-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# App models
-keep class com.mimianime.app.data.model.** { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Jsoup
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# Media3 ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# WorkManager
-keep class com.mimianime.app.data.download.DownloadWorker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# Coil
-dontwarn coil3.**
