# JavaSteam / SteamKit - keep protobuf and crypto classes
-keep class in.dragonbra.javasteam.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class org.spongycastle.** { *; }

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# SpongyCastle — LDAP/JNDI classes not available on Android
-dontwarn javax.naming.**

# Tink / ErrorProne / JSpecify annotations — compile-time or optional JVM APIs
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.jspecify.annotations.**
-keep class com.google.crypto.tink.proto.** { *; }
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}

# Archive extraction (commons-compress & junrar optional codecs/logging)
-dontwarn org.apache.commons.compress.**
-dontwarn com.github.junrar.**
-dontwarn org.slf4j.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# JavaSteam — optional Zstd dependency not bundled
-dontwarn com.github.luben.zstd.**

# Keep sealed class names for readable ::class.simpleName in logs
-keepnames class com.sdvsync.steam.AuthState*
-keepnames class com.sdvsync.steam.AuthEvent*
-keepnames class com.sdvsync.steam.ConnectionState*
