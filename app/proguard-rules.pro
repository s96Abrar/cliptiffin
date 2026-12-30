# The download engine is called from its native part and reads JSON by reflection.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
# The engine is unpacked with Commons Compress, which makes its zip fields from their classes. Without this the app closes
# at the first download, and only in the minified build.
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { public <init>(); }
-dontwarn java.beans.**
-dontwarn org.w3c.dom.**

# Android can keep a screen's saved state while the app is updated. It holds these by their class name, and every build
# would shorten the names differently: reopening the new app would then close it, or hand a screen another screen's values.
-keepnames enum app.cliptiffin.**
-keepnames class * implements android.os.Parcelable
-keepnames class * extends androidx.lifecycle.ViewModel

# A copied error keeps its line numbers. Names are still shortened.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
