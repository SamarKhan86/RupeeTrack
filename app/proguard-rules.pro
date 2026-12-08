# Add project specific ProGuard rules here.

# Jakarta Mail / Eclipse Angus Mail / Jakarta Activation
-keep class org.eclipse.angus.** { *; }
-keep interface org.eclipse.angus.** { *; }
-keep class org.eclipse.angus.mail.handlers.** { *; }
-keep class jakarta.mail.** { *; }
-keep interface jakarta.mail.** { *; }
-keep class jakarta.activation.** { *; }
-keep interface jakarta.activation.** { *; }
-keep class com.sun.activation.** { *; }
-keep interface com.sun.activation.** { *; }
-keepclassmembers class * extends jakarta.mail.Service {
    public <init>(jakarta.mail.Session, jakarta.mail.URLName);
}
-keepclassmembers class * implements jakarta.activation.DataContentHandler { *; }
-keepclassmembers class * implements jakarta.activation.CommandObject { *; }
-dontwarn org.eclipse.angus.**
-dontwarn jakarta.mail.**
-dontwarn jakarta.activation.**
-dontwarn com.sun.activation.**
-dontwarn java.beans.**
-dontwarn javax.naming.**
-dontwarn javax.security.sasl.**
-dontwarn org.ietf.jgss.**
-dontwarn java.awt.**

# Room Database & App Models
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keepclassmembers enum com.rupeetrack.app.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-dontwarn androidx.room.paging.**

# EncryptedSharedPreferences / Tink
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
    <methods>;
}
-dontwarn com.google.crypto.tink.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
