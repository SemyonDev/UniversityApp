# R8 is enabled for release. Retrofit, OkHttp, Room, Hilt and Moshi (codegen) all ship their own
# consumer rules, so only app-specific rules belong here.

# Keep line numbers for readable crash stack traces, hide the original file name.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
