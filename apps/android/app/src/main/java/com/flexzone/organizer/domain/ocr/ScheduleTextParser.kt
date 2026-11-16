package com.flexzone.organizer.domain.ocr

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime

/** Raw text produced by an OCR engine. Never trusted as-is. */
data class OcrText(val fullText: String)

/** Engine-independent OCR contract. The ML Kit implementation is a later step. */
interface TextRecognizer {
    /** false while no on-device engine is integrated; the UI then offers manual entry only. */
    val isAvailable: Boolean
    suspend fun recognize(imageId: String): OcrText
}

/**
 * Suggestions extracted from OCR text. Every field is optional and is shown to the
 * user for confirmation; nothing is saved automatically.
 */
data class ScheduleSuggestion(
    val date: LocalDate?,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
)

/**
 * Deterministic, conservative parser: only extracts dates and time ranges, the
 * fields with unambiguous formats. It deliberately does NOT guess yard, position,
 * person or access code, whose formats and meanings are not documented.
 */
object ScheduleTextParser {

    private val dateRegex = Regex("""\b(\d{1,2})[/.-](\d{1,2})(?:[/.-](\d{2,4}))?\b""")
    private val timeRangeRegex =
        Regex("""\b(\d{1,2})[:.h](\d{2})\s*(?:-|–|a|hasta)\s*(\d{1,2})[:.h](\d{2})\b""", RegexOption.IGNORE_CASE)
    private val timeRegex = Regex("""\b(\d{1,2})[:h](\d{2})\b""", RegexOption.IGNORE_CASE)

    fun parse(text: String, referenceDate: LocalDate): ScheduleSuggestion {
        val date = dateRegex.findAll(text).firstNotNullOfOrNull { toDate(it, referenceDate) }

        val range = timeRangeRegex.findAll(text).firstNotNullOfOrNull { m ->
            val (h1, m1, h2, m2) = m.destructured
            val start = time(h1, m1)
            val end = time(h2, m2)
            if (start != null && end != null) start to end else null
        }
        if (range != null) return ScheduleSuggestion(date, range.first, range.second)

        val times = timeRegex.findAll(text).mapNotNull { time(it.groupValues[1], it.groupValues[2]) }.toList()
        return ScheduleSuggestion(date, times.getOrNull(0), times.getOrNull(1))
    }

    private fun time(h: String, m: String): LocalTime? = try {
        LocalTime.of(h.toInt(), m.toInt())
    } catch (_: DateTimeException) {
        null
    }

    private fun toDate(m: MatchResult, reference: LocalDate): LocalDate? {
        val day = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        val yearRaw = m.groupValues[3]
        val year = when {
            yearRaw.isEmpty() -> reference.year
            yearRaw.length == 2 -> 2000 + yearRaw.toInt()
            yearRaw.length == 4 -> yearRaw.toInt()
            else -> return null
        }
        return try {
            val d = LocalDate.of(year, month, day)
            // Without an explicit year, a date far in the past most likely means next year.
            if (yearRaw.isEmpty() && d.isBefore(reference.minusMonths(6))) d.plusYears(1) else d
        } catch (_: DateTimeException) {
            null
        }
    }
}
