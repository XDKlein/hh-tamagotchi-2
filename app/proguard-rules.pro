-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class no.oslo.sofiesgate5.data.model.**$$serializer { *; }
-keepclassmembers class no.oslo.sofiesgate5.data.model.** {
    *** Companion;
}
