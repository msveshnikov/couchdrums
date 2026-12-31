-keepattributes SourceFile,LineNumberTable
# MediaPipe reads its messages by field names and is called from native code
-keep class com.google.mediapipe.** { *; }
# its journal finds classes by name and looks for itself on the call stack: shrunk, it stops the whole tracker (0.1 did not see anybody)
-keep class com.google.common.flogger.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
# Only name classes that are surely never called: a missing one is a crash on the phone.
# the image embedder with a language model, not used:
-dontwarn com.google.ai.edge.litertlm.**
# not in MediaPipe's own library either:
-dontwarn com.google.mediapipe.proto.CalculatorProfileProto$CalculatorProfile
-dontwarn com.google.mediapipe.proto.GraphTemplateProto$CalculatorGraphTemplate
# the Java side of LiteRT, only its native library is used:
-dontwarn org.tensorflow.lite.InterpreterFactoryApi
-dontwarn org.tensorflow.lite.annotations.UsedByReflection
