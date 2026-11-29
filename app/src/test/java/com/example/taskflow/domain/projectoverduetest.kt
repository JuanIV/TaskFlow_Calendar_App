package com.example.taskflow.domain

import com.example.taskflow.data.entities.ProjectEntity
import com.example.taskflow.data.entities.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProjectOverdueTest {

    private val mon = LocalDate.of(2026, 11, 23).toEpochDay()

    private fun project(
        id: Long = 1L,
        kind: String? = null,
        mode: String = TrackingMode.DYNAMIC,
        status: String = ProjectStatus.ACTIVE
    ) = ProjectEntity(
        id = id,
        name = "P" + id,
        colorArgb = 0,
        startDate = mon,
        dailyCapacityMinutes = 240,
        workingDaysMask = 31,
        status = status,
        createdAt = 0L,
        kind = kind,
        trackingMode = mode
    )

    private fun task(
        id: Long,
        key: String,
        date: Long?,
        completed: Boolean = false,
        pid: Long = 1L,
        minutes: Int = 60
    ) = TaskEntity(
        id = id,
        title = "x" + id,
        date = date,
        isCompleted = completed,
        createdAt = 0L,
        estimatedMinutes = minutes,
        projectId = pid,
        projectNodeId = 1L,
        projectKey = key
    )

    @Test
    fun `simple project groups past pending part tasks`() {
        val tasks = listOf(
            task(1, "P1:N1:D" + (mon - 2), mon - 2),
            task(2, "P1:N1:D" + (mon - 1), mon - 1),
            task(3, "P1:N1:D" + mon, mon),
            task(4, "P1:N1:D" + (mon - 3), mon - 3, completed = true),
            task(5, "P1:N1:C" + (mon - 1), mon - 1)
        )
        val groups = overdueProjectGroups(tasks, listOf(project()), mon)
        assertEquals(1, groups.size)
        assertEquals(listOf(1L, 2L), groups[0].items.map { it.taskId })
        assertEquals(false, groups[0].advanced)
    }

    @Test
    fun `advanced project groups cell tasks only`() {
        val tasks = listOf(
            task(1, "P1:N1:C" + (mon - 1), mon - 1),
            task(2, "P1:N1:D" + (mon - 1), mon - 1)
        )
        val groups = overdueProjectGroups(tasks, listOf(project(kind = ProjectKind.ADVANCED)), mon)
        assertEquals(listOf(1L), groups.single().items.map { it.taskId })
        assertTrue(groups.single().advanced)
    }

    @Test
    fun `daily none and inactive projects are ignored`() {
        val tasks = listOf(task(1, "P1:N1:D" + (mon - 1), mon - 1))
        assertTrue(overdueProjectGroups(tasks, listOf(project(mode = TrackingMode.DAILY)), mon).isEmpty())
        assertTrue(overdueProjectGroups(tasks, listOf(project(mode = TrackingMode.NONE)), mon).isEmpty())
        assertTrue(overdueProjectGroups(tasks, listOf(project(status = ProjectStatus.PAUSED)), mon).isEmpty())
    }

    @Test
    fun `push moves overdue cells to today and shifts the future`() {
        val cells = setOf(
            Pair(1L, mon - 2), Pair(1L, mon - 1), Pair(2L, mon - 1), Pair(1L, mon + 1), Pair(1L, mon - 5)
        )
        val overdue = setOf(Pair(1L, mon - 2), Pair(1L, mon - 1), Pair(2L, mon - 1))
        val result = pushCells(cells, overdue, mon)
        assertEquals(
            setOf(Pair(1L, mon), Pair(1L, mon + 1), Pair(2L, mon + 1), Pair(1L, mon + 3), Pair(1L, mon - 5)),
            result
        )
    }

    @Test
    fun `push without overdue cells changes nothing`() {
        val cells = setOf(Pair(1L, mon + 1))
        assertEquals(cells, pushCells(cells, emptySet(), mon))
    }

    @Test
    fun `forced tasks keep their minutes retained and are not frozen`() {
        val forced = task(1, "P1:N1:D" + (mon - 1) + "!", mon, minutes = 90)
        assertEquals(mapOf(1L to 90), retainedMinutesByNode(listOf(forced), mon))
        val done = forced.copy(isCompleted = true)
        assertTrue(frozenMinutesByNode(listOf(done), mon).isEmpty())
        assertEquals(mapOf(1L to 1), priorPartsByNode(listOf(done), mon))
    }

    @Test
    fun `forced task for today is kept by reconcile while its node is open`() {
        val forced = task(1, "P1:N1:D" + (mon - 1) + "!", mon)
        val r = reconcileProjectTasks(emptyList(), listOf(forced), mon, mon - 1, setOf(1L), emptySet(), true, 9L)
        assertTrue(r.toDelete.isEmpty() && r.toUpdate.isEmpty() && r.toInsert.isEmpty())
        val gone = reconcileProjectTasks(emptyList(), listOf(forced), mon, mon - 1, emptySet(), emptySet(), true, 9L)
        assertEquals(listOf(1L), gone.toDelete)
    }
}
