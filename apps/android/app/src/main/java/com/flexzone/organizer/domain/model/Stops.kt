package com.flexzone.organizer.domain.model

import java.time.LocalDate

/**
 * A delivery stop the user copied (via screenshot OCR or by hand) from their delivery app.
 * Only the three notices the user asked for are modelled: mass delivery, urgent, password.
 */
data class DeliveryStop(
    val id: String,
    val workDate: LocalDate,
    val sequence: Int,
    val address: String,
    val bagCodes: String?,
    val packageCount: Int?,
    val massDelivery: Boolean,
    val urgent: Boolean,
    val needsPassword: Boolean,
    val status: StopStatus = StopStatus.PENDING,
    val hub: Boolean = false,
    val businessHours: Boolean = false,
    /** Free-text instruction such as "Entregar en panadería". */
    val instruction: String? = null,
    /** Customer name: kept on this device only and erased once the day is over. */
    val recipient: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    /** The user split this stop out of a joint group it was wrongly merged into. */
    val separate: Boolean = false,
    /** Opening hours typed by the user, e.g. "09:00-14:00". Empty when unknown. */
    val shopHours: String? = null,
)

/** Street part of an address (text before the first number), used to group stops. */
fun streetOf(address: String): String =
    address.substringBefore(',').replace(Regex("""\s*\d.*$"""), "").trim().lowercase().ifEmpty { address.lowercase() }

/** Building = street + house number ("Paseo alameda 39, C 12 4to" → "paseo alameda 39"). Falls back to the address. */
fun buildingOf(address: String): String {
    val number = Regex("""\d+""").find(address)?.value ?: return addressKey(address)
    return streetOf(address) + " " + number
}

/** Sector = a grid cell of about 1 km. shortcut: fixed grid, not Valencia's real districts; upgrade with a districts file. */
fun sectorOf(lat: Double, lng: Double): String = "${Math.floor(lat * 100).toInt()}/${Math.floor(lng * 100).toInt()}"

/** Shops whose opening hours matter: they are delivered inside their hours, before mass deliveries. */
val shopWords = Regex(
    """perfumer|peluquer|barber|panader|farmac|tienda|boutique|supermerc|mercado|estanco|cafeter|restaura|""" +
        """\bbar\b|\blocal\b|\bóptica|\boptica|zapater|lavander|quiosco|kiosko|carnicer|frutaler|pescader|florister|""" +
        """librer|tintorer|horario""",
    RegexOption.IGNORE_CASE,
)

/** True when the stop is a shop or has hours noted. */
fun needsHours(s: DeliveryStop): Boolean =
    s.businessHours || !s.shopHours.isNullOrBlank() || shopWords.containsMatchIn(listOfNotNull(s.address, s.instruction, s.recipient).joinToString(" "))

/** Set only by the user. A not-delivered stop is never rescheduled automatically. */
enum class StopStatus { PENDING, DELIVERED, NOT_DELIVERED }

/** What the user knows about an address: their own photo of the door/mailbox and notes. */
data class PlaceInfo(val addressKey: String, val photoId: String?, val notes: String?)

/** Editable rule/procedure note (e.g. DMS photo rules, steps when the customer is absent). */
data class RuleNote(val id: String, val title: String, val body: String, val position: Int)

/** Same address written with different case/spacing maps to the same place. */
fun addressKey(address: String): String = address.trim().lowercase().replace(Regex("\\s+"), " ")
