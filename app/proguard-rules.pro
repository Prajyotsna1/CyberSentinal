# Prevent code obfuscation for debugging
-dontobfuscate

-keepattributes LineNumberTable
-keepattributes SourceFile
-keepattributes Signature, InnerClasses, EnclosingMethod

# Keep Shizuku AIDL service implementations
-keep class com.example.scamcallmonitor.services.shell.ShellService { *; }
-keep class com.example.scamcallmonitor.IShellService { *; }
-keep class com.example.scamcallmonitor.IShellService$* { *; }
-keep class com.example.scamcallmonitor.ILogCallback { *; }
-keep class com.example.scamcallmonitor.ILogCallback$* { *; }

# Keep Shizuku Provider and API
-keep class rikka.shizuku.** { *; }
