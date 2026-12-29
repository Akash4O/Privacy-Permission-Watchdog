# Keep Shizuku UserService and AIDL stub
-keep class com.privacywatchdog.app.shizuku.WatchdogShellService { *; }
-keep class com.privacywatchdog.app.shizuku.IWatchdogShellService { *; }
-keep class com.privacywatchdog.app.shizuku.IWatchdogShellService$Stub { *; }
-keepattributes *Annotation*

# Kotlinx Serialization
-keepattributes Signature, InnerClasses, EnclosingMethod
-keep,includedescriptorclasses class com.privacywatchdog.app.ai.**$$serializer { *; }
-keepclassmembers class com.privacywatchdog.app.ai.** {
    *** Companion;
}
-keepclasseswithmembers class com.privacywatchdog.app.ai.** {
    kotlinx.serialization.KSerializer serializer(...);
}
