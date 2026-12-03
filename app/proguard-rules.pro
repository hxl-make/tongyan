-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tongyan.app.model.**$$serializer { *; }
-keepclassmembers class com.tongyan.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.tongyan.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
