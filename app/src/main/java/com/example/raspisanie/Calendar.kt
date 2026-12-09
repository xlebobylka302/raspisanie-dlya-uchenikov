package com.example.raspisanie

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

fun isStudent(c: Context) = settings(c).getString("mode", "") == "student"

fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

class Quarter(val number: Int, val start: LocalDate, val end: LocalDate) {
    val weeks: List<LocalDate> = generateSequence(start.monday()) { it.plusWeeks(1) }
        .takeWhile { it <= end }.toList()
}

// Школы Беларуси, 2026/2027 учебный год
val quarters = listOf(
    Quarter(1, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 31)),
    Quarter(2, LocalDate.of(2026, 11, 9), LocalDate.of(2026, 12, 24)),
    Quarter(3, LocalDate.of(2027, 1, 11), LocalDate.of(2027, 3, 20)),
    Quarter(4, LocalDate.of(2027, 3, 29), LocalDate.of(2027, 5, 31))
)

fun quarterOf(date: LocalDate) = quarters.firstOrNull { date >= it.start && date <= it.end }

/** Четверть для даты, а в каникулы ближайшая следующая. */
fun nearestQuarter(date: LocalDate) = quarters.firstOrNull { date <= it.end } ?: quarters.last()

/** Номер учебной недели студента: неделя с 1 сентября считается первой. */
fun studyWeek(date: LocalDate): Int {
    val year = if (date.monthValue >= 9) date.year else date.year - 1
    val first = LocalDate.of(year, 9, 1).monday()
    return ChronoUnit.WEEKS.between(first, date.monday()).toInt() + 1
}

private val months = listOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля",
    "августа", "сентября", "октября", "ноября", "декабря")

/** Понедельник недели по заголовку дневника, например "30 ноября - 5 декабря". */
fun diaryMonday(week: String): LocalDate? {
    val found = Regex("(\\d{1,2})\\s+([а-яё]+)\\s*$").find(week.lowercase()) ?: return null
    val month = months.indexOf(found.groupValues[2]) + 1
    if (month == 0) return null
    val year = if (month >= 9) 2026 else 2027
    return runCatching { LocalDate.of(year, month, found.groupValues[1].toInt()).monday() }.getOrNull()
}
