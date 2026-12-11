# Keep kotlinx.serialization classes used in DataStore
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.minlauncher.app.model.**$$serializer { *; }
-keepclassmembers class com.minlauncher.app.model.** { *** Companion; }
-keepclasseswithmembers class com.minlauncher.app.model.** { kotlinx.serialization.KSerializer serializer(...); }
