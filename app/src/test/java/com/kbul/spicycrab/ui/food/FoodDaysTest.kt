package com.kbul.spicycrab.ui.food

import com.kbul.spicycrab.data.db.entities.FoodEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class FoodDaysTest {

    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.of(2026, 7, 5)

    @Test
    fun entriesOfOneDayShareAGroupAndKeepTheirOrder() {
        val evening = entry(1, at(day, 19, 0))
        val morning = entry(2, at(day, 8, 0))
        val dayBefore = entry(3, at(day.minusDays(1), 12, 0))

        val days = groupByDay(listOf(evening, morning, dayBefore), zone)

        assertEquals(listOf(day, day.minusDays(1)), days.map { it.date })
        assertEquals(listOf(evening, morning), days[0].entries)
        assertEquals(listOf(dayBefore), days[1].entries)
    }

    @Test
    fun dayBoundaryFollowsTheLocalZoneNotUtc() {
        // 00:30 and 23:30 Berlin time on consecutive days are both on 4 Jul in UTC.
        val afterMidnight = entry(1, at(day, 0, 30))
        val beforeMidnight = entry(2, at(day.minusDays(1), 23, 30))

        val days = groupByDay(listOf(afterMidnight, beforeMidnight), zone)

        assertEquals(listOf(day, day.minusDays(1)), days.map { it.date })
    }

    @Test
    fun noEntriesMeansNoDays() {
        assertTrue(groupByDay(emptyList(), zone).isEmpty())
    }

    private fun at(date: LocalDate, hour: Int, minute: Int): Long =
        LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun entry(id: Long, timestamp: Long) = FoodEntry(
        id = id,
        timestampEpoch = timestamp,
        lastModifiedEpoch = timestamp,
        itemName = "Meal $id",
        grams = 100.0,
        kcal = 200.0,
        proteinG = 10.0,
        carbsG = 20.0,
        fatG = 5.0,
        fiberG = 2.0,
        comment = "",
        modelUsed = "",
        confidence = "",
        imagePath = null,
    )
}
