# Keep AndroidManifest-declared entry points and widget receivers intact
-keep public class com.digitalmuslim.app.MainActivity { *; }
-keep public class com.digitalmuslim.app.AdhanPlaybackService { *; }
-keep public class com.digitalmuslim.app.PrayerAlarmReceiver { *; }
-keep public class com.digitalmuslim.app.PrayerBootReceiver { *; }
-keep public class com.digitalmuslim.app.WaqtHudWidgetProvider { *; }
-keep public class com.digitalmuslim.app.AlienHudBaseWidgetProvider { *; }
-keep public class com.digitalmuslim.app.AlienHudAstrolabeWidgetProvider { *; }
-keep public class com.digitalmuslim.app.AlienHudTelemetryWidgetProvider { *; }
-keep public class com.digitalmuslim.app.AlienHudRailWidgetProvider { *; }
-keep public class com.digitalmuslim.app.AlienHudQuantumWidgetProvider { *; }
-keep public class com.digitalmuslim.app.AlienHudObservatoryWidgetProvider { *; }
-keep public class com.digitalmuslim.app.AlienHudVisorWidgetProvider { *; }

# Preserve enum values referenced via name/reflection or widget config
-keepclassmembers enum com.digitalmuslim.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve ZXing QR writer
-keep class com.google.zxing.** { *; }

# Silence harmless warnings from Android/org.json optional references
-dontwarn org.json.**
