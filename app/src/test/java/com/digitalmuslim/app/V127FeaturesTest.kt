package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V127FeaturesTest {

    @Test
    fun hijriRoundTripMatchesCivilHijri() {
        val sampleDates = listOf(
            Triple(2026, 12, 27),
            Triple(2026, 3, 20),
            Triple(2025, 1, 1),
            Triple(2027, 6, 15)
        )
        for ((gy, gm, gd) in sampleDates) {
            val (hy, hm, hd) = civilHijri(gy, gm, gd)
            val jd = IslamicCalendarMath.hijriToJulianDay(hy, hm, hd)
            val (rgY, rgM, rgD) = IslamicCalendarMath.julianDayToGregorian(jd)
            assertEquals("Year mismatch for $gy-$gm-$gd", gy, rgY)
            assertEquals("Month mismatch for $gy-$gm-$gd", gm, rgM)
            assertEquals("Day mismatch for $gy-$gm-$gd", gd, rgD)
        }
    }

    @Test
    fun hijriMonthsPresentInAllFourLanguages() {
        assertEquals(12, HijriDateHelper.monthsAr.size)
        assertEquals(12, HijriDateHelper.monthsEn.size)
        assertEquals(12, HijriDateHelper.monthsBn.size)
        assertEquals(12, HijriDateHelper.monthsUr.size)
    }

    @Test
    fun hijriObservancesIncludeKeyDatesAndEstimateLaylatAlQadr() {
        val obs = IslamicCalendarMath.observances
        assertTrue(obs.any { it.month == 1 && it.day == 1 })
        assertTrue(obs.any { it.month == 1 && it.day == 10 })
        assertTrue(obs.any { it.month == 3 && it.day == 12 })
        assertTrue(obs.any { it.month == 7 && it.day == 27 })
        assertTrue(obs.any { it.month == 8 && it.day == 15 })
        assertTrue(obs.any { it.month == 9 && it.day == 1 })
        assertTrue(obs.any { it.month == 9 && it.day == 27 && it.isEstimatedObservance })
        assertTrue(obs.any { it.month == 10 && it.day == 1 })
        assertTrue(obs.any { it.month == 12 && it.day == 9 })
        assertTrue(obs.any { it.month == 12 && it.day == 10 })
    }

    @Test
    fun tajweedStackParserHandlesNestedTagsAndRejectsMalformed() {
        val nested = "وَلَا تَعْتَد[o[ُوٓ[s[اْ] ۚ] إِ[g[نّ]َ"
        val parsed = TajweedDataStore.parseTaggedVerse(nested)
        assertNotNull(parsed)
        assertEquals("وَلَا تَعْتَدُوٓاْ ۚ إِنَّ", parsed!!.plainText)
        assertTrue(parsed.spans.any { it.rule == 'o' })
        assertTrue(parsed.spans.any { it.rule == 's' })
        assertTrue(parsed.spans.any { it.rule == 'g' })

        val malformed = "ٱفْتَرَ[ٮٰ]هُ"
        assertNull(TajweedDataStore.parseTaggedVerse(malformed))

        val unclosed = "[g[نّ"
        assertNull(TajweedDataStore.parseTaggedVerse(unclosed))
    }

    @Test
    fun bundledTajweedAssetParsesCleanly() {
        val asset = File("src/main/assets/quran-uthmani-tajweed.txt")
        if (!asset.exists()) return
        var parsedCount = 0
        var malformedCount = 0
        asset.forEachLine(Charsets.UTF_8) { line ->
            if (line.isNotBlank() && line.first().isDigit()) {
                val parts = line.split("|", limit = 3)
                assertEquals(3, parts.size)
                val parsed = TajweedDataStore.parseTaggedVerse(parts[2])
                if (parsed != null) parsedCount++ else malformedCount++
            }
        }
        assertEquals(6235, parsedCount)
        assertEquals(0, malformedCount)
    }

    @Test
    fun tafsirHtmlCleanerAndEditionsAreVerified() {
        val cleaned = TafsirIbnKathirRepository.cleanTafsirText("<p>First&nbsp;&amp;&nbsp;second<br/>Line two</p>")
        assertEquals("First & second\nLine two", cleaned)

        val editions = TafsirLanguage.values()
        assertEquals(3, editions.size)
        assertTrue(editions.any { it.code == "bn" && it.editionSlug == "bn-tafseer-ibn-e-kaseer" })
        assertTrue(editions.any { it.code == "en" && it.editionSlug == "en-tafisr-ibn-kathir" })
        assertTrue(editions.any { it.code == "ur" && it.editionSlug == "tafseer-ibn-e-kaseer-urdu" && it.isRtl })
    }

    @Test
    fun translationEditionsCoverAllThreeLanguagesAndTajweedCoversAll17Codes() {
        assertTrue(DmTranslationEditions.any { it.langCode == "bn" && it.id == "bn.bengali" })
        assertTrue(DmTranslationEditions.any { it.langCode == "en" && it.id == "en.sahih" })
        assertTrue(DmTranslationEditions.any { it.langCode == "ur" && it.id == "ur.taqiusmani" && it.isRtl && it.isBundledOffline })
        assertTrue(DmTranslationEditions.any { it.langCode == "ur" && it.id == "ur.jalandhry" && it.isRtl })
        assertEquals("ur.taqiusmani", defaultTranslationForLanguage("ur").id)
        assertEquals("en.sahih", defaultTranslationForLanguage("en").id)
        assertEquals("bn.bengali", defaultTranslationForLanguage("bn").id)
        assertEquals(DmTranslationEditions.size, DmTranslationEditions.map { it.id }.toSet().size)

        val expectedCodes = setOf('a', 'b', 'c', 'd', 'f', 'g', 'h', 'i', 'l', 'm', 'n', 'o', 'p', 'q', 's', 'u', 'w')
        expectedCodes.forEach { code ->
            assertNotNull("Missing Tajweed mapping for code '$code'", TajweedDataStore.categoryFor(code))
        }
    }

    @Test
    fun urduKashidaStrippingRemovesTatweelWithoutAlteringLetters() {
        val elongated = "م\u0640ج\u0640ہ\u0640ے ا\u0640ر\u0640د\u0640و پ\u0640س\u0640ن\u0640د ہ\u0640ے"
        assertEquals("مجہے اردو پسند ہے", stripUrduKashida(elongated))
        assertEquals("Plain English 123", stripUrduKashida("Plain English 123"))
    }

    @Test
    fun bundledTaqiUsmaniTranslationIsCompleteAndClean() {
        val asset = File("src/main/assets/quran-ur-taqi-usmani.txt")
        if (!asset.exists()) return
        val seenKeys = mutableSetOf<String>()
        var blankCount = 0
        var tatweelCount = 0
        asset.forEachLine(Charsets.UTF_8) { line ->
            if (line.isBlank()) return@forEachLine
            val parts = line.split("|", limit = 3)
            assertEquals(3, parts.size)
            val key = "${parts[0]}:${parts[1]}"
            assertTrue("Duplicate verse key $key", seenKeys.add(key))
            if (parts[2].isBlank()) blankCount++
            if (parts[2].contains('\u0640')) tatweelCount++
        }
        assertEquals(6236, seenKeys.size)
        assertEquals(0, blankCount)
        assertEquals(0, tatweelCount)
    }

    @Test
    fun tafsirTypographySegmenterDistinguishesArabicFromUrduProse() {
        val enSample = "Allah says: بِسْمِ اللَّهِ الرَّحْمَـٰنِ الرَّحِيمِ meaning in the name of Allah."
        val enSegs = TafsirTypographySegmenter.findArabicSegments(enSample, isUrdu = false)
        assertEquals(1, enSegs.size)
        assertTrue(enSample.substring(enSegs[0].start, enSegs[0].end).contains("بِسْمِ"))

        val urPlain = "یہ ایک سادہ اردو عبارت ہے جس میں کوئی عربی آیت نہیں ہے۔"
        assertTrue(TafsirTypographySegmenter.findArabicSegments(urPlain, isUrdu = true).isEmpty())

        val urWithVerse = "اللہ تعالیٰ فرماتا ہے ﴿الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ﴾ اور نبی ﷺ نے فرمایا۔"
        val urSegs = TafsirTypographySegmenter.findArabicSegments(urWithVerse, isUrdu = true)
        assertTrue("Expected ornate verse and sacred ligature segments", urSegs.size >= 2)
    }

    @Test
    fun locationStateInitializationNeverGuessesDefaultCity() {
        assertEquals(DmLocationState.NOT_SET, resolveInitialLocationSnapshot(null, null).state)
        assertNull(resolveInitialLocationSnapshot(null, null).location)
        assertEquals(DmLocationState.NOT_SET, resolveInitialLocationSnapshot("", "88.42").state)
        assertEquals(DmLocationState.NOT_SET, resolveInitialLocationSnapshot("999.0", "88.42").state)

        val valid = resolveInitialLocationSnapshot("22.5726", "88.3639", mode = "manual", label = "Kolkata")
        assertEquals(DmLocationState.LOCATION_AVAILABLE, valid.state)
        assertEquals("Kolkata", valid.label)
        assertEquals(22.5726, valid.location!!.latitude, 0.0001)
        assertEquals(88.3639, valid.location!!.longitude, 0.0001)
    }

    @Test
    fun dailyHadithVerifiedBukhariListExcludesMissingEntries() {
        val list = DailyHadithRepository.VERIFIED_BUKHARI_NUMBERS
        assertEquals(40, list.size)
        assertEquals(40, list.toSet().size)
        assertTrue(!list.contains(40))
        assertTrue(!list.contains(41))
        assertTrue(list.contains(1) && list.contains(42))
    }

    @Test
    fun noKasheedaFontReferenceRemainsInSources() {
        val srcDir = File("src/main")
        if (!srcDir.exists()) return
        val hits = srcDir.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .filter { it.readText(Charsets.UTF_8).contains("jameel_noori_nastaleeq_kasheeda") }
            .map { it.path }
            .toList()
        assertTrue("Found stale Kasheeda font reference: $hits", hits.isEmpty())
    }
}
