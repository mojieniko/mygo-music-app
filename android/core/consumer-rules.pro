# 保留 QuickJS JNI 绑定
-keep class com.dokar.quickjs.** { *; }
-keepnames class com.dokar.quickjs.** { *; }

# 保留 kotlinx.serialization 模型与伴生对象
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.mojieniko.mygomusic.tv.**$$serializer { *; }
-keepclassmembers class com.mojieniko.mygomusic.tv.** { *** Companion; }
-keep class com.mojieniko.mygomusic.tv.core.model.** { *; }
-keep class com.mojieniko.mygomusic.tv.core.local.** { *; }
-keep class com.mojieniko.mygomusic.tv.companion.** { *; }

# 保留 Conscrypt 与 OkHttp
-dontwarn org.conscrypt.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class org.conscrypt.** { *; }

# 保留 Ktor CIO / Coroutines / Media3 / Coil 相关规则
-dontwarn io.ktor.**
-dontwarn kotlinx.coroutines.**
-dontwarn org.slf4j.**
-dontwarn java.nio.file.**
-dontwarn javax.naming.**
-dontwarn com.google.errorprone.**
-keep class io.ktor.server.cio.** { *; }
-keep class io.ktor.server.engine.** { *; }
-keep class androidx.media3.** { *; }
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-dontwarn coil3.**
-keep class coil3.** { *; }
