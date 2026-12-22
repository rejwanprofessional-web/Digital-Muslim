package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuranHelpersTest {

    private val sampleSurahs = listOf(
        QuranSurah(1, "الفاتحة", "Al-Fatihah", "The Opening", 7, "Meccan", 0),
        QuranSurah(2, "البقرة", "Al-Baqarah", "The Cow", 286, "Medinan", 7),
        QuranSurah(36, "يس", "Ya-Sin", "Yaseen", 83, "Meccan", 3705),
        QuranSurah(67, "الملك", "Al-Mulk", "The Sovereignty", 30, "Meccan", 5241)
    )

    @Test
    fun filterSurahs_blankReturnsAll() {
        assertEquals(sampleSurahs, filterSurahs(sampleSurahs, ""))
        assertEquals(sampleSurahs, filterSurahs(sampleSurahs, "   "))
    }

    @Test
    fun filterSurahs_matchesByNumberTransliterationEnglishAndArabic() {
        assertEquals(listOf(sampleSurahs[2]), filterSurahs(sampleSurahs, "36"))
        assertEquals(listOf(sampleSurahs[1]), filterSurahs(sampleSurahs, "baqarah"))
        assertEquals(listOf(sampleSurahs[3]), filterSurahs(sampleSurahs, "sovereignty"))
        assertEquals(listOf(sampleSurahs[0]), filterSurahs(sampleSurahs, "الفاتحة"))
    }

    @Test
    fun chunkVersesForNazra_preservesAllVersesInOrder() {
        val verses = (1..12).map { ayah -> QuranVerse(2, ayah, "u$ayah", "i$ayah") }
        val chunks = chunkVersesForNazra(verses, chunkSize = 5)
        assertEquals(3, chunks.size)
        assertEquals(listOf(5, 5, 2), chunks.map { it.size })
        assertEquals(verses, chunks.flatten())
    }

    @Test
    fun chunkVersesForNazra_handlesEmptyAndNonPositiveChunkSize() {
        assertEquals(emptyList<List<QuranVerse>>(), chunkVersesForNazra(emptyList(), 5))
        val verses = (1..3).map { ayah -> QuranVerse(1, ayah, "u$ayah", "i$ayah") }
        val chunks = chunkVersesForNazra(verses, chunkSize = 0)
        assertEquals(3, chunks.size)
        assertEquals(verses, chunks.flatten())
    }

    @Test
    fun bookmarkKey_formatsAndParsesSafely() {
        val key = formatBookmarkKey(2, 255)
        assertEquals("2:255", key)
        assertEquals(2 to 255, parseBookmarkKey(key))

        assertNull(parseBookmarkKey(""))
        assertNull(parseBookmarkKey("invalid"))
        assertNull(parseBookmarkKey("0:5"))
        assertNull(parseBookmarkKey("115:1"))
        assertNull(parseBookmarkKey("2:0"))
        assertNull(parseBookmarkKey("2:-3"))
    }
}
