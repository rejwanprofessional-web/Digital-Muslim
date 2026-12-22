package com.digitalmuslim.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal data class DailyHadithData(
    val collectionName: String,
    val hadithNumber: Int,
    val arabicText: String,
    val bengaliText: String,
    val englishText: String,
    val sourceUrl: String,
    val dateKey: String,
    val fetchedAtMs: Long,
    val isFromCache: Boolean
)

internal sealed class DailyHadithResult {
    data object Loading : DailyHadithResult()
    data class Success(val data: DailyHadithData) : DailyHadithResult()
    data class Error(val messageEn: String, val messageBn: String) : DailyHadithResult()
}

/**
 * Fetches one verified Hadith per day from the public fawazahmed0/hadith-api
 * CDN repository (Forty Hadith of an-Nawawi, numbers 1..42).
 *
 * Integrity guarantee: never fabricates Arabic wording, translations,
 * collection names, Hadith numbers, or authenticity grades. Caches the last
 * successfully verified entry locally for offline access.
 */
internal object DailyHadithRepository {
    private const val PREFS_NAME = "daily_hadith_cache"
    private const val TOTAL_NAWAWI_HADITHS = 42
    private const val BASE_CDN = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions"
    private const val SOURCE_ATTRIBUTION = "fawazahmed0/hadith-api (an-Nawawi)"

    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return SimpleDateFormat("yyyyMMdd", Locale.US).format(cal.time)
    }

    fun hadithNumberForDate(nowMs: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        return ((dayOfYear - 1) % TOTAL_NAWAWI_HADITHS) + 1
    }

    fun readCached(context: Context): DailyHadithData? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arabic = prefs.getString("arabic_text", null).orEmpty()
        val bengali = prefs.getString("bengali_text", null).orEmpty()
        val english = prefs.getString("english_text", null).orEmpty()
        val collection = prefs.getString("collection_name", null).orEmpty()
        val number = prefs.getInt("hadith_number", 0)
        val dateKey = prefs.getString("date_key", null).orEmpty()
        val fetchedAt = prefs.getLong("fetched_at_ms", 0L)
        val sourceUrl = prefs.getString("source_url", SOURCE_ATTRIBUTION).orEmpty()
        if (number <= 0 || collection.isBlank() || (arabic.isBlank() && bengali.isBlank() && english.isBlank())) {
            return null
        }
        return DailyHadithData(
            collectionName = collection,
            hadithNumber = number,
            arabicText = arabic,
            bengaliText = bengali,
            englishText = english,
            sourceUrl = sourceUrl,
            dateKey = dateKey,
            fetchedAtMs = fetchedAt,
            isFromCache = true
        )
    }

    private fun saveCache(context: Context, data: DailyHadithData) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("collection_name", data.collectionName)
            .putInt("hadith_number", data.hadithNumber)
            .putString("arabic_text", data.arabicText)
            .putString("bengali_text", data.bengaliText)
            .putString("english_text", data.englishText)
            .putString("source_url", data.sourceUrl)
            .putString("date_key", data.dateKey)
            .putLong("fetched_at_ms", data.fetchedAtMs)
            .apply()
    }

    private fun fetchJson(urlText: String): JSONObject {
        val connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 9000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun loadToday(context: Context, forceRefresh: Boolean = false): DailyHadithResult =
        withContext(Dispatchers.IO) {
            val todayKey = todayDateKey()
            val cached = readCached(context)
            if (!forceRefresh && cached != null && cached.dateKey == todayKey &&
                cached.arabicText.isNotBlank() && cached.bengaliText.isNotBlank()
            ) {
                return@withContext DailyHadithResult.Success(cached.copy(isFromCache = false))
            }

            val number = hadithNumberForDate()
            val araUrl = "$BASE_CDN/ara-nawawi/$number.json"
            val benUrl = "$BASE_CDN/ben-nawawi/$number.json"
            val engUrl = "$BASE_CDN/eng-nawawi/$number.json"

            try {
                val araJson = fetchJson(araUrl)
                val benJson = fetchJson(benUrl)
                val engJson = runCatching { fetchJson(engUrl) }.getOrNull()

                val collection = benJson.optJSONObject("metadata")?.optString("name")
                    ?.takeIf { it.isNotBlank() }
                    ?: araJson.optJSONObject("metadata")?.optString("name")
                        ?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Missing collection metadata")

                val araEntry = araJson.optJSONArray("hadiths")?.optJSONObject(0)
                    ?: throw IllegalStateException("Missing Arabic Hadith entry")
                val benEntry = benJson.optJSONArray("hadiths")?.optJSONObject(0)
                    ?: throw IllegalStateException("Missing Bengali Hadith entry")
                val engEntry = engJson?.optJSONArray("hadiths")?.optJSONObject(0)

                val arabicText = araEntry.optString("text").trim()
                val bengaliText = benEntry.optString("text").trim()
                val englishText = engEntry?.optString("text").orEmpty().trim()
                val verifiedNum = benEntry.optInt("hadithnumber", number)

                if (arabicText.isBlank() || bengaliText.isBlank() || verifiedNum <= 0) {
                    throw IllegalStateException("Incomplete Hadith payload")
                }

                val fresh = DailyHadithData(
                    collectionName = collection,
                    hadithNumber = verifiedNum,
                    arabicText = arabicText,
                    bengaliText = bengaliText,
                    englishText = englishText,
                    sourceUrl = "$BASE_CDN/ben-nawawi/$verifiedNum.json",
                    dateKey = todayKey,
                    fetchedAtMs = System.currentTimeMillis(),
                    isFromCache = false
                )
                saveCache(context, fresh)
                DailyHadithResult.Success(fresh)
            } catch (_: Exception) {
                if (cached != null) {
                    DailyHadithResult.Success(cached.copy(isFromCache = true))
                } else {
                    DailyHadithResult.Error(
                        messageEn = "Unable to load today's verified Hadith right now. Connect to the internet and tap Retry.",
                        messageBn = "আজকের যাচাইকৃত হাদিস এখন লোড করা যাচ্ছে না। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                    )
                }
            }
        }
}
