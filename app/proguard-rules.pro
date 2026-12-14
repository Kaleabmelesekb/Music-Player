# Libraries that find their own classes by name, or call into native code, must keep them.
-keep class org.jaudiotagger.** { *; }
-keep class jcifs.** { *; }
-keep class io.github.anilbeesetti.nextlib.** { *; }
-keep class androidx.media3.decoder.** { *; }
-keep class com.jsyn.** { *; }
-keep class com.softsynth.** { *; }
-keep class dev.sonara.player.player.StudioProcessor { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Desktop-only classes these libraries mention but never reach on Android.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
-dontwarn javax.naming.**
-dontwarn javax.security.**
-dontwarn org.ietf.jgss.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.**
-dontwarn com.jsyn.**
-dontwarn jcifs.**
-dontwarn org.jaudiotagger.**

# VLC engine
-keep class org.videolan.** { *; }
-dontwarn org.videolan.**
