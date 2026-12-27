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
    val sectionName: String,
    val hadithNumber: Int,
    val arabicText: String,
    val bengaliText: String,
    val englishText: String,
    val urduText: String,
    val apiGrades: String,
    val sourceUrl: String,
    val dateKey: String,
    val fetchedAtMs: Long,
    val isFromCache: Boolean
)

internal sealed class DailyHadithResult {
    data object Loading : DailyHadithResult()
    data class Success(val data: DailyHadithData) : DailyHadithResult()
    data class Error(
        val messageEn: String,
        val messageBn: String,
        val messageUr: String
    ) : DailyHadithResult()
}

/**
 * Fetches one Hadith per day from the public fawazahmed0/hadith-api CDN
 * repository using Sahih al-Bukhari entries verified to exist with identical
 * hadith numbers across Arabic, Bengali, English, and Urdu.
 *
 * Integrity guarantee: displays only Arabic text, translations, collection,
 * section, number, and authenticity grades actually returned by the API.
 * Never fabricates text, references, or grading, and never mixes different
 * hadiths across languages.
 */
internal object DailyHadithRepository {
    private const val PREFS_NAME = "daily_hadith_cache"
    private const val BASE_CDN = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions"
    private const val SOURCE_ATTRIBUTION = "fawazahmed0/hadith-api (Sahih al-Bukhari)"

    // Verified 4-language (ara, ben, eng, urd) 1:1 matching Sahih al-Bukhari numbers
    // (Bukhari 40 and 41 are intentionally excluded because ben-bukhari omits them.)
    internal val VERIFIED_BUKHARI_NUMBERS = listOf(
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
        11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
        21, 22, 23, 24, 25, 26, 27, 28, 29, 30,
        31, 32, 33, 34, 35, 36, 37, 38, 39, 42
    )

    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return SimpleDateFormat("yyyyMMdd", Locale.US).format(cal.time)
    }

    fun hadithNumberForDate(nowMs: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        return VERIFIED_BUKHARI_NUMBERS[(dayOfYear - 1).coerceAtLeast(0) % VERIFIED_BUKHARI_NUMBERS.size]
    }

    fun readCached(context: Context): DailyHadithData? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arabic = prefs.getString("arabic_text", null).orEmpty()
        val bengali = prefs.getString("bengali_text", null).orEmpty()
        val english = prefs.getString("english_text", null).orEmpty()
        val urdu = prefs.getString("urdu_text", null).orEmpty()
        val collection = prefs.getString("collection_name", null).orEmpty()
        val section = prefs.getString("section_name", "").orEmpty()
        val grades = prefs.getString("api_grades", "").orEmpty()
        val number = prefs.getInt("hadith_number", 0)
        val dateKey = prefs.getString("date_key", null).orEmpty()
        val fetchedAt = prefs.getLong("fetched_at_ms", 0L)
        val sourceUrl = prefs.getString("source_url", SOURCE_ATTRIBUTION).orEmpty()
        if (number <= 0 || collection.isBlank() ||
            (arabic.isBlank() && bengali.isBlank() && english.isBlank() && urdu.isBlank())
        ) {
            return null
        }
        return DailyHadithData(
            collectionName = collection,
            sectionName = section,
            hadithNumber = number,
            arabicText = arabic,
            bengaliText = bengali,
            englishText = english,
            urduText = urdu,
            apiGrades = grades,
            sourceUrl = sourceUrl,
            dateKey = dateKey,
            fetchedAtMs = fetchedAt,
            isFromCache = true
        )
    }

    private fun saveCache(context: Context, data: DailyHadithData) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("collection_name", data.collectionName)
            .putString("section_name", data.sectionName)
            .putString("api_grades", data.apiGrades)
            .putInt("hadith_number", data.hadithNumber)
            .putString("arabic_text", data.arabicText)
            .putString("bengali_text", data.bengaliText)
            .putString("english_text", data.englishText)
            .putString("urdu_text", data.urduText)
            .putString("source_url", data.sourceUrl)
            .putString("date_key", data.dateKey)
            .putLong("fetched_at_ms", data.fetchedAtMs)
            .apply()
    }

    private fun extractGrades(entry: JSONObject): String {
        val gradesArray = entry.optJSONArray("grades") ?: return ""
        val parts = mutableListOf<String>()
        for (i in 0 until gradesArray.length()) {
            val item = gradesArray.optJSONObject(i) ?: continue
            val grade = item.optString("grade").trim()
            val name = item.optString("name").trim()
            if (grade.isNotBlank()) {
                parts += if (name.isNotBlank()) "$grade ($name)" else grade
            }
        }
        return parts.joinToString(", ")
    }

    private fun extractSection(metadata: JSONObject?): String {
        val sectionObj = metadata?.optJSONObject("section") ?: return ""
        val keys = sectionObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = sectionObj.optString(key).trim()
            if (value.isNotBlank()) return value
        }
        return ""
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
                cached.arabicText.isNotBlank() && cached.bengaliText.isNotBlank() &&
                cached.englishText.isNotBlank() && cached.urduText.isNotBlank()
            ) {
                return@withContext DailyHadithResult.Success(cached.copy(isFromCache = false))
            }

            val number = hadithNumberForDate()
            val araUrl = "$BASE_CDN/ara-bukhari/$number.json"
            val benUrl = "$BASE_CDN/ben-bukhari/$number.json"
            val engUrl = "$BASE_CDN/eng-bukhari/$number.json"
            val urdUrl = "$BASE_CDN/urd-bukhari/$number.json"

            try {
                val araJson = fetchJson(araUrl)
                val benJson = fetchJson(benUrl)
                val engJson = fetchJson(engUrl)
                val urdJson = fetchJson(urdUrl)

                val engMeta = engJson.optJSONObject("metadata")
                val araMeta = araJson.optJSONObject("metadata")
                val collection = engMeta?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: araMeta?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: "Sahih al-Bukhari"

                val section = extractSection(engMeta).ifBlank { extractSection(araMeta) }

                val araEntry = araJson.optJSONArray("hadiths")?.optJSONObject(0)
                    ?: throw IllegalStateException("Missing Arabic Hadith entry")
                val benEntry = benJson.optJSONArray("hadiths")?.optJSONObject(0)
                    ?: throw IllegalStateException("Missing Bengali Hadith entry")
                val engEntry = engJson.optJSONArray("hadiths")?.optJSONObject(0)
                    ?: throw IllegalStateException("Missing English Hadith entry")
                val urdEntry = urdJson.optJSONArray("hadiths")?.optJSONObject(0)
                    ?: throw IllegalStateException("Missing Urdu Hadith entry")

                val arabicText = araEntry.optString("text").trim()
                val bengaliText = benEntry.optString("text").trim()
                val englishText = engEntry.optString("text").trim()
                val urduText = stripUrduKashida(urdEntry.optString("text").trim())
                val verifiedNum = engEntry.optInt("hadithnumber", number)

                // Verify all 4 editions correspond to the exact same hadith number
                if (araEntry.optInt("hadithnumber", verifiedNum) != verifiedNum ||
                    benEntry.optInt("hadithnumber", verifiedNum) != verifiedNum ||
                    urdEntry.optInt("hadithnumber", verifiedNum) != verifiedNum
                ) {
                    throw IllegalStateException("Hadith numbering mismatch across languages")
                }

                val grades = extractGrades(engEntry)
                    .ifBlank { extractGrades(benEntry) }
                    .ifBlank { extractGrades(urdEntry) }

                if (arabicText.isBlank() || bengaliText.isBlank() ||
                    englishText.isBlank() || urduText.isBlank() || verifiedNum <= 0
                ) {
                    throw IllegalStateException("Incomplete Hadith payload")
                }

                val fresh = DailyHadithData(
                    collectionName = collection,
                    sectionName = if (section == collection) "" else section,
                    hadithNumber = verifiedNum,
                    arabicText = arabicText,
                    bengaliText = bengaliText,
                    englishText = englishText,
                    urduText = urduText,
                    apiGrades = grades,
                    sourceUrl = "$BASE_CDN/urd-bukhari/$verifiedNum.json",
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
                        messageEn = "Unable to load today's Hadith right now. Connect to the internet and tap Retry.",
                        messageBn = "আজকের হাদিস এখন লোড করা যাচ্ছে না। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।",
                        messageUr = "آج کی حدیث ابھی لوڈ نہیں ہو سکی۔ انٹرنیٹ کنکشن چیک کریں اور دوبارہ کوشش کریں۔"
                    )
                }
            }
        }
}
