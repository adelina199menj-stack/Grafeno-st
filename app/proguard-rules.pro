# Keep line numbers & source file metadata for clearer crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations used by Firebase Firestore, Room, and Serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep @Keep annotated classes and members (all 35 Firestore DTOs verified with @Keep)
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * {
    <fields>;
    <methods>;
}
-keepclassmembers @androidx.annotation.Keep class * {
    *;
}

# Safety net for Firestore DTOs annotated with @IgnoreExtraProperties / @PropertyName
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * {
    <init>(...);
    <fields>;
    <methods>;
}
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}

# Firebase, Credentials, GoogleID, and Media3 ship their own consumer ProGuard rules.
# Avoid broad package-wide -keep rules so R8 can strip unused SDK code and unused Material icons.
-dontwarn com.google.firebase.**
-dontwarn androidx.credentials.**

# Kotlinx Serialization (Navigation Compose routes & @Serializable domain models)
-dontnote kotlinx.serialization.Annotations.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.example.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.ui.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.domain.model.**$$serializer { *; }
-keepclassmembers class com.example.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database generated impls & entities
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Media3 relies on its bundled consumer rules; suppress optional dependency warnings
-dontwarn androidx.media3.**

# Coil decoders (GIF / ImageDecoder)
-keep class coil.decode.** { <init>(...); }
-dontwarn coil.**

# Keep Android WebView JavaScript/message interfaces
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# OkHttp / Conscrypt / optional TLS providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
