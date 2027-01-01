package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskOrder
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * El proyecto como texto plano para pegarlo en otro lado: primero los subproyectos y
 * después las tareas, en una lista numerada (`1.`, `1.1.`…) con casillas `[ ]` / `[x]`.
 * Las tareas van pendientes primero (por prioridad y antigüedad) y las hechas al final.
 */
object ProjectShare {
    private val fecha = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun text(projectId: String, projects: List<Project>, tasks: List<Task>): String {
        val root = projects.firstOrNull { it.id == projectId } ?: return ""
        val childrenByParent = projects.groupBy { it.parentId }
        val tasksByProject = tasks.groupBy { it.projectId }
        val lines = mutableListOf(root.title)

        fun visit(project: Project, prefix: String, depth: Int, visited: Set<String>) {
            val indent = "   ".repeat(depth)
            var n = 0
            childrenByParent[project.id].orEmpty()
                .filter { it.id !in visited }
                .sortedWith(ProjectTree.byPriority)
                .forEach { child ->
                    n++
                    val status = if (child.status.isClosed) " (${child.status.storedValue})" else ""
                    lines += "$indent$prefix$n. ${child.title}$status"
                    visit(child, "$prefix$n.", depth + 1, visited + project.id)
                }
            val own = tasksByProject[project.id].orEmpty()
            (own.filter { !it.done }.sortedWith(TaskOrder) + own.filter { it.done }.sortedWith(TaskOrder))
                .forEach { task ->
                    n++
                    val mark = if (task.done) "[x]" else "[ ]"
                    val due = task.dueDate?.takeIf { !task.done }?.let { " — vence ${it.format(fecha)}" }.orEmpty()
                    lines += "$indent$prefix$n. $mark ${task.title}$due"
                }
        }
        visit(root, "", 0, emptySet())
        return lines.joinToString("\n")
    }
}
