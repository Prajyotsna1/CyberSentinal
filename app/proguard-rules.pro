# Preserve names for native entry points, stack traces, and the independently
# compiled USB instrumentation APK. No test code or test activity ships here.
-dontobfuscate
-keepattributes LineNumberTable,SourceFile,Signature,InnerClasses,EnclosingMethod

# File import and native runtimes (JNI).
-keep class ai.onnxruntime.** { *; }
-keep class com.googlecode.tesseract.** { *; }

# The offline suite calls app code and these runtime APIs from a separate DEX.
# Keep that boundary intact while R8 prunes unused dependencies and icon sets.
-keep class com.example.scamcallmonitor.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class androidx.activity.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.arch.core.** { *; }
-keep class androidx.tracing.** { *; }
-keep class androidx.collection.** { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class androidx.core.content.** { *; }
-keep class androidx.core.app.ActivityOptionsCompat { *; }
-keep class androidx.core.os.*Compat { *; }
-keep class androidx.core.view.*Compat { *; }
-keep class androidx.core.view.ViewGroupKt { *; }
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.** { *; }
-keep class androidx.compose.foundation.Scroll* { *; }
-keep class androidx.compose.foundation.gestures.FlingBehavior { *; }
-keep class androidx.compose.foundation.layout.* { *; }
-keep class com.google.common.util.concurrent.ListenableFuture { *; }
-keep class com.google.zxing.BarcodeFormat { *; }
-keep class com.google.zxing.common.BitMatrix { *; }
-keep class com.google.zxing.qrcode.QRCodeWriter { *; }
