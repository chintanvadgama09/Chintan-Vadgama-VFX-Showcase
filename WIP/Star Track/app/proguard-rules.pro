# ML Kit starts its readers by creating these classes by name. Without this rule the release build scans nothing.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keepclassmembers enum cvapps.startrack.** { *; }
# Credential Manager finds its Play services provider by name.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-dontwarn io.grpc.**
-dontwarn com.google.errorprone.annotations.**
