# Preserve readable stack traces for CrashActivity's copyable crash log
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keep class com.mika.gamespace.CrashActivity { *; }

# Keep @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep WebView @JavascriptInterface bridge methods intact for window.Android.*
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.mika.gamespace.ui.mika.MikaJsBridge { *; }
-keep class com.mika.gamespace.ui.mika.StudioJsBridge { *; }

# Keep Android manifest components explicitly
-keep public class com.mika.gamespace.MainActivity { *; }
-keep public class com.mika.gamespace.MikaApplication { *; }
-keep public class com.mika.gamespace.capture.ScreenCaptureActivity { *; }
-keep public class com.mika.gamespace.capture.ScreenCaptureService { *; }
-keep public class com.mika.gamespace.overlay.SidebarOverlayService { *; }
-keep public class com.mika.gamespace.focus.MikaCallScreeningService { *; }
-keep public class com.mika.gamespace.mika.MikaListenActivity { *; }
-keep public class com.mika.gamespace.receiver.BootReceiver { *; }
-keep class com.mika.gamespace.ultron.FloatingMikaController$Mika3dJsBridge { *; }
-keep class com.mika.gamespace.ultron.MikaBrain { *; }
-keep class com.mika.gamespace.ultron.UltronEngine { *; }
-keep class com.mika.gamespace.ultron.UltronEngine$* { *; }
-keep class com.mika.gamespace.ultron.ApexUltron { *; }
-keep class com.mika.gamespace.ultron.EliteUltron { *; }
-keep public class com.mika.gamespace.ultron.MikaNetGuardService { *; }
