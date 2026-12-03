# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.kronoidz.shh.crypto.**$$serializer { *; }
-keepclassmembers class com.kronoidz.shh.crypto.** {
    *** Companion;
}
-keepclasseswithmembers class com.kronoidz.shh.crypto.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# BouncyCastle Argon2id
-dontwarn org.bouncycastle.**
-keep class org.bouncycastle.crypto.generators.Argon2BytesGenerator { *; }
-keep class org.bouncycastle.crypto.params.Argon2Parameters** { *; }
