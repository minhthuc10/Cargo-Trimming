# Keep UniFFI / JNA native interface and Gson data models if R8/ProGuard minification is enabled
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class com.maritime.cargotrimming.ffi.** { *; }
-keep class com.maritime.cargotrimming.model.** { *; }
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault
