# Release hardening R8/ProGuard keep rules for DTRA Quantum

# Keep stack trace line numbers with anonymized source file names
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx.serialization generated serializers & annotations
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# BouncyCastle post-quantum cryptography providers (ML-DSA, ML-KEM, SLH-DSA, SHA3/SHAKE)
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# Room entities & DAOs
-keep class com.example.data.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# ZXing QR encoding/decoding
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# CameraX reflection hooks
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# Keep P2P wire models, crypto proof envelopes, and identity schemas
-keep class com.example.crypto.** { *; }
-keep class com.example.p2p.** { *; }
-keep class com.example.dlt.contracts.** { *; }
