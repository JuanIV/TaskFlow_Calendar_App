package com.example.taskflow.domain

import com.example.taskflow.data.entities.RoutineEntity
import com.example.taskflow.data.entities.RoutineTaskCompletionEntity
import com.example.taskflow.data.entities.RoutineTaskEntity

// Dias (desde hoy) en los que una rutina visible como tarea aparece en Tareas
const val ROUTINE_TASK_DAYS = 28

// Fila virtual de una rutina en un dia concreto
data class RoutineTaskItem(
    val routineId: Long,
    val name: String,
    val day: Long,
    val minute: Int,
    val done: Boolean,
    // Tareas obligatorias de la rutina ese dia (todas si no hay obligatorias)
    val taskIds: List<Long>
)

// Filas virtuales de las rutinas con showAsTask, para hoy y los 27 dias siguientes.
// Solo salen los dias en que la rutina aplica y tiene alguna tarea ese dia.
fun routineTaskItems(
    routines: List<RoutineEntity>,
    tasks: List<RoutineTaskEntity>,
    completions: List<RoutineTaskCompletionEntity>,
    today: Long
): List<RoutineTaskItem> {
    val doneSet = completions.map { Pair(it.routineTaskId, it.date) }.toSet()
    val tasksByRoutine = tasks.filter { it.deletedAtEpochDay == null }.groupBy { it.routineId }
    val out = ArrayList<RoutineTaskItem>()
    for (routine in routines) {
        if (!routine.showAsTask) continue
        val routineTasks = tasksByRoutine[routine.id].orEmpty()
        for (offset in 0 until ROUTINE_TASK_DAYS) {
            val day = today + offset
            if (!routineAppliesOn(routine, day)) continue
            val applicable = routineTasks.filter { taskAppliesOn(it, day) }
            val mandatory = applicable.filter { !it.isOptional }
            val required = if (mandatory.isEmpty()) applicable else mandatory
            if (required.isEmpty()) continue
            val done = required.all { Pair(it.id, day) in doneSet }
            out.add(RoutineTaskItem(routine.id, routine.name, day, routine.startMinuteOfDay, done, required.map { it.id }))
        }
    }
    return out.sortedWith(compareBy<RoutineTaskItem>({ it.day }, { it.minute }, { it.routineId }))
}
