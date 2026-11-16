package com.flexzone.organizer.domain.model

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Spanish-format input helpers for manual entry (dd/MM/yyyy, HH:mm). */
object InputFormats {
    val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parseDate(text: String): LocalDate? {
        val parts = text.trim().split('/', '-', '.')
        if (parts.size != 3) return null
        return try {
            val year = parts[2].toInt().let { if (parts[2].length == 2) 2000 + it else it }
            LocalDate.of(year, parts[1].toInt(), parts[0].toInt())
        } catch (_: NumberFormatException) {
            null
        } catch (_: DateTimeException) {
            null
        }
    }

    /** Blank → null (optional field). Accepts "7:30", "07:30", "07.30". */
    fun parseTime(text: String): Result<LocalTime?> {
        val t = text.trim()
        if (t.isEmpty()) return Result.success(null)
        val parts = t.split(':', '.', 'h')
        if (parts.size != 2) return Result.failure(IllegalArgumentException(t))
        return try {
            Result.success(LocalTime.of(parts[0].toInt(), parts[1].toInt()))
        } catch (e: NumberFormatException) {
            Result.failure(e)
        } catch (e: DateTimeException) {
            Result.failure(e)
        }
    }

    fun format(date: LocalDate): String = DATE.format(date)
    fun format(time: LocalTime?): String = time?.let(TIME::format) ?: ""
}
