package com.digitalmuslim.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.*

private const val DEFAULT_LAT = 22.19
private const val DEFAULT_LON = 88.42

@Composable
fun PrayerTimesScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE) }
    var latText by remember { mutableStateOf(prefs.getString("lat", DEFAULT_LAT.toString()) ?: DEFAULT_LAT.toString()) }
    var lonText by remember { mutableStateOf(prefs.getString("lon", DEFAULT_LON.toString()) ?: DEFAULT_LON.toString()) }
    var method by remember { mutableStateOf(prefs.getString("method", "MWL") ?: "MWL") }
    var hanafi by remember { mutableStateOf(prefs.getBoolean("hanafi", true)) }
    var methodExpanded by remember { mutableStateOf(false) }
    val lat = latText.toDoubleOrNull()?.takeIf { it in -89.0..89.0 } ?: DEFAULT_LAT
    val lon = lonText.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: DEFAULT_LON
    val angles = when (method) {
        "ISNA" -> 15.0 to 15.0
        "EGYPT" -> 19.5 to 17.5
        "KARACHI" -> 18.0 to 18.0
        else -> 18.0 to 17.0
    }
    val times = remember(lat, lon, method, hanafi) {
        calculatePrayerTimes(Date(), lat, lon, angles.first, angles.second, if (hanafi) 2.0 else 1.0)
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tx("Prayer Times", "নামাজের সময়"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(tx("Offline astronomical calculation. Select a calculation convention and Asr rule below.", "অফলাইন জ্যোতির্বৈজ্ঞানিক হিসাব। নিচে গণনা-পদ্ধতি ও আসরের নিয়ম নির্বাচন করুন।"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                times.forEach { (name, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(name, fontWeight = FontWeight.SemiBold)
                        Text(value, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        Text(tx("Calculation method", "গণনা-পদ্ধতি"), fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { methodExpanded = true }) {
                Text(when (method) {
                    "ISNA" -> "ISNA (15°)"
                    "EGYPT" -> "Egyptian (19.5° / 17.5°)"
                    "KARACHI" -> "Karachi (18° / 18°)"
                    else -> "Muslim World League (18° / 17°)"
                })
            }
            DropdownMenu(expanded = methodExpanded, onDismissRequest = { methodExpanded = false }) {
                listOf("MWL", "KARACHI", "EGYPT", "ISNA").forEach { option ->
                    DropdownMenuItem(
                        text = { Text(when (option) {
                            "ISNA" -> "ISNA (15°)"
                            "EGYPT" -> "Egyptian (19.5° / 17.5°)"
                            "KARACHI" -> "Karachi (18° / 18°)"
                            else -> "Muslim World League (18° / 17°)"
                        }) },
                        onClick = { method = option; methodExpanded = false }
                    )
                }
            }
        }
        Text(tx("Asr calculation", "আসরের হিসাব"), fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = hanafi, onClick = { hanafi = true })
            Text(tx("Hanafi", "হানাফি"))
            Spacer(Modifier.width(16.dp))
            RadioButton(selected = !hanafi, onClick = { hanafi = false })
            Text(tx("Standard", "সাধারণ"))
        }
        Text(tx("Location coordinates", "অবস্থানের স্থানাঙ্ক"), fontWeight = FontWeight.Bold)
        OutlinedTextField(latText, { latText = it }, label = { Text(tx("Latitude", "অক্ষাংশ")) }, singleLine = true)
        OutlinedTextField(lonText, { lonText = it }, label = { Text(tx("Longitude", "দ্রাঘিমাংশ")) }, singleLine = true)
        Button(onClick = {
            prefs.edit().putString("lat", latText).putString("lon", lonText)
                .putString("method", method).putBoolean("hanafi", hanafi).apply()
        }) { Text(tx("Save settings", "সেটিংস সংরক্ষণ করুন")) }
        Text(tx("Default location: Jaynagar area, West Bengal. These are calculated estimates, not an official mosque timetable. High-latitude fallback rules, elevation and manual minute adjustments are not yet implemented. Verify timings against a trusted local timetable before relying on them for salah.", "ডিফল্ট অবস্থান: পশ্চিমবঙ্গের জয়নগর এলাকা। এগুলি গণনাভিত্তিক আনুমানিক সময়, সরকারি বা স্থানীয় মসজিদের সময়সূচি নয়। উচ্চ অক্ষাংশের বিকল্প নিয়ম, উচ্চতা ও ম্যানুয়াল মিনিট সংশোধন এখনও যুক্ত হয়নি। নামাজের জন্য স্থানীয় নির্ভরযোগ্য সময়সূচির সঙ্গে মিলিয়ে নিন।"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

private fun calculatePrayerTimes(
    date: Date,
    latitude: Double,
    longitude: Double,
    fajrAngle: Double = 18.0,
    ishaAngle: Double = 17.0,
    asrFactor: Double = 2.0
): List<Pair<String, String>> {
    val cal = Calendar.getInstance().apply { time = date }
    val day = cal.get(Calendar.DAY_OF_YEAR)
    val gamma = 2.0 * PI / 365.0 * (day - 1)
    val eqTime = 229.18 * (0.000075 + 0.001868*cos(gamma) - 0.032077*sin(gamma) - 0.014615*cos(2*gamma) - 0.040849*sin(2*gamma))
    val decl = 0.006918 - 0.399912*cos(gamma) + 0.070257*sin(gamma) - 0.006758*cos(2*gamma) + 0.000907*sin(2*gamma) - 0.002697*cos(3*gamma) + 0.00148*sin(3*gamma)
    val lat = Math.toRadians(latitude)
    val tz = cal.get(Calendar.ZONE_OFFSET) / 3600000.0 + cal.get(Calendar.DST_OFFSET) / 3600000.0
    val noon = 12.0 + tz - longitude/15.0 - eqTime/60.0
    fun hourAngle(altitude: Double): Double {
        val a = Math.toRadians(altitude)
        val denominator = cos(lat) * cos(decl)
        if (abs(denominator) < 1e-9) return Double.NaN
        val c = (sin(a) - sin(lat)*sin(decl)) / denominator
        if (c !in -1.0..1.0) return Double.NaN
        return Math.toDegrees(acos(c)) / 15.0
    }
    fun clock(hours: Double): String {
        if (!hours.isFinite()) return "N/A"
        val mins = ((hours * 60.0).roundToInt() % 1440 + 1440) % 1440
        val h = mins / 60
        val m = mins % 60
        val ampm = if (h < 12) "AM" else "PM"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return String.format(Locale.getDefault(), "%02d:%02d %s", h12, m, ampm)
    }
    val sunriseAngle = hourAngle(-0.833)
    val sunrise = noon - sunriseAngle
    val sunset = noon + sunriseAngle
    val fajr = noon - hourAngle(-fajrAngle)
    val isha = noon + hourAngle(-ishaAngle)
    val shadowAltitude = Math.toDegrees(atan(1.0 / (asrFactor + tan(abs(lat - decl)))))
    val asr = noon + hourAngle(shadowAltitude)
    return listOf("Fajr" to clock(fajr), "Sunrise" to clock(sunrise), "Dhuhr" to clock(noon + 2.0/60.0),
        (if (asrFactor == 2.0) "Asr (Hanafi)" else "Asr (Standard)") to clock(asr),
        "Maghrib" to clock(sunset), "Isha" to clock(isha))
}

@Composable
fun QiblaScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE) }
    val lat = (prefs.getString("lat", DEFAULT_LAT.toString()) ?: DEFAULT_LAT.toString()).toDoubleOrNull() ?: DEFAULT_LAT
    val lon = (prefs.getString("lon", DEFAULT_LON.toString()) ?: DEFAULT_LON.toString()).toDoubleOrNull() ?: DEFAULT_LON
    val bearing = remember(lat, lon) { qiblaBearing(lat, lon) }
    var azimuth by remember { mutableFloatStateOf(Float.NaN) }
    var sensorAvailable by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        sensorAvailable = sensor != null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val matrix = FloatArray(9)
                val orientation = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, orientation)
                azimuth = (Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }
    val relative = if (azimuth.isNaN()) Float.NaN else ((bearing - azimuth + 360f) % 360f)
    Column(modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(tx("Qibla Compass", "কিবলা কম্পাস"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(tx("Kaaba direction from your saved coordinates", "সংরক্ষিত অবস্থান থেকে কাবার দিক"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Default.Navigation, contentDescription = "Qibla needle", modifier = Modifier.size(220.dp).rotate(if (relative.isNaN()) bearing else relative), tint = MaterialTheme.colorScheme.primary)
        Text(if (relative.isNaN()) "Compass unavailable" else "Turn ${relative.roundToInt()}° toward Qibla",
            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Qibla bearing: ${bearing.roundToInt()}° from true north", fontSize = 14.sp)
        Text(if (sensorAvailable) "Rotate your phone flat and move away from magnets or metal objects. Calibrate if the compass drifts."
            else "This device does not expose a rotation-vector sensor. The Qibla bearing is shown, but live compass guidance is unavailable.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Text("Coordinates: %.4f, %.4f".format(Locale.US, lat, lon), fontSize = 11.sp)
    }
}
private fun qiblaBearing(lat: Double, lon: Double): Float {
    val kaabaLat = Math.toRadians(21.4225)
    val kaabaLon = Math.toRadians(39.8262)
    val phi = Math.toRadians(lat)
    val delta = kaabaLon - Math.toRadians(lon)
    return ((Math.toDegrees(atan2(sin(delta), cos(phi)*tan(kaabaLat)-sin(phi)*cos(delta))) + 360.0) % 360.0).toFloat()
}

@Composable
fun WeatherScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE) }
    val lat = prefs.getString("lat", DEFAULT_LAT.toString())?.toDoubleOrNull() ?: DEFAULT_LAT
    val lon = prefs.getString("lon", DEFAULT_LON.toString())?.toDoubleOrNull() ?: DEFAULT_LON
    var result by remember { mutableStateOf("Tap refresh to retrieve current conditions.") }
    var loading by remember { mutableStateOf(false) }
    var stamp by remember { mutableStateOf("") }
    fun load() {
        loading = true
        result = "Loading weather…"
        Thread {
            try {
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m&timezone=auto")
                val connection = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 10000; readTimeout = 10000 }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val current = JSONObject(body).getJSONObject("current")
                val text = "Temperature: ${current.getDouble("temperature_2m")}°C\\nFeels like: ${current.getDouble("apparent_temperature")}°C\\nHumidity: ${current.getInt("relative_humidity_2m")}%\\nWind: ${current.getDouble("wind_speed_10m")} km/h\\nCondition code: ${current.getInt("weather_code")}\\nPrecipitation: ${current.getDouble("precipitation")} mm"
                Handler(Looper.getMainLooper()).post {
                    result = text
                    stamp = "Updated: ${current.optString("time")}"
                    loading = false
                }
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post {
                    result = "Weather could not be loaded. Check your internet connection and try again.\\n${e.localizedMessage ?: "Network error"}"
                    loading = false
                }
            }
        }.start()
    }
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(tx("Weather", "আবহাওয়া"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(tx("Open-Meteo live weather for the saved coordinates. Internet is required; no API key is embedded.", "সংরক্ষিত অবস্থানের জন্য Open-Meteo থেকে আবহাওয়ার তথ্য। ইন্টারনেট প্রয়োজন; অ্যাপে কোনও API key রাখা নেই।"))
        Card {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(result, fontSize = 17.sp, lineHeight = 26.sp)
                if (stamp.isNotBlank()) Text(stamp, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Button(onClick = { load() }, enabled = !loading) { Text(if (loading) "Loading…" else "Refresh weather") }
        Text("Coordinates: %.3f, %.3f".format(Locale.US, lat, lon), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun RamadanScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ramadan_tracker", Context.MODE_PRIVATE) }
    val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    var fasting by remember { mutableStateOf(prefs.getBoolean("fast_$today", false)) }
    var taraweeh by remember { mutableStateOf(prefs.getBoolean("taraweeh_$today", false)) }
    var suhoor by remember { mutableStateOf(prefs.getString("suhoor", "04:15") ?: "04:15") }
    var iftar by remember { mutableStateOf(prefs.getString("iftar", "17:45") ?: "17:45") }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tx("Ramadan Planner", "রমজান পরিকল্পনা"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(tx("Personal Ramadan log. Times are editable examples, not calculated local timetables.", "ব্যক্তিগত রমজান হিসাব। সময়গুলো পরিবর্তনযোগ্য উদাহরণ, স্থানীয়ভাবে গণনা করা সময় নয়।"))
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tx("Today's plan", "আজকের পরিকল্পনা"), fontWeight = FontWeight.Bold)
                OutlinedTextField(suhoor, { suhoor = it; prefs.edit().putString("suhoor", it).apply() }, label = { Text(tx("Suhoor time", "সেহরির সময়")) }, singleLine = true)
                OutlinedTextField(iftar, { iftar = it; prefs.edit().putString("iftar", it).apply() }, label = { Text(tx("Iftar time", "ইফতারের সময়")) }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tx("Fast completed", "রোজা সম্পন্ন"), Modifier.weight(1f))
                    Checkbox(fasting, { fasting = it; prefs.edit().putBoolean("fast_$today", it).apply() })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tx("Taraweeh attended", "তারাবিহ আদায়"), Modifier.weight(1f))
                    Checkbox(taraweeh, { taraweeh = it; prefs.edit().putBoolean("taraweeh_$today", it).apply() })
                }
            }
        }
        Text(tx("Your Ramadan records stay on this device. Use your local mosque timetable for Suhoor and Iftar. A fasting checkbox is a personal record, not a religious judgement.", "রমজানের তথ্য এই ডিভাইসেই সংরক্ষিত থাকে। সেহরি ও ইফতারের জন্য স্থানীয় মসজিদের সময়সূচি অনুসরণ করুন। রোজার চেকবক্সটি ব্যক্তিগত হিসাব, শরয়ি সিদ্ধান্ত নয়।"))
    }
}

@Composable
fun HijriCalendarScreen(modifier: Modifier = Modifier) {
    val now = Calendar.getInstance()
    val h = civilHijri(now.get(Calendar.YEAR), now.get(Calendar.MONTH)+1, now.get(Calendar.DAY_OF_MONTH))
    val months = listOf("Muharram","Safar","Rabi al-Awwal","Rabi al-Thani","Jumada al-Ula","Jumada al-Akhirah","Rajab","Sha'ban","Ramadan","Shawwal","Dhu al-Qi'dah","Dhu al-Hijjah")
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tx("Islamic Calendar", "ইসলামি ক্যালেন্ডার"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Card {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx("Estimated Hijri date", "আনুমানিক হিজরি তারিখ"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${h.third} ${months[(h.second-1).coerceIn(0,11)]} ${h.first} AH", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(now.time))
            }
        }
        Text(tx("This date uses the tabular Islamic civil calendar. It may differ from local moon sighting and the official calendar followed in your area. Confirm religious dates with your local authority.", "এই তারিখ গাণিতিক ইসলামি নাগরিক ক্যালেন্ডার অনুযায়ী। স্থানীয় চাঁদ দেখা বা এলাকার সরকারি ক্যালেন্ডারের সঙ্গে পার্থক্য হতে পারে। ধর্মীয় তারিখ স্থানীয় কর্তৃপক্ষের সঙ্গে নিশ্চিত করুন।"))
    }
}
private fun civilHijri(year: Int, month: Int, day: Int): Triple<Int,Int,Int> {
    val jd = (367*year - (7*(year + (month+9)/12))/4 + (275*month)/9 + day + 1721014)
    val l = jd - 1948440 + 10632
    val n = (l - 1) / 10631
    var ll = l - 10631*n + 354
    val j = ((10985 - ll) / 5316) * ((50*ll)/17719) + (ll/5670) * ((43*ll)/15238)
    ll = ll - ((30-j)/15) * ((17719*j)/50) - (j/16) * ((15238*j)/43) + 29
    val m = (24*ll)/709
    val d = ll - (709*m)/24
    val y = 30*n + j - 30
    return Triple(y, m.coerceIn(1,12), d.coerceIn(1,30))
}

@Composable
fun BackupScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var message by remember { mutableStateOf("Create a local backup of appearance, prayer tracker, Tasbih, Ramadan and location settings.") }
    var pendingRestore by remember { mutableStateOf<JSONObject?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            val root = JSONObject()
            listOf("appearance","prayer_tracker","tasbih","ramadan_tracker","prayer_location").forEach { name ->
                val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val obj = JSONObject()
                prefs.all.forEach { (k,v) -> obj.put(k, v) }
                root.put(name, obj)
            }
            root.put("app", "Digital Muslim")
            root.put("backup_version", 1)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(root.toString(2)) }
            message = "Backup exported successfully."
        } catch (e: Exception) { message = "Backup failed: ${e.localizedMessage}" }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Cannot read file")
            val root = JSONObject(raw)
            require(root.optString("app") == "Digital Muslim" && root.optInt("backup_version") == 1) { "Unsupported backup file" }
            pendingRestore = root
            message = "Backup validated. Review the confirmation before replacing local app data."
        } catch (e: Exception) { message = "Restore failed: ${e.localizedMessage}" }
    }
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(tx("Backup & Restore", "ব্যাকআপ ও পুনরুদ্ধার"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { create.launch("digital-muslim-backup.json") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FileDownload, null); Spacer(Modifier.width(8.dp)); Text(tx("Export backup", "ব্যাকআপ এক্সপোর্ট করুন"))
        }
        OutlinedButton(onClick = { open.launch(arrayOf("application/json","text/json")) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Restore, null); Spacer(Modifier.width(8.dp)); Text(tx("Restore backup", "ব্যাকআপ ফিরিয়ে আনুন"))
        }
        Text("Restore replaces the supported local app preferences. Keep a separate copy of important data. Backup files are not encrypted; store them securely. Quran, Hadith and Dua content is not included.")
    }
    if (pendingRestore != null) {
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(tx("Replace local app data?", "অ্যাপের স্থানীয় তথ্য প্রতিস্থাপন করবেন?")) },
            text = { Text("This backup is valid. Restoring it will replace supported settings and records on this device. Export a backup of current data first if you may need it.") },
            confirmButton = {
                TextButton(onClick = {
                    val root = pendingRestore
                    if (root != null) {
                        listOf("appearance","prayer_tracker","tasbih","ramadan_tracker","prayer_location").forEach { name ->
                            val obj = root.optJSONObject(name) ?: return@forEach
                            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                            obj.keys().forEach { key ->
                                when (val value = obj.get(key)) {
                                    is Boolean -> editor.putBoolean(key, value)
                                    is Int -> editor.putInt(key, value)
                                    is Long -> editor.putLong(key, value)
                                    is Double -> editor.putFloat(key, value.toFloat())
                                    is String -> editor.putString(key, value)
                                }
                            }
                            editor.apply()
                        }
                        message = "Backup restored. Reopen the relevant screen to refresh its values."
                    }
                    pendingRestore = null
                }) { Text("Replace data") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun VerifiedContentInfoScreen(title: String, modifier: Modifier = Modifier) {
    val details = when(title) {
        "Quran" -> "The Quran reader is not enabled yet because a verified Arabic text and licensed Bengali/English translation dataset has not been added. No verse text is fabricated."
        "Hadith" -> "Hadith collections are not enabled yet. Collection, book, chapter, numbering, edition and grading must be verified before publication."
        else -> "Duas and Adhkar are not enabled yet. Arabic wording, transliteration, meaning and source references require verification before inclusion."
    }
    Column(modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(details, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp)
        Text("This section will be enabled after the source dataset and its licensing/provenance are checked.")
    }
}
