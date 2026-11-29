package com.example.taskflow.domain

import com.example.taskflow.data.entities.ProjectEntity
import com.example.taskflow.data.entities.TaskEntity

data class OverdueItem(val taskId: Long, val title: String, val day: Long)

data class OverdueGroup(
    val projectId: Long,
    val projectName: String,
    val advanced: Boolean,
    val items: List<OverdueItem>
)

// Tareas de proyecto pendientes con fecha anterior a hoy, agrupadas por proyecto.
// Solo proyectos activos con seguimiento dinamico: partes en simples, celdas en avanzados.
fun overdueProjectGroups(tasks: List<TaskEntity>, projects: List<ProjectEntity>, today: Long): List<OverdueGroup> {
    val valid = projects
        .filter {
            it.deletedAt == null && !it.isTemplate && it.status == ProjectStatus.ACTIVE &&
                effectiveTrackingMode(it.trackingMode) == TrackingMode.DYNAMIC
        }
        .sortedBy { it.id }
    val byProject = tasks
        .filter { t ->
            val d = t.date
            t.projectKey != null && d != null && d < today && !t.isCompleted && t.deletedAt == null &&
                t.projectNodeId != null && t.projectId != null && t.parentTaskId == null
        }
        .groupBy { it.projectId ?: 0L }
    val out = ArrayList<OverdueGroup>()
    for (project in valid) {
        val advanced = effectiveProjectKind(project.kind) == ProjectKind.ADVANCED
        val items = byProject[project.id].orEmpty()
            .filter { t ->
                val key = t.projectKey ?: ""
                if (advanced) isProjectCellKey(key) else isProjectPartKey(key)
            }
            .sortedWith(compareBy<TaskEntity>({ it.date ?: 0L }, { it.id }))
            .map { OverdueItem(it.id, it.title, it.date ?: 0L) }
        if (items.isNotEmpty()) out.add(OverdueGroup(project.id, project.name, advanced, items))
    }
    return out
}

// Replanificar un proyecto avanzado: las celdas atrasadas pasan a hoy, hoy+1, ... (una por cada
// dia atrasado distinto, conservando su orden) y las celdas de hoy en adelante se desplazan ese numero de dias.
fun pushCells(
    cells: Set<Pair<Long, Long>>,
    overdue: Set<Pair<Long, Long>>,
    today: Long
): Set<Pair<Long, Long>> {
    if (overdue.isEmpty()) return cells
    val dayIndex = overdue.map { it.second }.distinct().sorted().withIndex().associate { it.value to it.index }
    val shift = dayIndex.size.toLong()
    val out = HashSet<Pair<Long, Long>>()
    for (c in cells) {
        if (c in overdue) {
            out.add(Pair(c.first, today + dayIndex.getValue(c.second)))
        } else if (c.second >= today) {
            out.add(Pair(c.first, c.second + shift))
        } else {
            out.add(c)
        }
    }
    return out
}
