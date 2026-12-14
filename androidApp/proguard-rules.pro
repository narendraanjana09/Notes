# kotlinx.serialization / ktor / room are covered by their consumer rules; keep generated serializers and Crashlytics symbols readable.
-keepattributes *Annotation*, InnerClasses, Signature, SourceFile, LineNumberTable
-keep,includedescriptorclasses class com.nsa.notes.**$$serializer { *; }
-keepclassmembers class com.nsa.notes.** { *** Companion; }
-keepclasseswithmembers class com.nsa.notes.** { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
