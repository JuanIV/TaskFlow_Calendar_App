package com.example.taskflow.domain

import com.example.taskflow.data.daos.RoutineDao
import com.example.taskflow.data.entities.RoutineTaskCompletionEntity
import com.example.taskflow.data.repositories.SettingsRepository
import com.example.taskflow.scheduling.SchedulingCoordinator
import javax.inject.Inject
import javax.inject.Singleton

// Acceso sincrono a las filas virtuales de rutinas visibles como tarea (para widgets)
@Singleton
class RoutineTaskService @Inject constructor(
    private val routineDao: RoutineDao,
    private val settingsRepo: SettingsRepository,
    private val coordinator: SchedulingCoordinator
) {
    suspend fun itemsBetween(from: Long, to: Long): List<RoutineTaskItem> {
        val today = logicalDateNow(settingsRepo.getDayStartHourSync())
        val routines = routineDao.getAllRoutinesSync().filter { it.showAsTask }
        if (routines.isEmpty()) return emptyList()
        val tasks = routines.flatMap { routineDao.getTasksForRoutineSync(it.id) }
        val completions = routineDao.getAllCompletionsOnDateSync(today)
        return routineTaskItems(routines, tasks, completions, today).filter { it.day in from..to }
    }

    // Marca o desmarca la rutina de hoy: todas sus tareas obligatorias
    suspend fun toggleToday(routineId: Long) {
        val today = logicalDateNow(settingsRepo.getDayStartHourSync())
        val item = itemsBetween(today, today).firstOrNull { it.routineId == routineId } ?: return
        val now = System.currentTimeMillis()
        if (item.done) {
            item.taskIds.forEach { routineDao.deleteTaskCompletion(it, today) }
        } else {
            item.taskIds.forEach { routineDao.insertTaskCompletion(RoutineTaskCompletionEntity(it, today, now)) }
        }
        coordinator.onDataChanged()
    }
}
