package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskOrder
import java.time.LocalDate

enum class AgendaBucket { OVERDUE, TODAY, TOMORROW, THIS_WEEK, LATER }

data class AgendaSection(val bucket: AgendaBucket, val tasks: List<Task>)

/** Las tareas con fecha agrupadas por cuándo vencen. Sin fecha no entran. */
object Agenda {

    fun bucketOf(date: LocalDate, today: LocalDate): AgendaBucket = when {
        date.isBefore(today) -> AgendaBucket.OVERDUE
        date == today -> AgendaBucket.TODAY
        date == today.plusDays(1) -> AgendaBucket.TOMORROW
        !date.isAfter(today.plusDays(7)) -> AgendaBucket.THIS_WEEK
        else -> AgendaBucket.LATER
    }

    /**
     * [extraDoneIds]: tareas recién hechas que siguen a la vista un instante (la animación
     * de completar). Los proyectos Terminados o Cancelados no aportan tareas.
     */
    fun sections(
        tasks: List<Task>,
        projects: List<Project>,
        today: LocalDate,
        extraDoneIds: Set<String> = emptySet(),
    ): List<AgendaSection> {
        val closed = projects.filter { it.status.isClosed }.map { it.id }.toSet()
        val byBucket = tasks
            .filter { it.dueDate != null && (!it.done || it.id in extraDoneIds) && it.projectId !in closed }
            .groupBy { bucketOf(it.dueDate!!, today) }
        return AgendaBucket.entries.mapNotNull { bucket ->
            val list = byBucket[bucket] ?: return@mapNotNull null
            AgendaSection(bucket, list.sortedWith(compareBy<Task>({ it.dueDate }).then(TaskOrder)))
        }
    }
}
