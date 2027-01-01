package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class QuranTransliterationTest {

    private fun resolveAssetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate asset file $name from ${File(".").absolutePath}")
    }

    @Test
    fun bundledTransliterationCoversAll114SurahsAnd6236Ayahs() {
        val jsonText = resolveAssetFile(QuranTransliterationRepository.ASSET_NAME).readText(Charsets.UTF_8)
        val parsed = QuranTransliterationRepository.parseJson(jsonText)

        assertEquals(114, parsed.size)

        val xmlFile = resolveAssetFile("quran-data.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val suraNodes = doc.getElementsByTagName("sura")
        assertEquals(114, suraNodes.length)

        var totalAyahs = 0
        for (i in 0 until suraNodes.length) {
            val attrs = suraNodes.item(i).attributes
            val surahNum = attrs.getNamedItem("index").nodeValue.toInt()
            val expectedCount = attrs.getNamedItem("ayas").nodeValue.toInt()
            val actualMap = parsed[surahNum]
            assertTrue("Missing Surah $surahNum", actualMap != null)
            assertEquals("Ayah count mismatch in Surah $surahNum", expectedCount, actualMap!!.size)
            for (ayah in 1..expectedCount) {
                val text = actualMap[ayah]
                assertTrue("Missing or blank transliteration for $surahNum:$ayah", !text.isNullOrBlank())
            }
            totalAyahs += expectedCount
        }
        assertEquals(6236, totalAyahs)
    }

    @Test
    fun bundledTransliterationUsesScholarlyDiacriticsAndAlignsKeyAyahs() {
        val jsonText = resolveAssetFile(QuranTransliterationRepository.ASSET_NAME).readText(Charsets.UTF_8)
        val parsed = QuranTransliterationRepository.parseJson(jsonText)

        val allText = parsed.values.flatMap { it.values }.joinToString(" ")
        val requiredChars = listOf('ā', 'ī', 'ū', 'ḥ', 'ṣ', 'ḍ', 'ṭ', 'ẓ', 'ʿ', 'ʾ')
        for (ch in requiredChars) {
            assertTrue("Missing diacritic character $ch", allText.contains(ch))
        }
        val requiredDigraphs = listOf("gh", "kh", "th", "dh", "sh")
        val lower = allText.lowercase()
        for (dg in requiredDigraphs) {
            assertTrue("Missing digraph $dg", lower.contains(dg))
        }

        // Key sample verification (short, long, Basmala alignment, imalah)
        assertEquals("Bismillāhir-raḥmānir-raḥīm", parsed[1]!![1])
        assertTrue(parsed[1]!![7]!!.contains("Ṣirāṭal-ladhīna"))
        assertTrue(parsed[2]!![255]!!.contains("al-ḥayyul-qayyūm"))
        assertTrue(parsed[2]!![282]!!.length > 900)
        assertFalse("Surah 9:1 must not start with Basmala", parsed[9]!![1]!!.lowercase().startsWith("bismill"))
        assertTrue("Surah 11:41 should preserve imalah ē", parsed[11]!![41]!!.contains("majrēhā"))
        assertEquals("Qul huwallāhu aḥad", parsed[112]!![1])
        assertEquals("Minal-jinnati wan-nās", parsed[114]!![6])
    }

    @Test
    fun readingModesMigrateLegacyPreferenceCorrectly() {
        assertEquals(
            QuranReadingMode.ARABIC_TRANSLITERATION_TRANSLATION,
            QuranReadingMode.fromPrefs(null, legacyShowArabic = true)
        )
        assertEquals(
            QuranReadingMode.TRANSLATION_ONLY,
            QuranReadingMode.fromPrefs(null, legacyShowArabic = false)
        )
        assertEquals(
            QuranReadingMode.ARABIC_ONLY,
            QuranReadingMode.fromPrefs("arabic_only", legacyShowArabic = false)
        )
        assertTrue(QuranReadingMode.ARABIC_ONLY.showsArabic)
        assertFalse(QuranReadingMode.ARABIC_ONLY.showsTransliterationByMode)
        assertFalse(QuranReadingMode.ARABIC_ONLY.showsTranslation)
        assertTrue(QuranReadingMode.ARABIC_TRANSLITERATION.showsArabic)
        assertTrue(QuranReadingMode.ARABIC_TRANSLITERATION.showsTransliterationByMode)
        assertFalse(QuranReadingMode.ARABIC_TRANSLITERATION.showsTranslation)
    }

    @Test
    fun hafsAlignedIndopakArabicMapsSurah1ToMatchTransliterationAndTranslation() {
        val sampleIndopak = mapOf(
            "1:1" to "اَلْحَمْدُ لِلّٰهِ رَبِّ الْعٰلَمِيْنَۙ",
            "1:2" to "الرَّحْمٰنِ الرَّحِيْمِۙ",
            "1:3" to "مٰلِكِ يَوْمِ الدِّيْنِؕ",
            "1:4" to "اِيَّاكَ نَعْبُدُ وَاِيَّاكَ نَسْتَعِيْنُؕ",
            "1:5" to "اِهْدِنَا الصِّرَاطَ الْمُسْتَقِيْمَۙ",
            "1:6" to "صِرَاطَ الَّذِيْنَ اَنْعَمْتَ عَلَيْهِمْ",
            "1:7" to "غَيْرِ الْمَغْضُوْبِ عَلَيْهِمْ وَلَا الضَّالِّيْنَ",
            "2:1" to "الم"
        )
        val lookup: (Int, Int) -> String = { s, a -> sampleIndopak["$s:$a"].orEmpty() }

        assertEquals(INDOPAK_BASMALA, hafsAlignedIndopakArabic(1, 1, lookup))
        assertEquals(sampleIndopak["1:1"], hafsAlignedIndopakArabic(1, 2, lookup))
        assertEquals(sampleIndopak["1:2"], hafsAlignedIndopakArabic(1, 3, lookup))
        assertEquals(sampleIndopak["1:3"], hafsAlignedIndopakArabic(1, 4, lookup))
        assertEquals(sampleIndopak["1:4"], hafsAlignedIndopakArabic(1, 5, lookup))
        assertEquals(sampleIndopak["1:5"], hafsAlignedIndopakArabic(1, 6, lookup))
        assertEquals("${sampleIndopak["1:6"]} ${sampleIndopak["1:7"]}", hafsAlignedIndopakArabic(1, 7, lookup))
        // Surahs 2..114 pass through unchanged
        assertEquals("الم", hafsAlignedIndopakArabic(2, 1, lookup))
    }
}
