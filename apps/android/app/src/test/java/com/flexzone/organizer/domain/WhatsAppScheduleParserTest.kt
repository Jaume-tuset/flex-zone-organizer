package com.flexzone.organizer.domain

import com.flexzone.organizer.domain.ocr.WhatsAppScheduleParser
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Layouts copied from the group's real images; all names here are fictitious. */
class WhatsAppScheduleParserTest {

    private val ref = LocalDate.of(2026, 11, 20)

    private val orderAndHours = """
        ORDEN NOMBRES 21-Nov
        25 PEDRO PRUEBA LOPEZ N1
        26 ANA EJEMPLO GARCÍA N1
        27 LUIS OTRO MARTIN N1
        34 MARTA MENTORA RUIZ MENTOR 1
        HORAS
        DEL 1 AL 15 7:15H
        DEL 16 AL 28 9:20H
        DEL 29 AL 33 9:40H
        DEL 34 AL 44 9:20H EN LA OFICINA
    """.trimIndent()

    private val codes = """
        PEDRO PRUEBA LOPEZ CA_A25
        LUIS OTRO MARTIN CA_A20 9:30H
        YARD SUR
        MARTA MENTORA RUIZ CA_A23
        ANA EJEMPLO GARCIA CA_A14
        JUAN TERCERO PEREZ CA_A15 9:55H
        YARD SUR
        PABLO CUARTO SANZ CA_A6
    """.trimIndent()

    @Test
    fun `finds my order, assignment, start time and date ignoring accents`() {
        val r = WhatsAppScheduleParser.parse(orderAndHours, "Ana Ejemplo Garcia", ref)!!
        assertEquals(26, r.order)
        assertEquals("N1", r.assignment)
        assertEquals(LocalTime.of(9, 20), r.startTime)
        assertEquals(LocalDate.of(2026, 11, 21), r.date)
        assertNull(r.place)
    }

    @Test
    fun `office note and multi-word assignment`() {
        val r = WhatsAppScheduleParser.parse(orderAndHours, "MARTA MENTORA RUIZ", ref)!!
        assertEquals(34, r.order)
        assertEquals("MENTOR 1", r.assignment)
        assertEquals("EN LA OFICINA", r.place)
    }

    @Test
    fun `code table gives my code and the nearest group time and yard`() {
        val r = WhatsAppScheduleParser.parse(codes, "ANA EJEMPLO GARCIA", ref)!!
        assertEquals("CA_A14", r.code)
        assertEquals(LocalTime.of(9, 55), r.yardTime)
        assertEquals("YARD SUR", r.yard)
    }

    @Test
    fun `nothing is guessed when my name is missing or too short`() {
        assertNull(WhatsAppScheduleParser.parse(orderAndHours, "Nadie Desconocido", ref))
        assertNull(WhatsAppScheduleParser.parse(orderAndHours, "Ana", ref))
    }
}
