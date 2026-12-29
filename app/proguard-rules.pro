# Kotlinx Serialization
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep,includedescriptorclasses class com.privacywatchdog.app.ai.**$$serializer { *; }
-keepclassmembers class com.privacywatchdog.app.ai.** {
    *** Companion;
}
-keepclasseswithmembers class com.privacywatchdog.app.ai.** {
    kotlinx.serialization.KSerializer serializer(...);
}
