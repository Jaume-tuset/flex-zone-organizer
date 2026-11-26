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
)

/** Street part of an address (text before the first number), used to group stops. */
fun streetOf(address: String): String =
    address.substringBefore(',').replace(Regex("""\s*\d.*$"""), "").trim().lowercase().ifEmpty { address.lowercase() }

/** Set only by the user. A not-delivered stop is never rescheduled automatically. */
enum class StopStatus { PENDING, DELIVERED, NOT_DELIVERED }

/** What the user knows about an address: their own photo of the door/mailbox and notes. */
data class PlaceInfo(val addressKey: String, val photoId: String?, val notes: String?)

/** Editable rule/procedure note (e.g. DMS photo rules, steps when the customer is absent). */
data class RuleNote(val id: String, val title: String, val body: String, val position: Int)

/** Same address written with different case/spacing maps to the same place. */
fun addressKey(address: String): String = address.trim().lowercase().replace(Regex("\\s+"), " ")
