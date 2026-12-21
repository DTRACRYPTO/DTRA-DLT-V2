# Release hardening R8/ProGuard keep rules for DTRA Quantum

# Keep stack trace line numbers with anonymized source file names
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# ==============================================================================
# KEEP ALL APPLICATION CODE IN com.example
# Prevents R8 from stripping Navigation Compose routes, ViewModels, UI state,
# DLT models, consensus, crypto, and repositories in release builds.
# ==============================================================================
-keep class com.example.** { *; }
-keepclassmembers class com.example.** { *; }
-dontwarn com.example.**

# ==============================================================================
# KOTLINX.SERIALIZATION & NAVIGATION COMPOSE TYPE-SAFE ROUTES
# ==============================================================================
-dontnote kotlinx.serialization.AnnotationsKt
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers @kotlinx.serialization.Serializable class * { *; }
-keep class * implements kotlinx.serialization.KSerializer {
    <init>(...);
    *;
}
-keep class * extends kotlinx.serialization.internal.GeneratedSerializer { *; }
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$serializer { *; }
-keep,includedescriptorclasses class com.example.**$$serializer { *; }

# Explicit keep for all Navigation route objects in MainActivity
-keep class com.example.UploadRoute { *; }
-keep class com.example.MarketRoute { *; }
-keep class com.example.DappsRoute { *; }
-keep class com.example.LedgerRoute { *; }
-keep class com.example.WalletRoute { *; }
-keep class com.example.AuditRoute { *; }
-keep class com.example.MessagesRoute { *; }
-keep class com.example.IdentityVaultRoute { *; }

# ==============================================================================
# SQLCIPHER & ZETETIC NATIVE DATABASE BINDINGS
# Critical: prevents ClassNotFoundException / NoSuchMethodError in release builds
# ==============================================================================
-keep class net.zetetic.** { *; }
-keepclassmembers class net.zetetic.** { *; }
-dontwarn net.zetetic.**

# ==============================================================================
# ANDROIDX BIOMETRIC & FRAGMENT
# ==============================================================================
-keep class androidx.biometric.** { *; }
-keepclassmembers class androidx.biometric.** { *; }
-dontwarn androidx.biometric.**
-keep class androidx.fragment.app.** { *; }
-dontwarn androidx.fragment.app.**

# ==============================================================================
# ROOM & SQLITE
# ==============================================================================
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.**
-keep class androidx.sqlite.** { *; }
-dontwarn androidx.sqlite.**

# ==============================================================================
# BOUNCYCASTLE POST-QUANTUM CRYPTOGRAPHY (ML-DSA, ML-KEM, SLH-DSA, SHA3/SHAKE)
# ==============================================================================
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# ==============================================================================
# ZXING QR CODE ENGINE
# ==============================================================================
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# ==============================================================================
# CAMERAX
# ==============================================================================
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**
