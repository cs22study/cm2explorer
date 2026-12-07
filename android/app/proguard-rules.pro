# Keep core domain models
-keep class com.cs22study.cm2explorer.core.** { *; }

# Keep Shizuku AIDL and UserService (instantiated by reflection in Shizuku process)
-keep class com.cs22study.cm2explorer.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }
