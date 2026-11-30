package com.flexzone.organizer.domain

import com.flexzone.organizer.domain.model.DeliveryStop
import com.flexzone.organizer.domain.model.StopStatus
import com.flexzone.organizer.domain.model.sectorOf
import com.flexzone.organizer.domain.ocr.ItineraryTextParser
import com.flexzone.organizer.domain.route.RoutePlanner
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePlannerTest {

    private val day = LocalDate.of(2026, 11, 26)
    private var seq = 0

    // ~0.001° lat ≈ 111 m. Two blocks ~2 km apart.
    private fun stop(address: String, lat: Double?, lng: Double?, bags: String? = null, urgent: Boolean = false, hub: Boolean = false, pk: Int = 1) =
        DeliveryStop("s${++seq}", day, seq, address, bags, pk, false, urgent, false, hub = hub, lat = lat, lng = lng)

    @Test
    fun `nearby stops share one parking spot and its bags are listed`() {
        val a = stop("Calle Mayor 2", 39.4700, -0.3760, "A1")
        val b = stop("Calle Mayor 10", 39.4705, -0.3760, "A2")
        val c = stop("Calle Mayor 10", 39.4705, -0.3760, "A2") // joint order, same address
        val far = stop("Avenida Lejos 5", 39.4880, -0.3760, "B1")
        val plan = RoutePlanner.plan(listOf(a, b, c, far))
        assertEquals(2, plan.parkings.size)
        val first = plan.parkings.first { a in it.stops }
        assertEquals(setOf(a, b, c), first.stops.toSet())
        assertEquals(listOf("A1", "A2"), first.bags)
        assertEquals(3, first.packages)
        assertEquals(listOf(2, 10, 10), first.stops.map { Regex("""\d+""").find(it.address)!!.value.toInt() }) // street in number order
    }

    @Test
    fun `urgent parking comes first, then HUB, regardless of distance`() {
        val near = stop("Calle A 1", 39.4700, -0.3760)
        val hub = stop("Calle B 1", 39.4750, -0.3760, hub = true)
        val urgent = stop("Calle C 1", 39.4900, -0.3760, urgent = true)
        val order = RoutePlanner.plan(listOf(near, hub, urgent)).order
        assertEquals(listOf(urgent, hub, near), order)
    }

    @Test
    fun `done and unlocated stops are handled honestly`() {
        val done = stop("Calle A 1", 39.47, -0.376).copy(status = StopStatus.DELIVERED)
        val unknown = stop("Sin ubicar 9", null, null)
        val ok = stop("Calle B 2", 39.48, -0.376)
        val plan = RoutePlanner.plan(listOf(done, unknown, ok))
        assertEquals(listOf(ok), plan.order)
        assertEquals(listOf(unknown), plan.withoutLocation)
    }

    @Test
    fun `flags plans over six hours`() {
        val many = (0 until 120).map { stop("Calle $it 1", 39.40 + it * 0.003, -0.376, pk = 2) }
        val plan = RoutePlanner.plan(many)
        assertTrue(plan.minutes > 360)
        assertTrue(plan.overLimit)
        assertFalse(RoutePlanner.plan(many.take(5)).overLimit)
    }

    @Test
    fun `a big day (300 stops) plans quickly and keeps every stop`() {
        val rnd = java.util.Random(7)
        val many = (0 until 300).map { stop("Calle ${it % 60} ${it + 1}", 39.44 + rnd.nextDouble() * 0.06, -0.40 + rnd.nextDouble() * 0.06) }
        val t0 = System.nanoTime()
        val plan = RoutePlanner.plan(many)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(300, plan.order.size)
        assertEquals(many.toSet(), plan.order.toSet())
        assertTrue("planning took ${ms}ms", ms < 2_000)
        assertTrue(plan.parkings.size < 300) // nearby stops really get grouped
    }

    @Test
    fun `a stop the user separated is not merged with its building`() {
        val a = stop("Calle Mayor 2", 39.4700, -0.3760)
        val b = stop("Calle Mayor 2", 39.4700, -0.3760).copy(separate = true)
        val plan = RoutePlanner.plan(listOf(a, b))
        assertEquals(2, plan.parkings.size)
        assertEquals(listOf(1, 1), plan.parkings.map { it.stops.size })
    }

    @Test
    fun `mass deliveries first, then shops by closing time`() {
        val mass = stop("Calle Mass 1", 39.4700, -0.3760).copy(massDelivery = true)
        val late = stop("Calle Perfumeria 5", 39.4900, -0.3760).copy(shopHours = "09:00-20:00")
        val early = stop("Calle Panaderia 7", 39.4900, -0.3800).copy(shopHours = "08:00-14:00")
        val order = RoutePlanner.plan(listOf(late, mass, early)).order
        assertEquals(listOf(mass, early, late), order)
    }

    @Test
    fun `voice command matches reordena in any case and inside a sentence`() {
        assertTrue(com.flexzone.organizer.ui.stops.isReorderCommand(listOf("Reordena")))
        assertTrue(com.flexzone.organizer.ui.stops.isReorderCommand(listOf("ok, reordena ahora")))
        assertFalse(com.flexzone.organizer.ui.stops.isReorderCommand(listOf("pedido urgente")))
    }

    /** Real case: two numbers on the same street, several streets apart, with small alleys between them. */
    @Test
    fun `small streets between two addresses are visited on the way, not after`() {
        val from = stop("Calle Emilio Baro 23", 39.4700, -0.3760)
        val to = stop("Calle Emilio Baro 82", 39.4740, -0.3760)
        val alley = stop("Callejuela Sin Nombre 4", 39.4720, -0.3760)
        val far = stop("Calle Lejos 1", 39.4900, -0.3760)
        val order = RoutePlanner.plan(listOf(from, far, to, alley)).order
        val idx = order.indexOf(alley)
        assertTrue(idx > order.indexOf(from) && idx < order.indexOf(to))
    }

    @Test
    fun `stops are grouped by sector before moving to the next sector`() {
        // Alternating sectors in sequence order: the planner must not zig-zag between them.
        val pts = listOf(
            stop("Calle Norte 1", 39.4700, -0.3760), stop("Calle Sur 1", 39.4900, -0.3760),
            stop("Calle Norte 9", 39.4710, -0.3760), stop("Calle Sur 9", 39.4910, -0.3760),
        )
        val sectors = RoutePlanner.plan(pts).order.map { sectorOf(it.lat!!, it.lng!!) }
        assertEquals(2, sectors.zipWithNext().count { (a, b) -> a != b } + 1)
    }
}

class ItineraryParserNoticesTest {
    @Test
    fun `reads hub, business hours, instruction and recipient`() {
        val text = """
            # H1-1A
            Calle Ejemplo 3
            carlos ejemplo prueba
            Valencia
            HUB
            Entrega 4 paquetes
            # L2-2B
            Avenida Prueba 7
            Valencia
            Local con horario 09:00 - 14:00
            Entregar en panadería
            Entrega 1 paquete
        """.trimIndent()
        val (a, b) = ItineraryTextParser.parse(text)
        assertTrue(a.hub)
        assertEquals("carlos ejemplo prueba", a.recipient)
        assertEquals("Calle Ejemplo 3, Valencia", a.address)
        assertTrue(b.businessHours)
        assertEquals("Entregar en panadería", b.instruction)
        assertEquals(null, b.recipient)
    }

    /** Real case from the user's photo: pin numbers share the OCR row with the bag codes. */
    @Test
    fun `pin number on the same row does not hide the next stop`() {
        val text = """
            1 # A52-2B
            Avenida Ejemplo 1 Torre 2, puert…
            València
            Entrega 1 paquete
            Entrega
            2 # A52-3Z
            Avenida Ejemplo 1 Torre 2, puert…
            València
            Entrega 1 paquete
            Entrega con contraseña de un sol..
        """.trimIndent()
        val (first, second) = ItineraryTextParser.parse(text)
        assertEquals("A52-2B", first.bagCodes)
        assertFalse(first.needsPassword)
        assertEquals("A52-3Z", second.bagCodes)
        assertTrue(second.needsPassword)
    }

    @Test
    fun `overlapping screenshots are merged without duplicates`() {
        val p1 = ItineraryTextParser.parse("# A1\nCalle A 1\n# A2\nCalle B 2")
        val p2 = ItineraryTextParser.parse("# A2\nCalle B 2\n# A3\nCalle C 3")
        assertEquals(listOf("A1", "A2", "A3"), ItineraryTextParser.merge(listOf(p1, p2)).map { it.bagCodes })
    }
}
