# ProGuard rules for Volcanologist
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.volcanologist.app.model.**$$serializer { *; }
-keepclassmembers class com.volcanologist.app.model.** {
    *** Companion;
}
