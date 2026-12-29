# The download engine is called from its native part and reads JSON by reflection.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn java.beans.**
-dontwarn org.w3c.dom.**

# A copied error keeps its line numbers. Names are still shortened.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
