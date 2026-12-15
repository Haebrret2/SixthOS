package com.sixthos.app.domain

import com.sixthos.app.time.NetworkClock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

object TimeFormat {
    private val ARABIC_MONTHS = listOf(
        "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
        "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول",
    )

    val DAY_NAMES: Map<DayOfWeek, String> = mapOf(
        DayOfWeek.SUNDAY to "الأحد",
        DayOfWeek.MONDAY to "الاثنين",
        DayOfWeek.TUESDAY to "الثلاثاء",
        DayOfWeek.WEDNESDAY to "الأربعاء",
        DayOfWeek.THURSDAY to "الخميس",
        DayOfWeek.FRIDAY to "الجمعة",
        DayOfWeek.SATURDAY to "السبت",
    )

    val SHORT_DAYS_BY_ISO: List<Pair<Int, String>> = listOf(
        7 to "أحد",
        1 to "إثنين",
        2 to "ثلاثاء",
        3 to "أربعاء",
        4 to "خميس",
        5 to "جمعة",
        6 to "سبت",
    )

    /** Strict BiDi LTR isolate so %, x1.8, HH:MM, and YYYY-MM-DD never scramble in RTL prose. */
    fun bidiLtr(raw: String): String = "\u2066$raw\u2069"

    fun fraction(done: Int, total: Int): String = bidiLtr("$done/$total")

    fun formatPercent(pct: Int): String = bidiLtr("$pct%")

    fun formatMultiplier(mult: Double): String {
        val clean = if (mult == mult.toInt().toDouble()) mult.toInt().toString()
        else String.format(Locale.US, "%.1f", mult)
        return bidiLtr("×$clean")
    }

    fun formatIsoDate(date: String): String = bidiLtr(date)

    fun formatArabicDate(date: LocalDate): String {
        val dayName = DAY_NAMES[date.dayOfWeek].orEmpty()
        val monthName = ARABIC_MONTHS[(date.monthValue - 1).coerceIn(0, 11)]
        return "$dayName، ${date.dayOfMonth} $monthName"
    }

    fun daysBetween(from: LocalDate, to: LocalDate): Int =
        ChronoUnit.DAYS.between(from, to).toInt()

    fun formatDaysAr(days: Int): String = when {
        days <= 0 -> "اليوم"
        days == 1 -> "يوم واحد"
        days == 2 -> "يومان"
        days in 3..10 -> "$days أيام"
        else -> "$days يوماً"
    }

    fun formatMinOfDay(minutes: Int): String {
        val norm = ((minutes % 1440) + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", norm / 60, norm % 60)
    }

    fun formatTimeRange(startMin: Int, endMin: Int): String =
        bidiLtr("${formatMinOfDay(startMin)} – ${formatMinOfDay(endMin)}")

    fun formatClock(dt: LocalDateTime): String =
        String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute)

    fun formatClock(epochMs: Long): String = formatClock(fromEpochMs(epochMs))

    fun formatLiveClockSec(epochMs: Long): String {
        val dt = fromEpochMs(epochMs)
        return bidiLtr(String.format(Locale.US, "%02d:%02d:%02d", dt.hour, dt.minute, dt.second))
    }

    fun formatCountdown(remainingMs: Long): String {
        val totalSec = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatDurationAr(totalMinutes: Int): String {
        val m = totalMinutes.coerceAtLeast(0)
        val hours = m / 60
        val rem = m % 60
        return when {
            hours > 0 && rem > 0 -> "${hours}س ${rem}د"
            hours > 0 -> "${hours}س"
            else -> "${rem}د"
        }
    }

    fun formatHoursDecimal(totalMinutes: Int): String {
        val hours = totalMinutes.coerceAtLeast(0) / 60.0
        return bidiLtr(String.format(Locale.US, "%.1f", hours)) + " س"
    }

    fun minOfDay(dt: LocalDateTime): Int = dt.hour * 60 + dt.minute

    fun toEpochMs(dt: LocalDateTime): Long =
        dt.atZone(NetworkClock.BAGHDAD_ZONE).toInstant().toEpochMilli()

    fun fromEpochMs(ms: Long): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), NetworkClock.BAGHDAD_ZONE)

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                ' ', '\t', '\n', '\r', '\u00A0' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun parseHhMm(hhmm: String): Int? {
        val parts = normalizeDigits(hhmm).split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
}
