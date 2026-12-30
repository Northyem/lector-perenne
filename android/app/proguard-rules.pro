# Keep readable class/method names while enabling full R8 dead-code shrinking
# (strips ~35 MB of unused material-icons-extended + tooling) and ART AOT optimization.
-dontobfuscate
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,*Annotation*,Exceptions,SourceFile,LineNumberTable

# Native Rust JNI bridge
-keep class app.lumen.epubreader.bridge.** { *; }
-keepclasseswithmembernames class app.lumen.epubreader.bridge.LumenBridge {
    native <methods>;
}

# Dynamically loaded Keiyoushi / Mihon extensions (DexClassLoader host API contract)
-keep class eu.kanade.tachiyomi.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class org.jsoup.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class uy.kohesive.injekt.** { *; }
-keep class * extends uy.kohesive.injekt.api.TypeReference { *; }
-keep class * extends androidx.lifecycle.ViewModel { <init>(...); }
-keep class * extends androidx.lifecycle.AndroidViewModel { <init>(...); }
-keep class rx.** { *; }
-keep class androidx.preference.** { *; }
-keep class kotlin.coroutines.** { *; }
-keep class kotlinx.coroutines.** { *; }

# Keep Google ML Kit (translate + OCR) & Gemini Nano AICore (genai-prompt)
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.android.datatransport.** { *; }

# Suppress optional JVM/desktop/platform warnings from okhttp/jsoup/serialization/rxjava
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-dontwarn rx.**
-dontwarn uy.kohesive.injekt.**
-dontwarn kotlinx.serialization.**
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
