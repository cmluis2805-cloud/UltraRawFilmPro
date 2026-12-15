# UltraRaw Film Pro ProGuard Rules
-keep class com.ultraraw.filmpro.** { *; }

# Camera2 API
-keep class android.hardware.camera2.** { *; }

# OpenGL ES 3.0
-keep class android.opengl.** { *; }

# ML Kit / TensorFlow Lite
-keep class com.google.mlkit.** { *; }
-keep class org.tensorflow.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn android.hardware.camera2.**
-dontwarn android.opengl.**
