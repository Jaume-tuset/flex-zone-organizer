package com.flexzone.organizer.data.repository

import com.flexzone.organizer.data.local.DeliveryStopEntity
import com.flexzone.organizer.data.local.PlaceInfoEntity
import com.flexzone.organizer.data.local.RuleNoteEntity
import com.flexzone.organizer.data.local.StopsDao
import com.flexzone.organizer.domain.model.DeliveryStop
import com.flexzone.organizer.domain.model.PlaceInfo
import com.flexzone.organizer.domain.model.RuleNote
import com.flexzone.organizer.domain.model.StopStatus
import com.flexzone.organizer.domain.model.addressKey
import com.flexzone.organizer.domain.ocr.StopSuggestion
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Stops, per-address memory and the rules block. Concrete class: one implementation, no interface needed. */
@Singleton
class StopsRepository @Inject constructor(
    private val dao: StopsDao,
    private val clock: Clock,
) {
    fun observeDay(date: LocalDate): Flow<List<DeliveryStop>> = dao.observeDay(date.toString()).map { l -> l.map { it.toDomain() } }

    suspend fun find(id: String): DeliveryStop? = dao.find(id)?.takeIf { it.deletedAtEpochMs == null }?.toDomain()

    /** Appends suggestions after the day's last stop, keeping their order. */
    suspend fun addAll(date: LocalDate, items: List<StopSuggestion>) {
        val start = dao.maxSequence(date.toString())
        val now = clock.millis()
        dao.upsertAll(
            items.filter { it.address.isNotBlank() }.mapIndexed { i, s ->
                DeliveryStopEntity(
                    UUID.randomUUID().toString(), date.toString(), start + i + 1, s.address.trim(), s.bagCodes?.trim()?.ifEmpty { null },
                    s.packageCount, s.massDelivery, s.urgent, s.needsPassword, 1, now, null,
                    hub = s.hub, businessHours = s.businessHours, instruction = s.instruction?.trim()?.ifEmpty { null },
                    recipient = s.recipient?.trim()?.ifEmpty { null },
                )
            },
        )
    }

    suspend fun save(stop: DeliveryStop) {
        val prev = dao.find(stop.id)
        dao.upsertAll(
            listOf(
                DeliveryStopEntity(
                    stop.id, stop.workDate.toString(), stop.sequence, stop.address.trim(), stop.bagCodes?.trim()?.ifEmpty { null },
                    stop.packageCount, stop.massDelivery, stop.urgent, stop.needsPassword,
                    (prev?.version ?: 0) + 1, clock.millis(), null, stop.status.name,
                    stop.hub, stop.businessHours, stop.instruction?.trim()?.ifEmpty { null }, stop.recipient?.trim()?.ifEmpty { null },
                    // A changed address invalidates the cached coordinates.
                    if (prev?.address == stop.address.trim()) prev.lat else null,
                    if (prev?.address == stop.address.trim()) prev.lng else null,
                    separate = stop.separate, shopHours = stop.shopHours?.trim()?.ifEmpty { null },
                ),
            ),
        )
    }

    suspend fun delete(id: String) = dao.softDelete(id, clock.millis())

    suspend fun setStatus(id: String, status: StopStatus) = dao.setStatus(id, status.name, clock.millis())

    suspend fun setLocation(id: String, lat: Double, lng: Double) = dao.setLocation(id, lat, lng)

    /** Renumbers the day's stops in the given order (1..n). */
    suspend fun applyOrder(ids: List<String>) {
        val now = clock.millis()
        ids.forEachIndexed { i, id -> dao.setSequence(id, i + 1, now) }
    }

    suspend fun purgeOldRecipients(today: LocalDate) = dao.purgeRecipientsBefore(today.toString())

    fun observePlace(address: String): Flow<PlaceInfo?> = dao.observePlace(addressKey(address)).map { it?.let { p -> PlaceInfo(p.addressKey, p.photoId, p.notes) } }

    /** Returns the photo id it replaced (so the caller can delete the old file), or null. */
    suspend fun setPlacePhoto(address: String, photoId: String): String? {
        val key = addressKey(address)
        val prev = dao.findPlace(key)
        dao.upsertPlace(PlaceInfoEntity(key, photoId, prev?.notes, clock.millis()))
        return prev?.photoId
    }

    suspend fun setPlaceNotes(address: String, notes: String) {
        val key = addressKey(address)
        val prev = dao.findPlace(key)
        dao.upsertPlace(PlaceInfoEntity(key, prev?.photoId, notes.trim().ifEmpty { null }, clock.millis()))
    }

    fun observeRules(): Flow<List<RuleNote>> = dao.observeRules().map { l -> l.map { RuleNote(it.id, it.title, it.body, it.position) } }

    suspend fun addRules(items: List<Pair<String, String>>) {
        val start = dao.ruleCount()
        val now = clock.millis()
        dao.upsertRules(
            items.filter { it.first.isNotBlank() }.mapIndexed { i, (title, body) ->
                RuleNoteEntity(UUID.randomUUID().toString(), title.trim(), body.trim(), start + i, 1, now, null)
            },
        )
    }

    suspend fun saveRule(rule: RuleNote) =
        dao.upsertRules(listOf(RuleNoteEntity(rule.id, rule.title.trim(), rule.body.trim(), rule.position, 1, clock.millis(), null)))

    suspend fun deleteRule(id: String) = dao.softDeleteRule(id, clock.millis())
}

private fun DeliveryStopEntity.toDomain() = DeliveryStop(
    id, LocalDate.parse(workDate), sequence, address, bagCodes, packageCount, massDelivery, urgent, needsPassword,
    StopStatus.valueOf(status), hub, businessHours, instruction, recipient, lat, lng, separate, shopHours,
)
