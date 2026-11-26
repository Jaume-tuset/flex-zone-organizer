package com.flexzone.organizer.domain.ocr

/** One stop proposed from OCR text. The user reviews every field before saving. */
data class StopSuggestion(
    val address: String,
    val bagCodes: String?,
    val packageCount: Int?,
    val massDelivery: Boolean,
    val urgent: Boolean,
    val needsPassword: Boolean,
)

/**
 * Parses OCR text of an itinerary screenshot (one stop per "# <bag codes>" line, as in
 * the user's screenshots). Conservative: only the address lines, bag codes, package
 * count and the three requested notices. Addresses truncated with "…" on screen stay
 * truncated; the user completes them. "Urgente" is only set if the word appears: the
 * delivery app shows urgency with an icon that OCR cannot read, so it is mostly manual.
 */
object ItineraryTextParser {

    private val bagLine = Regex("""^#\s*(.+)$""")
    private val packages = Regex("""(\d+)\s+paquetes?""", RegexOption.IGNORE_CASE)
    // Lines that are UI labels, never part of an address.
    private val noise = Regex(
        """^(entrega|en mano|parada actual:?|ubicaciones.*|taquilla|vuelve a intentarlo.*|lista de itinerarios|""" +
            """tienes \d+ paradas nuevas|buscar a través.*|\d+)$""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String): List<StopSuggestion> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val starts = lines.indices.filter { bagLine.matches(lines[it]) }
        return starts.mapIndexed { n, start ->
            val end = starts.getOrNull(n + 1) ?: lines.size
            val block = lines.subList(start + 1, end)
            val addressLines = block.takeWhile { !packages.containsMatchIn(it) && !noise.matches(it) && !isNotice(it) }.take(2)
            val joined = block.joinToString(" ").lowercase()
            StopSuggestion(
                address = addressLines.joinToString(", "),
                bagCodes = bagLine.find(lines[start])!!.groupValues[1].trim(),
                packageCount = block.firstNotNullOfOrNull { packages.find(it)?.groupValues?.get(1)?.toInt() },
                massDelivery = "entrega masiva" in joined,
                urgent = "urgente" in joined,
                needsPassword = "contraseña" in joined,
            )
        }.filter { it.address.isNotBlank() }
    }

    private fun isNotice(line: String): Boolean {
        val l = line.lowercase()
        return "entrega masiva" in l || "contraseña" in l || "entregarás" in l || "urgente" in l
    }
}
