package com.flexzone.organizer.domain.route

import com.flexzone.organizer.domain.model.DeliveryStop
import com.flexzone.organizer.domain.model.StopStatus
import com.flexzone.organizer.domain.model.buildingOf
import com.flexzone.organizer.domain.model.needsHours
import com.flexzone.organizer.domain.model.sectorOf
import com.flexzone.organizer.domain.model.streetOf
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Free, approximate "park and walk" planner (D-024/D-025). NOT a road routing engine:
 * distances are straight-line × [ROAD_FACTOR]; times use average speeds plus handling.
 * Stops within walking distance become one parking spot: park once, take those bags,
 * deliver the street on foot, move the van to the next spot.
 */
object RoutePlanner {
    const val ROAD_FACTOR = 1.4          // straight line → typical urban road distance
    const val DRIVE_KMH = 22.0           // van in city traffic incl. finding a spot
    const val WALK_KMH = 4.5
    const val WALK_RADIUS_KM = 0.25      // max distance from the parking spot to a stop
    const val MIN_PER_STOP = 3.0         // hand over, photo
    const val MIN_PER_EXTRA_PACKAGE = 0.5
    const val MIN_PER_PARKING = 4.0      // park, open van, pick bags
    const val LIMIT_MINUTES = 6 * 60

    /** One parking spot: where to park, which bags to take and the walking order. */
    data class Parking(
        val parkAt: DeliveryStop,
        val stops: List<DeliveryStop>,
        val bags: List<String>,
        val packages: Int,
        val walkKm: Double,
    )

    data class Plan(
        val parkings: List<Parking>,
        val withoutLocation: List<DeliveryStop>,
        val driveKm: Double,
        val walkKm: Double,
        val minutes: Double,
    ) {
        val overLimit: Boolean get() = minutes > LIMIT_MINUTES
        val order: List<DeliveryStop> get() = parkings.flatMap { it.stops }
    }

    fun plan(stops: List<DeliveryStop>, startLat: Double? = null, startLng: Double? = null): Plan {
        val pending = stops.filter { it.status == StopStatus.PENDING }
        val located = pending.filter { it.lat != null && it.lng != null }
        val missing = pending.filterNot { it in located }
        val start = if (startLat != null && startLng != null) startLat to startLng else null

        val clusters = cluster(located)
        // Urgent (time window) first: a deadline beats any fixed priority. Then HUB, shops with
        // hours (they must be reached inside their hours), mass deliveries, and the rest.
        val tiers = clusters.groupBy { c ->
            when {
                c.any { it.urgent } -> 0
                c.any { it.hub } -> 1
                c.any { needsHours(it) } -> 2
                c.any { it.massDelivery } -> 3
                else -> 4
            }
        }.toSortedMap().values

        var cur = start
        val parkings = mutableListOf<Parking>()
        for (tier in tiers) {
            val route = bySector(tier.map { toParking(it) }, cur)
            parkings += route
            cur = pos(route.last().parkAt)
        }

        var driveKm = 0.0
        var prev = start
        for (p in parkings) {
            if (prev != null) driveKm += haversineKm(prev, pos(p.parkAt)) * ROAD_FACTOR
            prev = pos(p.parkAt)
        }
        val walkKm = parkings.sumOf { it.walkKm }
        val handling = pending.sumOf { MIN_PER_STOP + MIN_PER_EXTRA_PACKAGE * ((it.packageCount ?: 1) - 1).coerceAtLeast(0) }
        val minutes = driveKm / DRIVE_KMH * 60 + walkKm / WALK_KMH * 60 + parkings.size * MIN_PER_PARKING + handling
        return Plan(parkings, missing, driveKm, walkKm, minutes)
    }

    /**
     * Greedy clustering: same building first (joint orders), then anything within walking
     * radius of the seed. Stops the user separated always stand alone.
     */
    private fun cluster(stops: List<DeliveryStop>): List<List<DeliveryStop>> {
        val left = stops.sortedBy { it.sequence }.toMutableList()
        val out = mutableListOf<List<DeliveryStop>>()
        while (left.isNotEmpty()) {
            val seed = left.removeAt(0)
            val members = mutableListOf(seed)
            val near = if (seed.separate) emptyList() else left.filter {
                !it.separate && (buildingOf(it.address) == buildingOf(seed.address) || haversineKm(pos(seed), pos(it)) <= WALK_RADIUS_KM)
            }.sortedBy { if (streetOf(it.address) == streetOf(seed.address)) 0 else 1 }
            members += near
            left -= near.toSet()
            out += members
        }
        return out
    }

    private fun toParking(stops: List<DeliveryStop>): Parking {
        // Park at the stop closest to the group's centre, then walk the street in number order.
        val cLat = stops.map { it.lat!! }.average()
        val cLng = stops.map { it.lng!! }.average()
        val parkAt = stops.minBy { haversineKm(cLat to cLng, pos(it)) }
        val walkOrder = stops.sortedWith(compareBy({ streetOf(it.address) }, { houseNumber(it.address) }))
        var walk = 0.0
        var at = pos(parkAt)
        for (s in walkOrder) { walk += haversineKm(at, pos(s)); at = pos(s) }
        walk += haversineKm(at, pos(parkAt)) // back to the van
        val bags = stops.flatMap { it.bagCodes?.split(',', ';').orEmpty() }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return Parking(parkAt, walkOrder, bags, stops.sumOf { it.packageCount ?: 1 }, walk * ROAD_FACTOR)
    }

    private fun houseNumber(address: String): Int = Regex("""\d+""").find(address)?.value?.toIntOrNull() ?: Int.MAX_VALUE

    private fun pos(s: DeliveryStop) = s.lat!! to s.lng!!

    private fun centroid(g: List<Parking>): Pair<Double, Double> =
        g.map { pos(it.parkAt).first }.average() to g.map { pos(it.parkAt).second }.average()

    /**
     * Sector first, then building: spots are grouped by sector (~1 km cell), sectors are visited
     * nearest-first from the van, and inside a sector the buildings follow street and number.
     * shortcut: no 2-opt inside a sector, so driving can be a little longer than optimal.
     */
    private fun bySector(spots: List<Parking>, start: Pair<Double, Double>?): List<Parking> {
        val groups = spots.groupBy { sectorOf(pos(it.parkAt).first, pos(it.parkAt).second) }.values
            .map { g -> g.sortedWith(compareBy({ streetOf(it.parkAt.address) }, { houseNumber(it.parkAt.address) })) }
        val left = groups.toMutableList()
        val out = mutableListOf<Parking>()
        var cur = start ?: pos(left.first().first().parkAt)
        while (left.isNotEmpty()) {
            val next = left.minBy { g -> haversineKm(cur, centroid(g)) }
            out += next
            left -= next
            cur = pos(next.last().parkAt)
        }
        return out
    }

    fun haversineKm(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val dLat = Math.toRadians(b.first - a.first)
        val dLng = Math.toRadians(b.second - a.second)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.first)) * cos(Math.toRadians(b.first)) * sin(dLng / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(h))
    }
}
