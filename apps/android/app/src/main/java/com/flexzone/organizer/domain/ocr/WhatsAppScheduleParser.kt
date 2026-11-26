package com.flexzone.organizer.domain.ocr

import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime

/** What was found for the user in the shared schedule images. Every field is a suggestion. */
data class MyScheduleRow(
    val order: Int?,
    val assignment: String?,   // e.g. "N1", "SSD1", "MENTOR 1": kept as text, never interpreted
    val code: String?,         // e.g. "CA_A14", "SA_A9": shown as position, never interpreted
    val date: LocalDate?,
    val startTime: LocalTime?,  // from the "DEL x AL y → hh:mm" table, using [order]
    val yardTime: LocalTime?,   // from the code table's group time (e.g. "9:55H YARD SUR")
    val yard: String?,         // e.g. "YARD SUR"
    val place: String?,        // e.g. "EN LA OFICINA" when the hours table says so
)

/**
 * Reads the schedule images shared in the work WhatsApp group (formats seen 2026-11):
 *  - order list:  "26 NOMBRE APELLIDO APELLIDO N1" (+ date header like "21-nov")
 *  - hours table: "DEL 16 AL 28 9:20H" (optionally "… EN LA OFICINA")
 *  - code table:  "NOMBRE APELLIDO APELLIDO CA_A14" with a group cell "9:55H" / "YARD SUR"
 * Text must come in reading order (one OCR row per line). The user's row is found by
 * their configured name; nothing is guessed when the name is not found.
 */
object WhatsAppScheduleParser {

    private val months = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val dateHeader = Regex("""\b(\d{1,2})[-/ ]([a-zñ]{3})\b""")
    private val hoursRow = Regex("""del\s+(\d{1,3})\s+al\s+(\d{1,3})\s+(\d{1,2})[:.](\d{2})\s*h?\s*(.*)$""")
    private val code = Regex("""\b([a-z]{2}_[a-z]\d{1,3})\b""")
    private val time = Regex("""\b(\d{1,2})[:.](\d{2})\s*h?\b""")
    private val yard = Regex("""\byard\s+(norte|sur)\b""")
    private val assignmentTail = Regex("""\s((?:mentor|sup|supm|supsd)\s*\d*|ssd\d|st\d|n\d|ra|lb|pet|sup)$""")

    fun parse(text: String, myName: String, reference: LocalDate): MyScheduleRow? {
        val name = normalize(myName)
        if (name.split(' ').size < 2) return null
        val lines = text.lines().map { normalize(it) }.filter { it.isNotBlank() }

        val myRows = lines.withIndex().filter { (_, l) -> matchesName(l, name) }
        if (myRows.isEmpty()) return null

        val order = myRows.firstNotNullOfOrNull { (_, l) -> Regex("""^(\d{1,3})\s""").find(l)?.groupValues?.get(1)?.toInt() }
        val assignment = myRows.firstNotNullOfOrNull { (_, l) -> assignmentTail.find(l.substringAfter(lastNameToken(name)))?.groupValues?.get(1) }
        val codeHit = myRows.firstNotNullOfOrNull { (i, l) -> code.find(l)?.let { i to it.groupValues[1] } }

        var start: LocalTime? = null
        var place: String? = null
        if (order != null) {
            for (l in lines) {
                val m = hoursRow.find(l) ?: continue
                val (from, to, h, min, rest) = m.destructured
                if (order in from.toInt()..to.toInt()) {
                    start = timeOf(h, min)
                    place = rest.trim().ifEmpty { null }
                }
            }
        }

        // The code table's time/yard sit in a merged cell: take the closest ones to the user's row.
        var yardTime: LocalTime? = null
        var yardName: String? = null
        if (codeHit != null) {
            val rowIdx = codeHit.first
            yardTime = lines.withIndex()
                // The merged cell often shares an OCR row with another person's code, so rows with codes still count.
                .filter { (_, l) -> time.containsMatchIn(l) && !hoursRow.containsMatchIn(l) }
                .minByOrNull { kotlin.math.abs(it.index - rowIdx) }
                ?.let { time.find(it.value)!!.destructured.let { (h, m) -> timeOf(h, m) } }
            yardName = lines.withIndex().filter { yard.containsMatchIn(it.value) }
                .minByOrNull { kotlin.math.abs(it.index - rowIdx) }
                ?.let { yard.find(it.value)!!.value.uppercase() }
        }

        val date = lines.firstNotNullOfOrNull { l ->
            dateHeader.findAll(l).firstNotNullOfOrNull { m ->
                val month = months.indexOf(m.groupValues[2]) + 1
                if (month == 0) null else try {
                    LocalDate.of(reference.year, month, m.groupValues[1].toInt()).let { if (it.isBefore(reference.minusMonths(6))) it.plusYears(1) else it }
                } catch (_: DateTimeException) { null }
            }
        }

        return MyScheduleRow(order, assignment?.uppercase(), codeHit?.second?.uppercase(), date, start, yardTime, yardName, place?.uppercase())
    }

    /** Lower-case, no accents, single spaces (OCR and Excel disagree on "Ñ", "Á"…). */
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "").lowercase().replace(Regex("""\s+"""), " ").trim()

    /** All tokens of the configured name must appear in the row (order-independent, OCR-tolerant). */
    private fun matchesName(line: String, name: String): Boolean {
        val words = line.split(' ').toSet()
        return name.split(' ').all { it in words }
    }

    private fun lastNameToken(name: String) = name.split(' ').last()

    private fun timeOf(h: String, m: String): LocalTime? = try { LocalTime.of(h.toInt(), m.toInt()) } catch (_: DateTimeException) { null }
}
