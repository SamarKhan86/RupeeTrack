# Add project specific ProGuard rules here.

# Jakarta Mail / Eclipse Angus Mail / Jakarta Activation
-keep class org.eclipse.angus.** { *; }
-keep interface org.eclipse.angus.** { *; }
-keep class jakarta.mail.** { *; }
-keep interface jakarta.mail.** { *; }
-keep class jakarta.activation.** { *; }
-keep interface jakarta.activation.** { *; }
-keepclassmembers class * extends jakarta.mail.Service {
    public <init>(jakarta.mail.Session, jakarta.mail.URLName);
}
-keepclassmembers class * implements jakarta.activation.DataContentHandler { *; }
-dontwarn org.eclipse.angus.**
-dontwarn jakarta.mail.**
-dontwarn jakarta.activation.**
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
