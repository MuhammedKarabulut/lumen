# JNI: native metot adları ve geri çağrı arayüzü korunmalı.
-keep class com.lumen.ai.engine.LlamaBridge { *; }
-keep interface com.lumen.ai.engine.LlamaBridge$TokenCallback { *; }
-keep class * implements com.lumen.ai.engine.LlamaBridge$TokenCallback { *; }

# Kotlin metadata / coroutines
-dontwarn org.jetbrains.annotations.**
-keepattributes *Annotation*, InnerClasses, Signature

# Compose
-dontwarn androidx.compose.**

# PDFBox Android & ML Kit (çevrimdışı PDF + OCR + Görsel Etiketleme)
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.google.mlkit.**
