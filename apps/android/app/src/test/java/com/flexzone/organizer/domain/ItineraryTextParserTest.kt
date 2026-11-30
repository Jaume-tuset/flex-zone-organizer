package com.flexzone.organizer.domain

import com.flexzone.organizer.domain.model.addressKey
import com.flexzone.organizer.domain.ocr.ItineraryTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItineraryTextParserTest {

    // Text layout as ML Kit returns it for the itinerary screenshots the user shared (illustrative addresses).
    private val screen = """
        LISTA DE ITINERARIOS
        Tienes 34 paradas nuevas
        Entrega
        # A52-3Z
        Avenida Ejemplo 1 Torre 2, puert…
        València
        Entrega 1 paquete
        Entrega con contraseña de un sol..
        Parada actual:
        Entrega
        # A52-2B, A52-3Y
        Av. Ejemplo, 1
        València
        Entrega 11 paquetes
        Entrega masiva
        Entregarás el 11% de tus
        paquetes.
        11
        Taquilla
        Entrega
        # A52-4A
        Calle Prueba 1 Apt 11
    """.trimIndent()

    @Test
    fun `splits stops on bag-code lines and keeps the address lines`() {
        val stops = ItineraryTextParser.parse(screen)
        assertEquals(3, stops.size)
        assertEquals("Avenida Ejemplo 1 Torre 2, puert…, València", stops[0].address)
        assertEquals("A52-2B, A52-3Y", stops[1].bagCodes)
        assertEquals("Calle Prueba 1 Apt 11", stops[2].address)
    }

    @Test
    fun `detects the three requested notices and package count`() {
        val (first, second, third) = ItineraryTextParser.parse(screen)
        assertTrue(first.needsPassword)
        assertFalse(first.massDelivery)
        assertEquals(1, first.packageCount)
        assertTrue(second.massDelivery)
        assertFalse(second.needsPassword)
        assertEquals(11, second.packageCount)
        assertFalse(third.urgent || third.massDelivery || third.needsPassword)
    }

    @Test
    fun `a shop named in the instruction is flagged as needing hours`() {
        val s = ItineraryTextParser.parse("# X1\nCalle A 2\nEntregar en perfumería").single()
        assertTrue(s.businessHours)
        assertEquals("Entregar en perfumería", s.instruction)
    }

    @Test
    fun `urgent only when the word appears`() {
        val s = ItineraryTextParser.parse("# X1\nCalle A 2\nURGENTE").single()
        assertTrue(s.urgent)
    }

    @Test
    fun `no bag codes means nothing is guessed`() {
        assertTrue(ItineraryTextParser.parse("Horario 07:30 - 15:00\nPatio Norte").isEmpty())
    }

    @Test
    fun `address key ignores case and spacing`() {
        assertEquals(addressKey("  Calle   Prueba 1 "), addressKey("calle prueba 1"))
    }
}
