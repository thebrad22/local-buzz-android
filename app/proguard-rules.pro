# LocalBuzz release R8/ProGuard rules.
# Most defaults come from the AGP-bundled proguard-android-optimize.txt; the
# rules below cover libraries whose reflection/serialization usage R8 can't
# infer on its own. Extend this file as later chunks add features rather than
# disabling shrinking/obfuscation wholesale.

# Kotlin Serialization: keep generated serializer companions and @Serializable
# classes discoverable at runtime.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.localbuzz.app.**$$serializer { *; }
-keepclassmembers class com.localbuzz.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.localbuzz.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Hilt / Dagger generated code is already covered by Hilt's own consumer rules.

# Firebase / gRPC reflect on some model fields; keep them defensively even
# before real Firestore models exist so later chunks don't regress silently.
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# RevenueCat ships its own consumer ProGuard rules; nothing extra needed here.
