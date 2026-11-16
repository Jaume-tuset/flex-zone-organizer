package com.flexzone.organizer.domain

import com.flexzone.organizer.domain.model.InputFormats
import com.flexzone.organizer.domain.ocr.ScheduleTextParser
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTextParserTest {

    private val ref = LocalDate.of(2026, 11, 16)

    @Test
    fun `extracts date and time range`() {
        val s = ScheduleTextParser.parse("Martes 17/11/2026\nTurno 07:30 - 15:45\nPatio N1", ref)
        assertEquals(LocalDate.of(2026, 11, 17), s.date)
        assertEquals(LocalTime.of(7, 30), s.startTime)
        assertEquals(LocalTime.of(15, 45), s.endTime)
    }

    @Test
    fun `accepts h separator and 'a' as range word`() {
        val s = ScheduleTextParser.parse("de 8h00 a 16h30", ref)
        assertEquals(LocalTime.of(8, 0), s.startTime)
        assertEquals(LocalTime.of(16, 30), s.endTime)
    }

    @Test
    fun `date without year uses reference year and rolls forward when far in the past`() {
        assertEquals(LocalDate.of(2026, 11, 17), ScheduleTextParser.parse("17/11", ref).date)
        assertEquals(LocalDate.of(2027, 1, 3), ScheduleTextParser.parse("03/01", ref).date)
    }

    @Test
    fun `invalid values are ignored instead of guessed`() {
        val s = ScheduleTextParser.parse("31/02/2026 25:99", ref)
        assertNull(s.date)
        assertNull(s.startTime)
    }

    @Test
    fun `warehouse codes are never turned into times or dates`() {
        val s = ScheduleTextParser.parse("A17 N1 Y-Z", ref)
        assertNull(s.date)
        assertNull(s.startTime)
        assertNull(s.endTime)
    }
}

class InputFormatsTest {

    @Test
    fun `parses spanish dates`() {
        assertEquals(LocalDate.of(2026, 11, 17), InputFormats.parseDate("17/11/2026"))
        assertEquals(LocalDate.of(2026, 11, 17), InputFormats.parseDate(" 17-11-26 "))
        assertNull(InputFormats.parseDate("2026-11-17x"))
        assertNull(InputFormats.parseDate("30/02/2026"))
    }

    @Test
    fun `blank time is valid and means not set`() {
        assertEquals(null, InputFormats.parseTime("  ").getOrThrow())
        assertEquals(LocalTime.of(7, 5), InputFormats.parseTime("7:05").getOrThrow())
        assertTrue(InputFormats.parseTime("7").isFailure)
        assertTrue(InputFormats.parseTime("24:00").isFailure)
    }
}
