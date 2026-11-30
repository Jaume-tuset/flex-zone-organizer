package com.flexzone.organizer.domain.ocr

import com.flexzone.organizer.domain.model.shopWords

/** One stop proposed from OCR text. The user reviews every field before saving. */
data class StopSuggestion(
    val address: String,
    val bagCodes: String?,
    val packageCount: Int?,
    val massDelivery: Boolean,
    val urgent: Boolean,
    val needsPassword: Boolean,
    val hub: Boolean = false,
    val businessHours: Boolean = false,
    val instruction: String? = null,
    val recipient: String? = null,
)

/**
 * Parses OCR text of an itinerary screenshot (one stop per "# <bag codes>" line, as in
 * the user's screenshots). Extracts street (+ city), recipient, bag codes, package count
 * and notices: HUB, entrega masiva, urgente, local con horario, contraseña, and
 * instructions such as "Entregar en panadería". Addresses truncated with "…" on screen
 * stay truncated; the user completes them. "Urgente" is only set if the word appears:
 * the delivery app shows urgency with an icon that OCR cannot read, so it is mostly manual.
 * shortcut: stops without a "#" line are not detected, add a fallback if loose parcels lack codes.
 */
object ItineraryTextParser {

    // The map-pin number ("2") often lands on the same OCR row as "# A52-3Z": allow a short prefix.
    private val bagLine = Regex("""^(?:\S{1,3}\s+)?#\s*(.+)$""")
    private val packages = Regex("""(\d+)\s+paquetes?""", RegexOption.IGNORE_CASE)
    // Lines that are UI labels, never part of an address.
    private val noise = Regex(
        """^(entrega|en mano|parada actual:?|ubicaciones.*|taquilla|vuelve a intentarlo.*|lista de itinerarios|""" +
            """tienes \d+ paradas nuevas|buscar a través.*|\d+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val instructionLine = Regex("""^(entregar|dejar)\s+(en|a|al|con)\b.*""", RegexOption.IGNORE_CASE)
    private val hours = Regex("""\b\d{1,2}[:.h]\d{2}\s*[-–a]\s*\d{1,2}[:.h]\d{2}\b""", RegexOption.IGNORE_CASE)
    private val hubWord = Regex("""\bhub\b""", RegexOption.IGNORE_CASE)
    // A recipient line: 2+ words, letters only (no digits/commas), e.g. "carlos lopez de ocariz".
    private val personLine = Regex("""^[\p{L}'´.\-]+(\s+[\p{L}'´.\-]+)+$""")
    private val streetWords = Regex(
        """^(calle|c/|avenida|av\.?|avda|paseo|plaza|pl\.?|camino|carrer|avinguda|ronda|gran via|travesía|pasaje)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String): List<StopSuggestion> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val starts = lines.indices.filter { bagLine.matches(lines[it]) }
        return starts.mapIndexed { n, start ->
            val end = starts.getOrNull(n + 1) ?: lines.size
            val block = lines.subList(start + 1, end)
            val body = block.takeWhile { !packages.containsMatchIn(it) && !noise.matches(it) && !isNotice(it) }
            // First line is always the street; a person-looking line is the recipient; a one-word line is the city.
            val street = body.firstOrNull().orEmpty()
            val rest = body.drop(1).take(2)
            val recipient = rest.firstOrNull { personLine.matches(it) && it.contains(' ') && !streetWords.containsMatchIn(it) }
            val city = rest.firstOrNull { it != recipient && !it.contains(' ') }
            val joined = block.joinToString(" ").lowercase()
            StopSuggestion(
                address = listOfNotNull(street.ifEmpty { null }, city).joinToString(", "),
                bagCodes = bagLine.find(lines[start])!!.groupValues[1].trim(),
                packageCount = block.firstNotNullOfOrNull { packages.find(it)?.groupValues?.get(1)?.toInt() },
                massDelivery = "entrega masiva" in joined,
                urgent = "urgente" in joined,
                needsPassword = "contraseña" in joined,
                hub = hubWord.containsMatchIn(joined),
                businessHours = shopWords.containsMatchIn(joined) || hours.containsMatchIn(joined),
                instruction = block.firstOrNull { instructionLine.matches(it) },
                recipient = recipient,
            )
        }.filter { it.address.isNotBlank() }
    }

    /** Overlapping screenshots repeat stops: keep the first occurrence of each bag-codes + address pair. */
    fun merge(pages: List<List<StopSuggestion>>): List<StopSuggestion> =
        pages.flatten().distinctBy { (it.bagCodes.orEmpty() + "|" + it.address).lowercase() }

    private fun isNotice(line: String): Boolean {
        val l = line.lowercase()
        return "entrega masiva" in l || "contraseña" in l || "entregarás" in l || "urgente" in l ||
            instructionLine.matches(line) || hubWord.containsMatchIn(l) || "horario" in l
    }
}
