package com.kbul.spicycrab.ui.food

import com.kbul.spicycrab.data.db.entities.FoodEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class FoodDay(val date: LocalDate, val entries: List<FoodEntry>)

internal fun groupByDay(entries: List<FoodEntry>, zone: ZoneId): List<FoodDay> =
    entries
        .groupBy { Instant.ofEpochMilli(it.timestampEpoch).atZone(zone).toLocalDate() }
        .map { (date, dayEntries) -> FoodDay(date, dayEntries) }
