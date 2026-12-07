# Keep JavascriptInterface bridge methods intact under R8
-keepattributes *Annotation*
-keepclassmembers class com.ytclean.pro.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.ytclean.pro.player.JsBridge { *; }
-keep class com.ytclean.pro.data.** { *; }
-dontwarn org.json.**
