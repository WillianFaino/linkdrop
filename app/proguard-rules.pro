-keep class com.yausername.** { *; }
-dontwarn com.yausername.**

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.linkdrop.app.domain.**$$serializer { *; }
-keepclassmembers class com.linkdrop.app.domain.** {
    *** Companion;
}
-keep class com.linkdrop.app.engine.** { *; }
