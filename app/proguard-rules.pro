# The download engine is called from its native part and reads JSON by reflection.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
# The engine is unpacked with Commons Compress, which makes its zip fields from their classes. Without this the app closes
# at the first download, and only in the minified build.
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { public <init>(); }
-dontwarn java.beans.**
-dontwarn org.w3c.dom.**

# A copied error keeps its line numbers. Names are still shortened.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
