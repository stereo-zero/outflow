# Keep Room & SQLCipher native bindings
-keep class net.zetetic.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn net.zetetic.**

# Keep Kotlinx Serialization models for encrypted backup/restore v1
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.outflow.domain.model.**$$serializer { *; }
-keepclassmembers class com.outflow.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.outflow.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.outflow.finance.data.repository.**$$serializer { *; }
-keepclassmembers class com.outflow.finance.data.repository.** {
    *** Companion;
}
-keepclasseswithmembers class com.outflow.finance.data.repository.** {
    kotlinx.serialization.KSerializer serializer(...);
}
