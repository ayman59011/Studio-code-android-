# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Preserve line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# :java-compiler-compat module (required by Eclipse ECJ on Android ART)
-keep class javax.lang.model.** { *; }
-keep class javax.tools.** { *; }
-keep class javax.annotation.processing.** { *; }
-dontwarn javax.lang.model.**
-dontwarn javax.tools.**
-dontwarn javax.annotation.processing.**

# Eclipse JDT Compiler (ECJ) reflective internals
-keep class org.eclipse.jdt.** { *; }
-dontwarn org.eclipse.jdt.**

# Android R8 / D8 programmatic dexer
-keep class com.android.tools.r8.** { *; }
-dontwarn com.android.tools.r8.**

# Android apksig signer & verifier
-keep class com.android.apksig.** { *; }
-dontwarn com.android.apksig.**
