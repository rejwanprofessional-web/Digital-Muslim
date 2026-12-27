package com.digitalmuslim.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

/**
 * Authoritative lifecycle state for the app's active geographic location.
 */
internal enum class DmLocationState {
    NOT_SET,
    PERMISSION_REQUIRED,
    FETCHING_LOCATION,
    LOCATION_AVAILABLE,
    LOCATION_ERROR
}

internal data class DmLocation(
    val latitude: Double,
    val longitude: Double
)

internal data class DmLocationSnapshot(
    val state: DmLocationState,
    val location: DmLocation? = null,
    val mode: String = "",          // "gps", "manual", "saved", or ""
    val label: String = "",         // optional human-readable name saved with manual/gps selection
    val updatedAtMs: Long = 0L,
    val errorMessage: String = ""
)

internal fun isValidCoordinatePair(lat: Double?, lon: Double?): Boolean =
    lat != null && lon != null && lat.isFinite() && lon.isFinite() &&
        lat in -90.0..90.0 && lon in -180.0..180.0

/**
 * Pure JVM helper for initializing [DmLocationSnapshot] from stored strings.
 * Never invents or guesses a default city on fresh install.
 */
internal fun resolveInitialLocationSnapshot(
    rawLat: String?,
    rawLon: String?,
    mode: String = "saved",
    label: String = "",
    updatedAtMs: Long = 0L
): DmLocationSnapshot {
    val lat = rawLat?.trim()?.toDoubleOrNull()
    val lon = rawLon?.trim()?.toDoubleOrNull()
    return if (isValidCoordinatePair(lat, lon)) {
        DmLocationSnapshot(
            state = DmLocationState.LOCATION_AVAILABLE,
            location = DmLocation(lat!!, lon!!),
            mode = mode.ifBlank { "saved" },
            label = label.trim(),
            updatedAtMs = updatedAtMs
        )
    } else {
        DmLocationSnapshot(state = DmLocationState.NOT_SET)
    }
}

/**
 * Single authoritative source of truth for the app's location state and coordinates.
 *
 * Values are persisted in SharedPreferences("prayer_location") so existing users keep
 * their saved coordinates with zero data loss, while fresh installs remain [DmLocationState.NOT_SET]
 * until permission + valid fix or explicit manual selection.
 */
internal object DmLocationManager {
    private const val PREFS_NAME = "prayer_location"
    private const val WEATHER_PREFS_NAME = "widget_weather"
    private const val WIDGET_CACHE_PREFS_NAME = "waqt_hud_cache"
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"
    private const val KEY_MODE = "location_mode"
    private const val KEY_LABEL = "location_label"
    private const val KEY_UPDATED_AT = "location_updated_at"

    var snapshot by mutableStateOf(DmLocationSnapshot(DmLocationState.NOT_SET))
        private set

    val currentOrNull: DmLocation?
        get() = snapshot.location

    val hasLocation: Boolean
        get() = snapshot.state == DmLocationState.LOCATION_AVAILABLE && snapshot.location != null

    val savedLabel: String
        get() = snapshot.label

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeListener: LocationListener? = null
    private var timeoutRunnable: Runnable? = null

    fun initialize(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        snapshot = resolveInitialLocationSnapshot(
            rawLat = prefs.getString(KEY_LAT, null),
            rawLon = prefs.getString(KEY_LON, null),
            mode = prefs.getString(KEY_MODE, "saved").orEmpty(),
            label = prefs.getString(KEY_LABEL, "").orEmpty(),
            updatedAtMs = prefs.getLong(KEY_UPDATED_AT, 0L)
        )
    }

    fun hasLocationPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Persists a verified coordinate pair, clears stale dependent caches when coordinates
     * change, and broadcasts synchronized updates across prayer engine, alarms, and widgets.
     */
    fun update(
        context: Context,
        latitude: Double,
        longitude: Double,
        mode: String = "manual",
        label: String = "",
        triggerSideEffects: Boolean = true
    ) {
        require(isValidCoordinatePair(latitude, longitude)) { "Invalid coordinates" }
        cancelPendingGps(context)

        val appContext = context.applicationContext
        val previous = snapshot.location
        val coordsChanged = previous == null ||
            abs(previous.latitude - latitude) > 0.0001 ||
            abs(previous.longitude - longitude) > 0.0001
        val nowMs = System.currentTimeMillis()
        val cleanLabel = label.trim()

        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAT, latitude.toString())
            .putString(KEY_LON, longitude.toString())
            .putString(KEY_MODE, mode)
            .putString(KEY_LABEL, cleanLabel)
            .putLong(KEY_UPDATED_AT, nowMs)
            .apply()

        snapshot = DmLocationSnapshot(
            state = DmLocationState.LOCATION_AVAILABLE,
            location = DmLocation(latitude, longitude),
            mode = mode,
            label = cleanLabel,
            updatedAtMs = nowMs,
            errorMessage = ""
        )

        if (coordsChanged || cleanLabel.isNotBlank()) {
            clearLocationDependentCaches(appContext)
        }

        if (triggerSideEffects) {
            PrayerTimeEngine.invalidateCache()
            PrayerNotificationScheduler.scheduleNext(appContext)
            WaqtHudWidgetProvider.requestRefresh(appContext)
        }
    }

    fun clearLocationDependentCaches(context: Context) {
        val appContext = context.applicationContext
        LocationNameCache.clear()
        appContext.getSharedPreferences(WEATHER_PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("temperature")
            .remove("weather_code")
            .remove("loc_key")
            .remove("updated_at")
            .apply()
        appContext.getSharedPreferences(WIDGET_CACHE_PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("loc_key")
            .remove("loc_name")
            .remove("weather_key")
            .remove("weather_at")
            .remove("weather_temp")
            .remove("weather_humidity")
            .apply()
    }

    fun markPermissionRequired(message: String) {
        if (snapshot.location == null) {
            snapshot = DmLocationSnapshot(
                state = DmLocationState.PERMISSION_REQUIRED,
                errorMessage = message
            )
        }
    }

    fun markLocationError(message: String) {
        if (snapshot.location == null) {
            snapshot = DmLocationSnapshot(
                state = DmLocationState.LOCATION_ERROR,
                errorMessage = message
            )
        }
    }

    fun cancelPendingGps(context: Context) {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        val listener = activeListener ?: return
        activeListener = null
        runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.removeUpdates(listener)
        }
    }

    /**
     * Requests a single fresh GPS/Network fix without continuous polling.
     * Existing saved location is preserved if a new fix fails or times out.
     */
    fun fetchCurrentLocation(
        context: Context,
        language: String,
        onStatus: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        if (!hasLocationPermission(appContext)) {
            val msg = when (language) {
                "bn" -> "লোকেশন অনুমতি দেওয়া হয়নি। নিজে জায়গার নাম লিখে খুঁজুন।"
                "ur" -> "مقام کی اجازت نہیں دی گئی۔ براہِ کرم دستی طور پر جگہ تلاش کریں۔"
                else -> "Location permission denied. Use manual search instead."
            }
            markPermissionRequired(msg)
            onStatus(msg)
            return
        }

        val manager = runCatching {
            appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        }.getOrNull()
        if (manager == null) {
            val msg = when (language) {
                "bn" -> "লোকেশন সার্ভিস পাওয়া যায়নি।"
                "ur" -> "لوکیشن سروس دستیاب نہیں ہے۔"
                else -> "Location service unavailable."
            }
            markLocationError(msg)
            onStatus(msg)
            return
        }

        val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        val enabledProviders = providers.filter {
            it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER
        }
        if (enabledProviders.isEmpty()) {
            val msg = when (language) {
                "bn" -> "ডিভাইসের Location বন্ধ আছে। এটি চালু করুন অথবা নিজে জায়গা খুঁজুন।"
                "ur" -> "ڈیوائس کی لوکیشن بند ہے۔ اسے آن کریں یا دستی طور پر جگہ تلاش کریں۔"
                else -> "Location services are turned off. Enable GPS or search manually."
            }
            markLocationError(msg)
            onStatus(msg)
            return
        }

        cancelPendingGps(appContext)
        if (snapshot.location == null) {
            snapshot = DmLocationSnapshot(state = DmLocationState.FETCHING_LOCATION)
        }
        onStatus(
            when (language) {
                "bn" -> "আপনার বর্তমান অবস্থান খোঁজা হচ্ছে…"
                "ur" -> "آپ کا موجودہ مقام تلاش کیا جا رہا ہے…"
                else -> "Fetching your current location…"
            }
        )

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                update(appContext, location.latitude, location.longitude, mode = "gps", label = "")
                onStatus(
                    when (language) {
                        "bn" -> "বর্তমান অবস্থান আপডেট হয়েছে।"
                        "ur" -> "موجودہ مقام اپ ڈیٹ ہو گیا ہے۔"
                        else -> "Current location updated."
                    }
                )
            }

            @Deprecated("Deprecated by Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        activeListener = listener

        val preferredProvider = when {
            enabledProviders.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> enabledProviders.first()
        }

        var requested = false
        try {
            @Suppress("DEPRECATION")
            manager.requestSingleUpdate(preferredProvider, listener, Looper.getMainLooper())
            requested = true
            // Also ask GPS if network was selected so we get a sharper fix when outdoors
            if (preferredProvider == LocationManager.NETWORK_PROVIDER &&
                enabledProviders.contains(LocationManager.GPS_PROVIDER)
            ) {
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(LocationManager.GPS_PROVIDER, listener, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            cancelPendingGps(appContext)
            val msg = when (language) {
                "bn" -> "লোকেশন অনুমতি প্রয়োজন।"
                "ur" -> "مقام کی اجازت درکار ہے۔"
                else -> "Location permission is required."
            }
            markPermissionRequired(msg)
            onStatus(msg)
            return
        } catch (_: Exception) {
            requested = false
        }

        if (!requested) {
            val last = enabledProviders.mapNotNull { provider ->
                try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
            }.maxByOrNull { it.time }
            if (last != null) {
                update(appContext, last.latitude, last.longitude, mode = "gps", label = "")
                onStatus(
                    when (language) {
                        "bn" -> "বর্তমান অবস্থান আপডেট হয়েছে।"
                        "ur" -> "موجودہ مقام اپ ڈیٹ ہو گیا ہے۔"
                        else -> "Current location updated."
                    }
                )
            } else {
                val msg = when (language) {
                    "bn" -> "অবস্থান পাওয়া যায়নি। আবার চেষ্টা করুন অথবা জায়গা খুঁজুন।"
                    "ur" -> "مقام حاصل نہیں ہو سکا۔ دوبارہ کوشش کریں یا دستی طور پر تلاش کریں۔"
                    else -> "Could not obtain a location fix. Retry or search manually."
                }
                markLocationError(msg)
                onStatus(msg)
            }
            return
        }

        val timeout = Runnable {
            if (activeListener !== listener) return@Runnable
            cancelPendingGps(appContext)
            val fallback = enabledProviders.mapNotNull { provider ->
                try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
            }.maxByOrNull { it.time }
            if (fallback != null && (System.currentTimeMillis() - fallback.time) <= 24L * 3_600_000L) {
                update(appContext, fallback.latitude, fallback.longitude, mode = "gps", label = "")
                onStatus(
                    when (language) {
                        "bn" -> "সর্বশেষ সংরক্ষিত ডিভাইস অবস্থান ব্যবহার করা হয়েছে।"
                        "ur" -> "آخری دستیاب ڈیوائس مقام استعمال کیا گیا ہے۔"
                        else -> "Updated using last available device location."
                    }
                )
            } else {
                val msg = when (language) {
                    "bn" -> "অবস্থান পাওয়া যায়নি। খোলা জায়গায় চেষ্টা করুন অথবা নিজে জায়গা খুঁজুন।"
                    "ur" -> "مقام حاصل نہیں ہو سکا۔ دوبارہ کوشش کریں یا شہر کا نام تلاش کریں۔"
                    else -> "Location fix timed out. Retry or search for your city."
                }
                markLocationError(msg)
                onStatus(msg)
            }
        }
        timeoutRunnable = timeout
        mainHandler.postDelayed(timeout, 12_000L)
    }

    /**
     * Searches places via Android Geocoder first, falling back to the free keyless
     * Open-Meteo Geocoding API if Geocoder is unavailable or returns no matches.
     */
    fun searchPlaces(context: Context, query: String, language: String): List<Pair<String, DmLocation>> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val locale = when (language) {
            "bn" -> Locale("bn", "IN")
            "ur" -> Locale("ur", "PK")
            else -> Locale.ENGLISH
        }
        val geocoderMatches = runCatching {
            val geocoder = Geocoder(context, locale)
            @Suppress("DEPRECATION")
            geocoder.getFromLocationName(clean, 6)?.mapNotNull { address ->
                val lat = address.latitude
                val lon = address.longitude
                if (!isValidCoordinatePair(lat, lon)) return@mapNotNull null
                val name = listOfNotNull(
                    address.locality,
                    address.subAdminArea,
                    address.adminArea,
                    address.countryName
                ).distinct().joinToString(", ").ifBlank { address.getAddressLine(0) ?: clean }
                name to DmLocation(lat, lon)
            }.orEmpty()
        }.getOrDefault(emptyList())
        if (geocoderMatches.isNotEmpty()) return geocoderMatches

        // Public API fallback (Open-Meteo Geocoding API — free, no API key)
        val langParam = if (language == "bn" || language == "ur") language else "en"
        return runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = URL("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=$langParam&format=json")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "DigitalMuslim/1.2.7")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val results = json.optJSONArray("results") ?: return@runCatching emptyList()
                val list = mutableListOf<Pair<String, DmLocation>>()
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val lat = obj.optDouble("latitude", Double.NaN)
                    val lon = obj.optDouble("longitude", Double.NaN)
                    if (!isValidCoordinatePair(lat, lon)) continue
                    val name = listOfNotNull(
                        obj.optString("name").takeIf { it.isNotBlank() },
                        obj.optString("admin1").takeIf { it.isNotBlank() },
                        obj.optString("country").takeIf { it.isNotBlank() }
                    ).distinct().joinToString(", ")
                    if (name.isNotBlank()) list.add(name to DmLocation(lat, lon))
                }
                list
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Clean, reusable location-required prompt card shown whenever no valid location is set.
 * Never displays fabricated prayer times, weather, or guessed cities.
 */
@Composable
internal fun DmLocationNotSetCard(
    modifier: Modifier = Modifier,
    title: String = tx3("Location not set", "অবস্থান নির্ধারিত হয়নি", "مقام منتخب نہیں کیا گیا"),
    subtitle: String = tx3(
        "Enable location or search for your city to calculate accurate prayer times, sunrise, sunset, Zawal, Qibla, and weather.",
        "সঠিক নামাজের সময়, সূর্যোদয়, সূর্যাস্ত, জাওয়াল, কিবলা ও আবহাওয়া জানতে অবস্থান চালু করুন অথবা শহরের নাম খুঁজুন।",
        "درست اوقاتِ نماز، طلوع و غروبِ آفتاب، زوال، قبلہ اور موسم جاننے کے لیے لوکیشن آن کریں یا اپنا شہر تلاش کریں۔"
    )
) {
    val context = LocalContext.current
    val lang = LocalDmLanguage.current
    val snap = DmLocationManager.snapshot
    var statusMessage by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            DmLocationManager.fetchCurrentLocation(context, lang) { statusMessage = it }
        } else {
            val msg = when (lang) {
                "bn" -> "লোকেশন অনুমতি দেওয়া হয়নি। নিচের বোতামে শহরের নাম লিখে খুঁজুন।"
                "ur" -> "مقام کی اجازت نہیں دی گئی۔ نیچے شہر کا نام تلاش کریں۔"
                else -> "Location permission denied. Search for your city manually."
            }
            DmLocationManager.markPermissionRequired(msg)
            statusMessage = msg
        }
    }

    val effectiveSubtitle = when {
        snap.state == DmLocationState.FETCHING_LOCATION -> tx3(
            "Fetching your current location…",
            "আপনার বর্তমান অবস্থান খোঁজা হচ্ছে…",
            "آپ کا موجودہ مقام تلاش کیا جا رہا ہے…"
        )
        snap.errorMessage.isNotBlank() -> snap.errorMessage
        else -> subtitle
    }

    DmCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = DmColors.primary.copy(alpha = 0.30f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DmColors.primaryContainer
                ) {
                    Icon(
                        imageVector = if (snap.state == DmLocationState.LOCATION_ERROR) Icons.Outlined.LocationOff else Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = DmColors.primary,
                        modifier = Modifier.padding(10.dp).size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = DmColors.textPrimary
                    )
                    Text(
                        text = effectiveSubtitle,
                        fontSize = 12.sp,
                        color = DmColors.textSecondary,
                        lineHeight = 18.sp
                    )
                }
            }
            if (snap.state == DmLocationState.FETCHING_LOCATION) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = DmColors.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (DmLocationManager.hasLocationPermission(context)) {
                            DmLocationManager.fetchCurrentLocation(context, lang) { statusMessage = it }
                        } else {
                            permLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tx3("Enable Location", "লোকেশন চালু করুন", "لوکیشن آن کریں"),
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { searchOpen = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tx3("Search Place", "জায়গা খুঁজুন", "جگہ تلاش کریں"),
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
            if (statusMessage.isNotBlank() && snap.state != DmLocationState.FETCHING_LOCATION) {
                Text(
                    text = statusMessage,
                    fontSize = 11.5.sp,
                    color = DmColors.primary
                )
            }
        }
    }

    if (searchOpen) {
        DmPlaceSearchDialog(
            onSelected = { name, _ ->
                searchOpen = false
                statusMessage = when (lang) {
                    "bn" -> "অবস্থান নির্বাচন: $name"
                    "ur" -> "مقام منتخب: $name"
                    else -> "Location selected: $name"
                }
            },
            onDismiss = { searchOpen = false }
        )
    }
}

@Composable
internal fun DmPlaceSearchDialog(
    onSelected: (String, DmLocation) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalDmLanguage.current
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var matches by remember { mutableStateOf(emptyList<Pair<String, DmLocation>>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tx3("Choose a location", "অবস্থান নির্বাচন করুন", "مقام منتخب کریں")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(tx3("City, town or area", "শহর, থানা বা এলাকার নাম", "شہر یا علاقے کا نام")) },
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (query.isBlank()) return@Button
                        searching = true
                        matches = emptyList()
                        message = ""
                        Thread {
                            val found = DmLocationManager.searchPlaces(context, query, lang)
                            Handler(Looper.getMainLooper()).post {
                                matches = found
                                searching = false
                                if (found.isEmpty()) {
                                    message = when (lang) {
                                        "bn" -> "কোনও ফল পাওয়া যায়নি। বানান ঠিক করে বা কাছের শহরের নাম দিয়ে চেষ্টা করুন।"
                                        "ur" -> "کوئی نتیجہ نہیں ملا۔ ہجے درست کریں یا قریبی شہر کا نام لکھیں۔"
                                        else -> "No results. Check spelling or try a nearby city."
                                    }
                                }
                            }
                        }.start()
                    },
                    enabled = !searching && query.isNotBlank()
                ) {
                    Text(
                        if (searching) tx3("Searching…", "খোঁজা হচ্ছে…", "تلاش جاری ہے…")
                        else tx3("Search", "খুঁজুন", "تلاش کریں")
                    )
                }
                matches.forEach { (name, location) ->
                    TextButton(
                        onClick = {
                            DmLocationManager.update(
                                context = context,
                                latitude = location.latitude,
                                longitude = location.longitude,
                                mode = "manual",
                                label = name
                            )
                            onSelected(name, location)
                        }
                    ) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(name, color = DmColors.textPrimary)
                            Text(
                                "%.4f, %.4f".format(Locale.US, location.latitude, location.longitude),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (message.isNotBlank()) Text(message, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tx3("Close", "বন্ধ করুন", "بند کریں"))
            }
        }
    )
}
