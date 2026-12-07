# osmdroid reads a few fields reflectively and ships its own config; keep it whole.
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# kotlinx.serialization generated serializers
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * { @kotlinx.serialization.Serializable <methods>; }
