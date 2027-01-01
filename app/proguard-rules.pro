# gomobile registers JNI methods and looks up these class names from native code.
-keep class go.** { *; }
-keep class xmbridge.** { *; }

# LiteRT's native interpreter invokes the Java API via JNI.
-keep class org.tensorflow.lite.** { *; }
