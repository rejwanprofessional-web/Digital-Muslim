package com.digitalmuslim.app

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

/**
 * Segments Arabic Quranic verses, quotations, and religious expressions inside Tafsir text
 * so they always render with the licensed DigitalKhatt IndoPak font while preserving
 * Jameel Noori Nastaleeq (Urdu), Kalpurush (Bengali), and default English prose fonts.
 *
 * Never modifies the underlying Tafsir meaning or Quranic orthography.
 */
internal object TafsirTypographySegmenter {

    internal data class Segment(val start: Int, val end: Int)

    private val URDU_EXCLUSIVE_CHARS = setOf(
        '\u0679', // ٹ
        '\u0688', // ڈ
        '\u0691', // ڑ
        '\u06BA', // ں
        '\u06BE', // ھ
        '\u06D2', // ے
        '\u06D3', // ۓ
        '\u06C1', // ہ
        '\u06C2', // ۂ
        '\u06A9', // ک
        '\u06AF', // گ
        '\u067E', // پ
        '\u0686', // چ
        '\u0698'  // ژ
    )

    private fun isArabicDiacritic(c: Char): Boolean =
        c in '\u064B'..'\u065F' || c == '\u0670' || c == '\u0671' || c in '\u06D6'..'\u06ED'

    private fun isArabicScriptChar(c: Char): Boolean =
        c in '\u0600'..'\u06FF' ||
            c in '\u0750'..'\u077F' ||
            c in '\u08A0'..'\u08FF' ||
            c in '\uFB50'..'\uFDFF' ||
            c in '\uFE70'..'\uFEFF' ||
            c == '\uFD3E' || c == '\uFD3F' || // ﴾ ﴿
            c == '\uFDFA' || c == '\uFDFB'    // ﷺ ﷻ

    private fun isSacredLigature(c: Char): Boolean =
        c == '\uFDFA' || c == '\uFDFB' || c == '\uFD3E' || c == '\uFD3F'

    private fun isArabicQuoteDelimiter(c: Char): Boolean =
        c == '\u060C' || c == '\u061B' || c == '\u061F' || c == '\u06D4' || c == ' ' || c == '\u00A0'

    // For English & Bengali Tafsir: any contiguous Arabic script run (including internal spaces/punctuation/verses)
    private val LATIN_BENGALI_ARABIC_RUN = Regex(
        """[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF\uFD3E\uFD3F]+(?:[\s\u00A0,.;:!?()\-]*[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF\uFD3E\uFD3F]+)*"""
    )

    // For Urdu Tafsir: ornate Quranic quotes ﴿...﴾, sacred expressions, and diacritized Arabic runs
    private val ORNATE_VERSE_REGEX = Regex("""\uFD3F[^\uFD3E\uFD3F]+\uFD3E|\uFD3E[^\uFD3E\uFD3F]+\uFD3F""")
    private val SACRED_EXPRESSION_REGEX = Regex(
        """[\uFDFA\uFDFB]+|صلى الله عليه وسلم|رضي الله عنه[ما]?|رضي الله عنهم|رحمه الله|رحمهم الله|عليه السلام|عليها السلام|عليهم السلام|سبحانه وتعالى|جل جلاله|عز وجل"""
    )
    // Diacritized Arabic words/clauses without Urdu-exclusive letters
    private val DIACRITIZED_WORD_RUN = Regex(
        """(?:[^\s«»﴿﴾()"'.,;:!?]*[\u064B-\u065F\u0670\u0671\u06D6-\u06ED][^\s«»﴿﴾()"'.,;:!?]*)(?:[\s\u00A0]+[^\s«»﴿﴾()"'.,;:!?]*[\u064B-\u065F\u0670\u0671\u06D6-\u06ED][^\s«»﴿﴾()"'.,;:!?]*)*"""
    )

    internal fun findArabicSegments(text: String, isUrdu: Boolean): List<Segment> {
        if (text.isEmpty()) return emptyList()
        if (!isUrdu) {
            return LATIN_BENGALI_ARABIC_RUN.findAll(text)
                .map { Segment(it.range.first, it.range.last + 1) }
                .filter { seg -> text.substring(seg.start, seg.end).any { isArabicScriptChar(it) } }
                .toList()
        }

        val candidates = mutableListOf<Segment>()
        ORNATE_VERSE_REGEX.findAll(text).forEach {
            candidates.add(Segment(it.range.first, it.range.last + 1))
        }
        SACRED_EXPRESSION_REGEX.findAll(text).forEach {
            candidates.add(Segment(it.range.first, it.range.last + 1))
        }
        DIACRITIZED_WORD_RUN.findAll(text).forEach { m ->
            val slice = m.value
            if (slice.none { it in URDU_EXCLUSIVE_CHARS } && slice.any { isArabicDiacritic(it) || isSacredLigature(it) }) {
                candidates.add(Segment(m.range.first, m.range.last + 1))
            }
        }
        if (candidates.isEmpty()) return emptyList()

        // Merge overlapping/adjacent ranges cleanly
        val sorted = candidates.sortedWith(compareBy({ it.start }, { it.end }))
        val merged = mutableListOf<Segment>()
        for (seg in sorted) {
            if (merged.isEmpty() || seg.start > merged.last().end) {
                merged.add(seg)
            } else {
                val prev = merged.removeAt(merged.lastIndex)
                merged.add(Segment(prev.start, maxOf(prev.end, seg.end)))
            }
        }
        return merged
    }

    fun buildAnnotated(
        rawText: String,
        language: TafsirLanguage,
        indopakFont: FontFamily,
        arabicSizeSp: Float
    ): AnnotatedString {
        val isUrdu = language == TafsirLanguage.URDU
        val segments = findArabicSegments(rawText, isUrdu)
        if (!isUrdu && segments.isEmpty()) {
            return AnnotatedString(rawText)
        }
        if (isUrdu && segments.isEmpty()) {
            return AnnotatedString(stripUrduKashida(rawText))
        }
        return buildAnnotatedString {
            var cursor = 0
            for (seg in segments) {
                if (seg.start > cursor) {
                    val prose = rawText.substring(cursor, seg.start)
                    append(if (isUrdu) stripUrduKashida(prose) else prose)
                }
                val arabicSlice = rawText.substring(seg.start, seg.end)
                val startIdx = length
                append(arabicSlice)
                addStyle(
                    style = SpanStyle(
                        fontFamily = indopakFont,
                        fontSize = arabicSizeSp.sp,
                        letterSpacing = 0.sp
                    ),
                    start = startIdx,
                    end = length
                )
                cursor = seg.end
            }
            if (cursor < rawText.length) {
                val tail = rawText.substring(cursor)
                append(if (isUrdu) stripUrduKashida(tail) else tail)
            }
        }
    }
}
