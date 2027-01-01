package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.Task
import java.time.LocalDate
import java.time.ZonedDateTime

/** Qué avisar y cuándo. Sin Android: lo arma el receptor de la alarma. */
object Reminders {
    data class Summary(val overdue: List<Task>, val today: List<Task>) {
        val isEmpty: Boolean get() = overdue.isEmpty() && today.isEmpty()
        val total: Int get() = overdue.size + today.size
    }

    fun summary(tasks: List<Task>, projects: List<Project>, today: LocalDate): Summary {
        val sections = Agenda.sections(tasks, projects, today).associateBy { it.bucket }
        return Summary(
            overdue = sections[AgendaBucket.OVERDUE]?.tasks.orEmpty(),
            today = sections[AgendaBucket.TODAY]?.tasks.orEmpty(),
        )
    }

    /** La próxima vez que el reloj marca [hour]:[minute], siempre en el futuro. */
    fun nextTrigger(now: ZonedDateTime, hour: Int, minute: Int): ZonedDateTime {
        val hoy = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        return if (hoy.isAfter(now)) hoy else hoy.plusDays(1)
    }

    fun minutesOfDay(hour: Int, minute: Int): Int = hour * 60 + minute
}

/** Texto del aviso: título corto y el detalle con las primeras tareas. */
object ReminderText {
    private const val MAX_LISTED = 5

    fun title(summary: Reminders.Summary): String {
        val hoy = summary.today.size
        val atrasadas = summary.overdue.size
        return when {
            hoy > 0 && atrasadas > 0 ->
                "Hoy: $hoy ${plural(hoy, "tarea", "tareas")} · $atrasadas ${plural(atrasadas, "atrasada", "atrasadas")}"
            hoy > 0 -> "Hoy tenés $hoy ${plural(hoy, "tarea", "tareas")}"
            else -> "$atrasadas ${plural(atrasadas, "tarea atrasada", "tareas atrasadas")}"
        }
    }

    fun body(summary: Reminders.Summary): String {
        val all = summary.today + summary.overdue
        val lines = all.take(MAX_LISTED).map { "• ${it.title}" }
        val resto = all.size - lines.size
        return (lines + if (resto > 0) listOf("y $resto más") else emptyList()).joinToString("\n")
    }

    private fun plural(n: Int, uno: String, varios: String) = if (n == 1) uno else varios
}
