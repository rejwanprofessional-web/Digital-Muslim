package com.digitalmuslim.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context, manager, ids)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val manager = AppWidgetManager.getInstance(context)
        refresh(context, manager, manager.getAppWidgetIds(ComponentName(context, DigitalMuslimWidgetProvider::class.java)))
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        refresh(context, manager, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            refresh(context, AppWidgetManager.getInstance(context),
                AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, DigitalMuslimWidgetProvider::class.java)))
        }
    }

    companion object {
        fun refresh(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return

            // Render a safe, visible first frame before any calculations or network work.
            // If later calculation fails, the widget still has meaningful content.
            val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
            val initialBn = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
                .getString("language", "bn") == "bn"
            views.setTextViewText(R.id.widget_hijri, if (initialBn) "ডিজিটাল মুসলিম" else "DIGITAL MUSLIM")
            views.setTextViewText(R.id.widget_date, SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date()))
            views.setTextViewText(R.id.widget_location, if (initialBn) "অবস্থান" else "LOCATION")
            views.setTextViewText(R.id.widget_clock, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
            views.setTextViewText(R.id.widget_next_title, if (initialBn) "নামাজের সময়" else "PRAYER TIMES")
            views.setTextViewText(R.id.widget_next_name, if (initialBn) "লোড হচ্ছে" else "Loading")
            views.setTextViewText(R.id.widget_next_time, "--:--")
            views.setTextViewText(R.id.widget_countdown, if (initialBn) "অনুগ্রহ করে অপেক্ষা করুন" else "Please wait")
            views.setTextViewText(R.id.widget_ring_count, if (initialBn) "০/৫" else "0/5")
            views.setTextViewText(R.id.widget_ring_caption, if (initialBn) "সম্পন্ন" else "DONE")
            views.setTextViewText(R.id.widget_ring_status, if (initialBn) "আজকের অগ্রগতি" else "TODAY'S PROGRESS")
            views.setTextViewText(R.id.widget_tracker, if (initialBn) "○ ফজর  ○ যোহর  ○ আসর  ○ মাগরিব  ○ ইশা" else "○ Fajr  ○ Dhuhr  ○ Asr  ○ Maghrib  ○ Isha")
            views.setTextViewText(R.id.widget_tahajjud_label, if (initialBn) "তাহাজ্জুদের শেষ সময়" else "TAHAJJUD ENDS")
            views.setTextViewText(R.id.widget_tahajjud_time, "--:--")
            views.setTextViewText(R.id.widget_sunrise_label, if (initialBn) "সূর্যোদয়" else "SUNRISE")
            views.setTextViewText(R.id.widget_sunrise, "--:--")
            views.setTextViewText(R.id.widget_weather, if (initialBn) "আবহাওয়া" else "WEATHER")
            val initialPrayerIds = intArrayOf(R.id.widget_fajr, R.id.widget_dhuhr, R.id.widget_asr, R.id.widget_maghrib, R.id.widget_isha)
            initialPrayerIds.forEach { views.setTextViewText(it, "--:--") }
            val initialPrayerLabels = listOf(
                R.id.widget_fajr_label to if (initialBn) "ফজর" else "FAJR",
                R.id.widget_dhuhr_label to if (initialBn) "যোহর" else "DHUHR",
                R.id.widget_asr_label to if (initialBn) "আসর" else "ASR",
                R.id.widget_maghrib_label to if (initialBn) "মাগরিব" else "MAGHRIB",
                R.id.widget_isha_label to if (initialBn) "ইশা" else "ISHA"
            )
            initialPrayerLabels.forEach { (id, label) -> views.setTextViewText(id, label) }
            val launchIntent = Intent(context, MainActivity::class.java)
            val launchPi = android.app.PendingIntent.getActivity(context, 7100, launchIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_root, launchPi)
            ids.forEach { manager.updateAppWidget(it, views) }

            val prefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
            val lat = (prefs.getString("lat", "22.19") ?: "22.19").toDoubleOrNull() ?: 22.19
            val lon = (prefs.getString("lon", "88.42") ?: "88.42").toDoubleOrNull() ?: 88.42
            val method = prefs.getString("method", "MWL") ?: "MWL"
            val hanafi = prefs.getBoolean("hanafi", true)
            val highRule = prefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
            val bn = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("language", "bn") == "bn"
            val now = Date()
            val angles = when (method) {
                "ISNA" -> 15.0 to 15.0
                "EGYPT" -> 19.5 to 17.5
                "KARACHI" -> 18.0 to 18.0
                else -> 18.0 to 17.0
            }
            val rawTimes = calculatePrayerTimes(now, lat, lon, angles.first, angles.second, if (hanafi) 2.0 else 1.0, highRule)
            val offsets = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
            val prayerList = rawTimes.filter { it.first != "Sunrise" }.map { (name, value) ->
                val key = when {
                    name == "Fajr" -> "fajr"
                    name == "Dhuhr" -> "dhuhr"
                    name.startsWith("Asr") -> "asr"
                    name == "Maghrib" -> "maghrib"
                    else -> "isha"
                }
                val offset = prefs.getInt("offset_$key", 0)
                val adjusted = if (value == "N/A") value else try {
                    val parsed = SimpleDateFormat("hh:mm a", Locale.US).parse(value)!!
                    SimpleDateFormat("hh:mm a", Locale.US).format(Date(parsed.time + offset * 60000L))
                } catch (_: Exception) { value }
                name to adjusted
            }
            val timeParser = SimpleDateFormat("hh:mm a", Locale.US)
            val upcoming = prayerList.mapNotNull { (name, value) ->
                try {
                    val parsed = timeParser.parse(value) ?: return@mapNotNull null
                    val cal = Calendar.getInstance().apply {
                        time = now
                        set(Calendar.HOUR_OF_DAY, parsed.hours)
                        set(Calendar.MINUTE, parsed.minutes)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (cal.timeInMillis <= now.time) cal.add(Calendar.DAY_OF_YEAR, 1)
                    Triple(name, value, cal.timeInMillis)
                } catch (_: Exception) { null }
            }.minByOrNull { it.third }
            val currentTime = SimpleDateFormat("hh:mm", Locale.getDefault()).format(now)
            val dateText = SimpleDateFormat("EEEE, dd MMMM", if (bn) Locale("bn", "IN") else Locale.getDefault()).format(now)
            val hijri = civilHijri(Calendar.getInstance().get(Calendar.YEAR), Calendar.getInstance().get(Calendar.MONTH) + 1, Calendar.getInstance().get(Calendar.DAY_OF_MONTH))
            val hijriMonths = if (bn) listOf("মুহাররম","সফর","রবিউল আউয়াল","রবিউস সানি","জমাদিউল উলা","জমাদিউস সানি","রজব","শাবান","রমজান","শাওয়াল","জিলকদ","জিলহজ") else listOf("Muharram","Safar","Rabi al-Awwal","Rabi al-Thani","Jumada al-Ula","Jumada al-Akhirah","Rajab","Sha'ban","Ramadan","Shawwal","Dhu al-Qi'dah","Dhu al-Hijjah")
            val hijriText = if (bn) "${hijri.third} ${hijriMonths[(hijri.second - 1).coerceIn(0,11)]} ${hijri.first} হিজরি" else "${hijri.third} ${hijriMonths[(hijri.second - 1).coerceIn(0,11)]} ${hijri.first} AH"
            val locName = prefs.getString("location_name", if (lat in 21.0..24.0 && lon in 87.0..90.0) "Jaynagar, West Bengal" else "Saved location")
                ?: "Saved location"
            views.setTextViewText(R.id.widget_hijri, hijriText)
            views.setTextViewText(R.id.widget_date, dateText)
            views.setTextViewText(R.id.widget_location, locName)
            views.setTextViewText(R.id.widget_clock, currentTime)
            views.setTextViewText(R.id.widget_next_title, if (bn) "পরবর্তী নামাজ" else "NEXT PRAYER")
            views.setTextViewText(R.id.widget_next_name, upcoming?.first?.let { prayerName(it, bn) } ?: "--")
            views.setTextViewText(R.id.widget_next_time, upcoming?.second ?: "--:--")
            val remaining = upcoming?.third?.minus(now.time) ?: 0L
            val hours = remaining / 3600000L
            val minutes = (remaining % 3600000L) / 60000L
            views.setTextViewText(R.id.widget_countdown, if (bn) "${hours} ঘণ্টা ${minutes} মিনিট বাকি" else "${hours}h ${minutes}m remaining")
            val fajrTime = prayerList.firstOrNull { it.first == "Fajr" }?.second ?: "--:--"
            views.setTextViewText(R.id.widget_tahajjud_label, if (bn) "তাহাজ্জুদের শেষ সময়" else "TAHAJJUD ENDS")
            views.setTextViewText(R.id.widget_tahajjud_time, fajrTime)
            val trackerPrefs = context.getSharedPreferences("prayer_tracker", Context.MODE_PRIVATE)
            val todayKey = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
            val trackerNames = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
            val completedCount = trackerNames.count { prayer -> trackerPrefs.getBoolean("${todayKey}_${prayer}", false) }
            val trackerStatus = trackerNames.joinToString("   ") { prayer ->
                val done = trackerPrefs.getBoolean("${todayKey}_${prayer}", false)
                "${if (done) "✓" else "○"} ${prayerName(prayer, bn)}"
            }
            val ringDotIds = intArrayOf(
                R.id.widget_ring_dot_1,
                R.id.widget_ring_dot_2,
                R.id.widget_ring_dot_3,
                R.id.widget_ring_dot_4,
                R.id.widget_ring_dot_5
            )
            ringDotIds.forEachIndexed { index, viewId ->
                views.setTextColor(viewId, if (index < completedCount) android.graphics.Color.rgb(101, 247, 255) else android.graphics.Color.rgb(69, 81, 109))
            }
            val progressDigits = if (bn) "০১২৩৪৫৬৭৮৯" else "0123456789"
            fun localizedNumber(value: Int): String = value.toString().map { digit -> if (bn) progressDigits[digit.digitToInt()] else digit }.joinToString("")
            views.setTextViewText(R.id.widget_ring_count, "${localizedNumber(completedCount)}/৫".let { if (bn) it else "${completedCount}/5" })
            views.setTextViewText(R.id.widget_ring_caption, if (bn) "সম্পন্ন" else "DONE")
            views.setTextViewText(R.id.widget_ring_status, if (bn) "আজকের অগ্রগতি ${localizedNumber(completedCount * 20)}%" else "TODAY'S PROGRESS ${completedCount * 20}%")
            views.setTextViewText(R.id.widget_tracker, trackerStatus)
            val timeIds = listOf(R.id.widget_fajr, R.id.widget_dhuhr, R.id.widget_asr, R.id.widget_maghrib, R.id.widget_isha)
            val labelIds = listOf(R.id.widget_fajr_label, R.id.widget_dhuhr_label, R.id.widget_asr_label, R.id.widget_maghrib_label, R.id.widget_isha_label)
            val names = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
            names.forEachIndexed { index, name ->
                val pair = prayerList.firstOrNull { it.first == name || (name == "Asr" && it.first.startsWith("Asr")) }
                views.setTextViewText(labelIds[index], prayerName(name, bn))
                views.setTextViewText(timeIds[index], pair?.second ?: "--:--")
            }
            val sunrise = rawTimes.firstOrNull { it.first == "Sunrise" }?.second ?: "--:--"
            views.setTextViewText(R.id.widget_sunrise, sunrise)
            views.setTextViewText(R.id.widget_sunrise_label, if (bn) "সূর্যোদয়" else "SUNRISE")
            views.setTextViewText(R.id.widget_weather, if (bn) "আবহাওয়া লোড হচ্ছে…" else "Weather loading…")
            val launch = Intent(context, MainActivity::class.java)
                .putExtra("open_screen", "Prayer Times")
            val pi = android.app.PendingIntent.getActivity(context, 7100, launch,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            val trackerLaunch = Intent(context, MainActivity::class.java)
                .putExtra("open_screen", "Prayer Tracker")
            val trackerPi = android.app.PendingIntent.getActivity(context, 7101, trackerLaunch,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_tracker, trackerPi)

            ids.forEach { manager.updateAppWidget(it, views) }

            Thread {
                try {
                    val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m&timezone=auto")
                    val connection = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
                    val current = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("current")
                    connection.disconnect()
                    val weather = if (bn) "☼ ${localizedNumber(current.getDouble("temperature_2m").toInt())}° • ${localizedNumber(current.getInt("relative_humidity_2m"))}%" else "☼ ${current.getDouble("temperature_2m").toInt()}° • ${current.getInt("relative_humidity_2m")}%"
                    Handler(Looper.getMainLooper()).post {
                        views.setTextViewText(R.id.widget_weather, weather)
                        ids.forEach { manager.updateAppWidget(it, views) }
                    }
                } catch (_: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        views.setTextViewText(R.id.widget_weather, if (bn) "আবহাওয়ার তথ্য পাওয়া যায়নি" else "Weather unavailable • tap to retry")
                        ids.forEach { manager.updateAppWidget(it, views) }
                    }
                }
            }.start()
        }

        private fun prayerName(name: String, bn: Boolean): String = if (!bn) name else when(name) {
            "Fajr" -> "ফজর"; "Dhuhr" -> "যোহর"; "Asr" -> "আসর"; "Maghrib" -> "মাগরিব"; "Isha" -> "ইশা"
            else -> name
        }
    }
}
