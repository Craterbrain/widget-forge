# ONNX Runtime's native code looks up its Java classes, constructors and fields by name (JNI GetMethodID/GetFieldID); shrinking or renaming them aborts the app.
-keep class ai.onnxruntime.** { *; }
-keepclassmembers class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
# the Remote Compose writer/player pieces that build the spinning widgets
-keep class androidx.compose.remote.** { *; }
-dontwarn androidx.compose.remote.**
