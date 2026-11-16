package com.flexzone.organizer.domain.model

import java.time.LocalDate
import java.time.LocalTime

/**
 * A working day confirmed by the user. Labels (yard, position) are free text:
 * the app never interprets warehouse codes such as "A17" or "N1".
 * Access codes are NOT part of this model: they arrive in Sprint 3 with
 * Keystore-backed encryption (docs/SECURITY.md).
 */
data class WorkSchedule(
    val id: String,
    val workDate: LocalDate,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val assignee: String?,
    val yardLabel: String?,
    val positionLabel: String?,
    val notes: String?,
    val sourceImageId: String?,
)

/** A preparation step. [position] defines the order (0 = first). */
data class ChecklistItem(
    val id: String,
    val title: String,
    val position: Int,
    val enabled: Boolean,
)

/** An item plus whether it has been ticked on a given day. */
data class ChecklistEntry(val item: ChecklistItem, val checked: Boolean)

/** An image received through Android's share sheet and stored privately. */
data class SharedImage(
    val id: String,
    val mimeType: String,
    val sizeBytes: Long,
    val receivedAtEpochMs: Long,
)
