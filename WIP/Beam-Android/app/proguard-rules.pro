# Called from native code
-keep class org.webrtc.** { *; }
-keep class org.jni_zero.** { *; }
-dontwarn org.webrtc.**
-dontwarn org.jni_zero.JniZeroJni
-keepattributes SourceFile,LineNumberTable
