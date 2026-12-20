# R8 rules for the release build. Most libraries (Firebase, GitLive, kotlinx.serialization, Koin, Coil, Compose,
# RevenueCat, Play services) ship their own consumer rules; only what they can't know goes here.

# Readable Crashlytics stack traces: keep line numbers, hide the source file names. The Crashlytics Gradle plugin
# uploads the mapping file for each release build.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
# Custom exceptions keep their names in crash reports.
-keep public class * extends java.lang.Exception

# kotlinx.serialization: DTOs and typed routes are looked up through their generated serializers. The library's
# bundled rules cover serializer() calls; these keep the companion lookups R8 can't see through.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,Signature,EnclosingMethod
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
