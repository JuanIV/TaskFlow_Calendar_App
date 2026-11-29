package com.example.taskflow.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taskflow.data.daos.FocusLogDao
import com.example.taskflow.data.entities.TaskEntity
import com.example.taskflow.data.entities.TaskReminderEntity
import com.example.taskflow.data.repositories.SettingsRepository
import com.example.taskflow.data.repositories.TaskRepository
import com.example.taskflow.data.repositories.ProjectRepository
import com.example.taskflow.domain.logicalDateNow
import com.example.taskflow.domain.ProjectKind
import com.example.taskflow.domain.TrackingMode
import com.example.taskflow.domain.effectiveProjectKind
import com.example.taskflow.domain.effectiveTrackingMode
import com.example.taskflow.domain.isProjectPartKey
import com.example.taskflow.domain.DayCloser
import com.example.taskflow.domain.OverdueGroup
import com.example.taskflow.domain.OverdueItem
import com.example.taskflow.domain.overdueProjectGroups
import com.example.taskflow.data.daos.RoutineDao
import com.example.taskflow.data.entities.RoutineTaskCompletionEntity
import com.example.taskflow.domain.RoutineTaskItem
import com.example.taskflow.domain.routineTaskItems
import com.example.taskflow.scheduling.SchedulingCoordinator
import com.example.taskflow.focus.FocusManager
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TasksViewModel @Inject constructor(
    private val repository: TaskRepository,
    private val settingsRepo: SettingsRepository,
    private val focusLogDao: FocusLogDao,
    private val focusManager: FocusManager,
    private val projectRepository: ProjectRepository,
    private val dayCloser: DayCloser,
    private val routineDao: RoutineDao,
    private val coordinator: SchedulingCoordinator
) : ViewModel() {

    private val ticker = flow {
        while (true) {
            emit(Unit)
            delay(60_000L)
        }
    }

    val allActiveTasks: StateFlow<List<TaskEntity>> = repository.getAllActiveTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayEpoch: StateFlow<Long> = combine(settingsRepo.dayStartHourFlow, ticker) { hour, _ -> logicalDateNow(hour) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, logicalDateNow(0))

    val sortMode: StateFlow<String> = settingsRepo.taskSortModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "MANUAL")

    // Tareas de proyecto atrasadas (pendientes de dias anteriores), agrupadas por proyecto
    val overdueProjects: StateFlow<List<OverdueGroup>> = combine(
        allActiveTasks,
        todayEpoch,
        projectRepository.observeActiveProjects()
    ) { tasks, today, projects -> overdueProjectGroups(tasks, projects, today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Rutinas visibles como tarea (filas virtuales, 4 semanas)
    val routineItems: StateFlow<List<RoutineTaskItem>> = combine(
        routineDao.getAllRoutines(),
        routineDao.observeAllTasks(),
        routineDao.observeAllCompletions(),
        todayEpoch
    ) { routines, tasks, completions, today -> routineTaskItems(routines, tasks, completions, today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Solo se puede marcar el dia de hoy: completa (o desmarca) todas las tareas obligatorias de la rutina
    fun toggleRoutineTask(item: RoutineTaskItem) {
        viewModelScope.launch {
            val today = todayEpoch.value
            if (item.day != today) return@launch
            val now = System.currentTimeMillis()
            if (item.done) {
                item.taskIds.forEach { routineDao.deleteTaskCompletion(it, today) }
            } else {
                item.taskIds.forEach { routineDao.insertTaskCompletion(RoutineTaskCompletionEntity(it, today, now)) }
            }
            coordinator.onDataChanged()
        }
    }

    fun overdueToToday(items: List<OverdueItem>) {
        viewModelScope.launch { projectRepository.moveOverdueToToday(items.map { it.taskId }, todayEpoch.value) }
    }

    fun completeOverdue(items: List<OverdueItem>) {
        viewModelScope.launch {
            val today = todayEpoch.value
            for (item in items) {
                val task = repository.getTaskById(item.taskId) ?: continue
                if (!task.isCompleted) repository.setCompleted(task, true)
            }
            items.map { it.day }.distinct().forEach { dayCloser.recomputeDay(it, today) }
        }
    }

    fun replanOverdue(group: OverdueGroup) {
        viewModelScope.launch { projectRepository.replanOverdue(group.projectId, todayEpoch.value) }
    }

    fun setSortMode(mode: String) {
        viewModelScope.launch { settingsRepo.setTaskSortMode(mode) }
    }

    // true si completar esta tarea es adelantar trabajo de un proyecto simple con seguimiento dinamico
    suspend fun isPlanAdvance(task: TaskEntity, today: Long): Boolean {
        val key = task.projectKey ?: return false
        val date = task.date ?: return false
        val projectId = task.projectId ?: return false
        if (task.isCompleted || date <= today || !isProjectPartKey(key)) return false
        val project = projectRepository.getProject(projectId) ?: return false
        return effectiveProjectKind(project.kind) == ProjectKind.SIMPLE &&
            effectiveTrackingMode(project.trackingMode) == TrackingMode.DYNAMIC
    }

    // Completa una tarea adelantada y replanifica: la tarea pasa a hoy con clave marcada "~",
    // asi sus minutos cuentan como hechos y el resto del plan rellena el hueco.
    fun completeAdvanceReplanning(task: TaskEntity, today: Long) {
        viewModelScope.launch {
            val key = task.projectKey ?: return@launch
            val moved = task.copy(date = today, projectKey = key + "~")
            repository.updateTask(moved)
            repository.setCompleted(moved, true)
        }
    }

    // Arranca un enfoque ligado a la hoja de un proyecto (tarea materializada por un proyecto)
    fun startProjectFocus(nodeId: Long) {
        viewModelScope.launch {
            val minutes = settingsRepo.pomodoroFocusFlow.first()
            focusManager.startForProjectNode(nodeId, minutes)
        }
    }

    suspend fun loadReminders(taskId: Long): List<TaskReminderEntity> = repository.getTaskReminders(taskId)

    suspend fun focusMinutes(taskId: Long): Int = focusLogDao.totalMinutesForTask(taskId)

    fun saveTaskFromResult(result: TaskFormResult, parentTaskId: Long? = null) {
        viewModelScope.launch {
            val existing = if (result.id != 0L) repository.getTaskById(result.id) else null
            val now = System.currentTimeMillis()
            val dueMinute = if (result.date != null) result.dueMinuteOfDay else null
            val toSave = existing?.copy(
                title = result.title,
                date = result.date,
                priority = result.priority,
                notes = result.notes,
                dueMinuteOfDay = dueMinute,
                estimatedMinutes = result.estimatedMinutes,
                recurrenceType = result.recurrenceType,
                recurrenceInterval = result.recurrenceInterval,
                recurrenceWeekdaysMask = result.recurrenceWeekdaysMask,
                recurrenceSpawned = if (existing.recurrenceType != result.recurrenceType && !existing.isCompleted) false else existing.recurrenceSpawned
            ) ?: TaskEntity(
                title = result.title,
                date = result.date,
                createdAt = now,
                priority = result.priority,
                dueMinuteOfDay = dueMinute,
                notes = result.notes,
                parentTaskId = parentTaskId,
                estimatedMinutes = result.estimatedMinutes,
                recurrenceType = result.recurrenceType,
                recurrenceInterval = result.recurrenceInterval,
                recurrenceWeekdaysMask = result.recurrenceWeekdaysMask
            )
            val savedId = repository.saveTask(toSave)
            result.newSubtasks.forEach { subTitle ->
                repository.saveTask(
                    TaskEntity(
                        title = subTitle.trim(),
                        date = result.date,
                        createdAt = now,
                        parentTaskId = savedId
                    )
                )
            }
            repository.replaceTaskReminders(savedId, result.reminders)
        }
    }

    fun addSubtask(parent: TaskEntity, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.saveTask(
                TaskEntity(
                    title = trimmed,
                    date = parent.date,
                    createdAt = System.currentTimeMillis(),
                    parentTaskId = parent.id
                )
            )
        }
    }

    fun postponeTask(task: TaskEntity, newEpochDay: Long) {
        viewModelScope.launch {
            repository.updateTask(task.copy(date = newEpochDay, originalDate = task.originalDate ?: task.date))
        }
    }

    // Deshacer un movimiento: vuelve a escribir la tarea tal y como estaba
    fun restoreTaskState(oldTask: TaskEntity) {
        viewModelScope.launch { repository.updateTask(oldTask) }
    }

    fun toggleTaskCompletion(task: TaskEntity) {
        viewModelScope.launch { repository.setCompleted(task, !task.isCompleted) }
    }

    fun completeWithSubtasks(task: TaskEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.getSubtasksSync(task.id).filter { !it.isCompleted }.forEach {
                repository.updateTask(it.copy(isCompleted = true, completedAt = now))
            }
            repository.setCompleted(task, true)
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch { repository.softDeleteTask(taskId) }
    }

    fun restoreTask(taskId: Long) {
        viewModelScope.launch { repository.restoreTask(taskId) }
    }

    fun reorderTasks(tasks: List<TaskEntity>) {
        viewModelScope.launch { repository.updateSortOrders(tasks) }
    }
}
