package com.flexzone.organizer.domain.model

/** What a warehouse reference labels. The app never interprets the label itself. */
enum class ReferenceKind { YARD, POSITION, OTHER }

/** User-configurable warehouse label, e.g. "Patio Norte (A-B)". [notes] holds what the user knows about it. */
data class WarehouseReference(
    val id: String,
    val kind: ReferenceKind,
    val label: String,
    val notes: String?,
)

/** How saving a schedule treats its encrypted access code. */
sealed interface AccessCodeChange {
    data object Keep : AccessCodeChange
    data class Set(val code: String) : AccessCodeChange
    data object Clear : AccessCodeChange
}
