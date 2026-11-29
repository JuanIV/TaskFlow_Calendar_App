package com.example.taskflow.domain

import com.example.taskflow.data.entities.RoutineEntity
import com.example.taskflow.data.entities.RoutineTaskCompletionEntity
import com.example.taskflow.data.entities.RoutineTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RoutineTaskItemsTest {

    private val mon = LocalDate.of(2026, 11, 23).toEpochDay()

    private fun routine(show: Boolean = true, weekdays: Boolean = false) = RoutineEntity(
        id = 1L,
        name = "R",
        colorArgb = 0,
        recurrenceType = if (weekdays) "WEEKDAYS" else "EVERY_N_DAYS",
        weekdaysMask = if (weekdays) 1 else 0,
        intervalDays = 1,
        anchorDate = 0L,
        startMinuteOfDay = 600,
        createdAt = 0L,
        showAsTask = show
    )

    private fun task(id: Long, optional: Boolean = false) =
        RoutineTaskEntity(id = id, routineId = 1L, title = "T" + id, sortOrder = id.toInt(), isOptional = optional)

    @Test
    fun `daily routine appears on each of the next 28 days`() {
        val items = routineTaskItems(listOf(routine()), listOf(task(1)), emptyList(), mon)
        assertEquals(28, items.size)
        assertEquals(mon, items.first().day)
        assertEquals(mon + 27, items.last().day)
    }

    @Test
    fun `routine without the flag or without tasks gives nothing`() {
        assertTrue(routineTaskItems(listOf(routine(show = false)), listOf(task(1)), emptyList(), mon).isEmpty())
        assertTrue(routineTaskItems(listOf(routine()), emptyList(), emptyList(), mon).isEmpty())
    }

    @Test
    fun `weekday routine appears only on its days`() {
        val items = routineTaskItems(listOf(routine(weekdays = true)), listOf(task(1)), emptyList(), mon)
        assertEquals(listOf(mon, mon + 7, mon + 14, mon + 21), items.map { it.day })
    }

    @Test
    fun `done when all required tasks are completed and optional ones are ignored`() {
        val tasks = listOf(task(1), task(2, optional = true))
        val partial = routineTaskItems(listOf(routine()), tasks + task(3), listOf(RoutineTaskCompletionEntity(1L, mon, 0L)), mon)
        assertFalse(partial.first().done)
        val full = routineTaskItems(listOf(routine()), tasks, listOf(RoutineTaskCompletionEntity(1L, mon, 0L)), mon)
        assertTrue(full.first().done)
        assertEquals(listOf(1L), full.first().taskIds)
        assertFalse(full[1].done)
    }
}
