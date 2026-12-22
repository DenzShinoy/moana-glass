# Tangaroa ProGuard / R8 Release Rules

# Keep OSMDroid map tile providers, overlays, and reflection-based views
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# Keep Kotlin Coroutines & Compose metadata cleanly
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn kotlin.**
-dontwarn kotlinx.coroutines.**
