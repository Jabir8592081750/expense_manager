# Room entities are kept by Room's generated code; nothing extra needed.

# WebRTC uses JNI; its classes/methods are called from native code and must survive R8.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
