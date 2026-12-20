# Keep kotlinx.serialization models & Nav3 route keys
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.kavita.android.data.model.**$$serializer { *; }
-keepclassmembers class com.kavita.android.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.kavita.android.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.kavita.android.data.model.** { *; }

-keep,includedescriptorclasses class com.kavita.android.*Route* { *; }
-keep,includedescriptorclasses class com.kavita.android.*Route*$$serializer { *; }
