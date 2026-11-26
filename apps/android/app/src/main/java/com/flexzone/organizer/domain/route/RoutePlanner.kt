package com.flexzone.organizer.domain.route

import com.flexzone.organizer.domain.model.DeliveryStop
import com.flexzone.organizer.domain.model.StopStatus
import com.flexzone.organizer.domain.model.addressKey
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
        // Urgent (time window) first: a deadline beats any fixed priority. Then HUB, mass, rest.
        val tiers = clusters.groupBy { c ->
            when {
                c.any { it.urgent } -> 0
                c.any { it.hub } -> 1
                c.any { it.massDelivery } -> 2
                else -> 3
            }
        }.toSortedMap().values

        var cur = start
        val parkings = mutableListOf<Parking>()
        for (tier in tiers) {
            val spots = tier.map { toParking(it) }
            val route = twoOpt(nearestNeighbour(spots, cur), cur)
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
     * Greedy clustering: same street first, then anything within walking radius of the
     * seed. Same address (joint orders) always lands in the same cluster.
     */
    private fun cluster(stops: List<DeliveryStop>): List<List<DeliveryStop>> {
        val left = stops.sortedBy { it.sequence }.toMutableList()
        val out = mutableListOf<List<DeliveryStop>>()
        while (left.isNotEmpty()) {
            val seed = left.removeAt(0)
            val members = mutableListOf(seed)
            val near = left.filter {
                addressKey(it.address) == addressKey(seed.address) || haversineKm(pos(seed), pos(it)) <= WALK_RADIUS_KM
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

    private fun nearestNeighbour(spots: List<Parking>, start: Pair<Double, Double>?): List<Parking> {
        val left = spots.toMutableList()
        val out = mutableListOf<Parking>()
        var cur = start ?: pos(left.minBy { it.parkAt.sequence }.parkAt)
        while (left.isNotEmpty()) {
            val next = left.minBy { haversineKm(cur, pos(it.parkAt)) }
            out += next; left -= next; cur = pos(next.parkAt)
        }
        return out
    }

    /** 2-opt on the open path of parking spots: reverse a segment while it shortens driving. */
    private fun twoOpt(route: List<Parking>, start: Pair<Double, Double>?): List<Parking> {
        if (route.size < 3) return route
        val r = route.toMutableList()
        fun d(a: Pair<Double, Double>?, b: Pair<Double, Double>) = if (a == null) 0.0 else haversineKm(a, b)
        var improved = true
        var guard = 0
        while (improved && guard++ < 50) {
            improved = false
            for (i in 0 until r.size - 1) for (k in i + 1 until r.size) {
                val prev = if (i == 0) start else pos(r[i - 1].parkAt)
                val next = r.getOrNull(k + 1)?.let { pos(it.parkAt) }
                val before = d(prev, pos(r[i].parkAt)) + (next?.let { haversineKm(pos(r[k].parkAt), it) } ?: 0.0)
                val after = d(prev, pos(r[k].parkAt)) + (next?.let { haversineKm(pos(r[i].parkAt), it) } ?: 0.0)
                if (after + 1e-9 < before) { r.subList(i, k + 1).reverse(); improved = true }
            }
        }
        return r
    }

    fun haversineKm(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val dLat = Math.toRadians(b.first - a.first)
        val dLng = Math.toRadians(b.second - a.second)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.first)) * cos(Math.toRadians(b.first)) * sin(dLng / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(h))
    }
}
