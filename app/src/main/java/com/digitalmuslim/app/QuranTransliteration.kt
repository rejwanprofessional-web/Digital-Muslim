package com.digitalmuslim.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Display modes supported by the Quran translation/transliteration reader.
 *
 * Keeps existing [TRANSLATION_ONLY] preference intact alongside the three
 * primary reading modes requested for diacritic-based transliteration.
 */
internal enum class QuranReadingMode(val prefValue: String) {
    ARABIC_ONLY("arabic_only"),
    ARABIC_TRANSLITERATION("arabic_transliteration"),
    ARABIC_TRANSLITERATION_TRANSLATION("arabic_transliteration_translation"),
    TRANSLATION_ONLY("translation_only");

    val showsArabic: Boolean
        get() = this != TRANSLATION_ONLY

    val showsTransliterationByMode: Boolean
        get() = this == ARABIC_TRANSLITERATION || this == ARABIC_TRANSLITERATION_TRANSLATION

    val showsTranslation: Boolean
        get() = this == ARABIC_TRANSLITERATION_TRANSLATION || this == TRANSLATION_ONLY

    companion object {
        fun fromPrefs(rawMode: String?, legacyShowArabic: Boolean): QuranReadingMode {
            entries.firstOrNull { it.prefValue == rawMode }?.let { return it }
            return if (legacyShowArabic) ARABIC_TRANSLITERATION_TRANSLATION else TRANSLATION_ONLY
        }
    }
}

/**
 * Offline repository for the bundled diacritic-based English Quran transliteration
 * dataset (`assets/quran-transliteration-en.json`, CC BY-SA 4.0, 114 Surahs / 6,236 Ayahs).
 *
 * See `assets/TRANSLITERATION_NOTICE.txt` for full attribution, license, and limitations.
 */
internal object QuranTransliterationRepository {
    internal const val ASSET_NAME = "quran-transliteration-en.json"
    internal const val SOURCE_LABEL = "risan/quran-json (CC BY-SA 4.0)"

    @Volatile
    private var allSurahsCache: Map<Int, Map<Int, String>>? = null

    /**
     * Pure-Kotlin parser for the bundled JSON array (`[{id, verses:[{id, transliteration}]}]`)
     * returning a `surah -> (ayah -> text)` map. Safe for Android and pure JVM unit tests
     * (does not depend on Android's `org.json` stubs).
     */
    internal fun parseJson(rawJson: String): Map<Int, Map<Int, String>> {
        val parser = TranslitJsonReader(rawJson)
        val bySurah = HashMap<Int, LinkedHashMap<Int, String>>(114)
        parser.skipWhitespace()
        if (!parser.consume('[')) return emptyMap()
        parser.skipWhitespace()
        if (parser.peek() == ']') return emptyMap()

        while (true) {
            parser.skipWhitespace()
            if (!parser.consume('{')) break
            var surahNum = -1
            var versesMap: LinkedHashMap<Int, String>? = null
            parser.skipWhitespace()
            if (!parser.consume('}')) {
                while (true) {
                    val key = parser.readString()
                    parser.skipWhitespace()
                    parser.consume(':')
                    parser.skipWhitespace()
                    when (key) {
                        "id" -> surahNum = parser.readInt()
                        "verses" -> versesMap = parser.readVersesArray()
                        else -> parser.skipValue()
                    }
                    parser.skipWhitespace()
                    if (parser.consume(',')) continue
                    parser.consume('}')
                    break
                }
            }
            if (surahNum in 1..114 && !versesMap.isNullOrEmpty()) {
                bySurah[surahNum] = versesMap
            }
            parser.skipWhitespace()
            if (parser.consume(',')) continue
            break
        }
        return bySurah
    }

    private class TranslitJsonReader(private val s: String) {
        private var pos = 0
        private val len = s.length

        fun peek(): Char = if (pos < len) s[pos] else '\u0000'

        fun consume(expected: Char): Boolean {
            if (pos < len && s[pos] == expected) {
                pos++
                return true
            }
            return false
        }

        fun skipWhitespace() {
            while (pos < len) {
                when (s[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }

        fun readInt(): Int {
            skipWhitespace()
            val start = pos
            if (pos < len && s[pos] == '-') pos++
            while (pos < len && s[pos] in '0'..'9') pos++
            return s.substring(start, pos).toIntOrNull() ?: -1
        }

        fun readString(): String {
            skipWhitespace()
            if (!consume('"')) return ""
            val sb = StringBuilder()
            while (pos < len) {
                val ch = s[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= len) break
                        when (val esc = s[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 <= len) {
                                    val code = s.substring(pos, pos + 4).toIntOrNull(16)
                                    if (code != null) sb.append(code.toChar())
                                    pos += 4
                                }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun readVersesArray(): LinkedHashMap<Int, String> {
            val map = LinkedHashMap<Int, String>()
            skipWhitespace()
            if (!consume('[')) {
                skipValue()
                return map
            }
            skipWhitespace()
            if (consume(']')) return map
            while (true) {
                skipWhitespace()
                if (!consume('{')) break
                var ayahNum = -1
                var text = ""
                skipWhitespace()
                if (!consume('}')) {
                    while (true) {
                        val key = readString()
                        skipWhitespace()
                        consume(':')
                        skipWhitespace()
                        when (key) {
                            "id" -> ayahNum = readInt()
                            "transliteration" -> text = readString().trim()
                            else -> skipValue()
                        }
                        skipWhitespace()
                        if (consume(',')) continue
                        consume('}')
                        break
                    }
                }
                if (ayahNum > 0 && text.isNotEmpty()) {
                    map[ayahNum] = text
                }
                skipWhitespace()
                if (consume(',')) continue
                consume(']')
                break
            }
            return map
        }

        fun skipValue() {
            skipWhitespace()
            when (peek()) {
                '"' -> readString()
                '{' -> {
                    pos++
                    skipWhitespace()
                    if (consume('}')) return
                    while (pos < len) {
                        readString()
                        skipWhitespace()
                        consume(':')
                        skipValue()
                        skipWhitespace()
                        if (consume(',')) continue
                        consume('}')
                        return
                    }
                }
                '[' -> {
                    pos++
                    skipWhitespace()
                    if (consume(']')) return
                    while (pos < len) {
                        skipValue()
                        skipWhitespace()
                        if (consume(',')) continue
                        consume(']')
                        return
                    }
                }
                else -> {
                    while (pos < len && s[pos] !in charArrayOf(',', '}', ']', ' ', '\t', '\r', '\n')) {
                        pos++
                    }
                }
            }
        }
    }

    private fun ensureLoaded(context: Context): Map<Int, Map<Int, String>> {
        allSurahsCache?.let { return it }
        return synchronized(this) {
            allSurahsCache ?: run {
                val parsed = runCatching {
                    context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { reader ->
                        parseJson(reader.readText())
                    }
                }.getOrDefault(emptyMap())
                if (parsed.isNotEmpty()) {
                    allSurahsCache = parsed
                }
                parsed
            }
        }
    }

    suspend fun loadSurah(context: Context, surah: Int): Map<Int, String> = withContext(Dispatchers.IO) {
        if (surah !in 1..114) return@withContext emptyMap()
        ensureLoaded(context)[surah].orEmpty()
    }
}
