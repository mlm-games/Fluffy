# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

-keepattributes Signature
-keepattributes *Annotation*
-dontobfuscate

-keep class * implements android.os.Parcelable {
  public static final android.os.Parcelable$Creator *;
}

-keepattributes RuntimeVisibleAnnotations

-keep class androidx.core.content.FileProvider { *; }
-keep class app.fluffy.work.** { *; }
-keepnames class app.fluffy.work.**
-keep class app.fluffy.provider.LocalDocumentsProvider { *; }

-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**

# JSch resolves channels, ciphers, key-exchange and key generators by class name
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
