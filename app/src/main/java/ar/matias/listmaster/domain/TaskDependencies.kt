package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList

/** De qué tipo es lo que mantiene bloqueada a una tarea. */
enum class BlockerKind { TASK, PROJECT, LIST }

/** Lo que impide completar una tarea: otra tarea, un proyecto o una lista. */
data class TaskBlocker(
    val kind: BlockerKind,
    val id: String,
    val title: String,
) {
    /** Texto para los errores de repositorio y avisos. */
    fun message(): String = when (kind) {
        BlockerKind.PROJECT -> "Se habilita cuando marcás Terminado el proyecto «$title»."
        BlockerKind.LIST -> "Se habilita cuando completás todos los ítems de «$title»."
        BlockerKind.TASK -> "Se habilita cuando completás «$title»."
    }
}

/**
 * Reglas de las dependencias de tareas. Una tarea puede depender de otra de
 * cualquier proyecto o lista, de un proyecto que debe estar Terminado o de una
 * lista cuyos ítems deben estar todos hechos. Mientras falte, queda bloqueada.
 */
object TaskDependencies {

    /** Lo que bloquea a [task], si existe y todavía falta. */
    fun blockedBy(
        task: Task?,
        tasks: List<Task>,
        projects: List<Project> = emptyList(),
        lists: List<TaskList> = emptyList(),
    ): TaskBlocker? {
        if (task == null || task.done) return null

        val taskId = task.dependsOn
        if (taskId != null) {
            val dependency = tasks.firstOrNull { it.id == taskId }
            if (dependency != null && !dependency.done) {
                return TaskBlocker(BlockerKind.TASK, dependency.id, dependency.title)
            }
        }

        val projectId = task.dependsOnProject
        if (projectId != null) {
            val project = projects.firstOrNull { it.id == projectId }
            if (project != null && project.status != ProjectStatus.DONE) {
                return TaskBlocker(BlockerKind.PROJECT, project.id, project.title)
            }
        }

        val listId = task.dependsOnList
        if (listId != null) {
            val list = lists.firstOrNull { it.id == listId }
            if (list != null && !listIsComplete(list, lists)) {
                return TaskBlocker(BlockerKind.LIST, list.id, list.title)
            }
        }
        return null
    }

    fun isBlocked(
        task: Task?,
        tasks: List<Task>,
        projects: List<Project> = emptyList(),
        lists: List<TaskList> = emptyList(),
    ): Boolean = blockedBy(task, tasks, projects, lists) != null

    /** Una lista está completa si tiene ítems y todos (incluidas sublistas) están hechos. */
    fun listIsComplete(list: TaskList, lists: List<TaskList>): Boolean {
        val ids = ListTree.subtreeIds(list.id, lists)
        val subtree = lists.filter { it.id in ids }
        var total = 0
        var done = 0
        subtree.forEach { candidate ->
            total += candidate.items.size
            done += candidate.items.count { it.done }
        }
        return total > 0 && done == total
    }

    /**
     * Evita que dos tareas se dependan en círculo. [taskId] es null al crear
     * una tarea nueva, que todavía no puede ser dependencia de nadie.
     */
    fun wouldCreateCycle(taskId: String?, dependencyId: String?, tasks: List<Task>): Boolean {
        if (dependencyId == null) return false
        if (taskId != null && taskId == dependencyId) return true
        val index = tasks.associateBy { it.id }
        var current = index[dependencyId] ?: return false
        val visited = mutableSetOf<String>()

        while (true) {
            if (taskId != null && current.id == taskId) return true
            if (!visited.add(current.id)) return true
            val nextId = current.dependsOn ?: return false
            current = index[nextId] ?: return false
        }
    }

    /**
     * Las dependencias que apuntan a algo que ya no existe dejan de bloquear.
     * Si no se pasan proyectos o listas, esos campos no se tocan.
     */
    fun clearMissing(
        tasks: List<Task>,
        projects: List<Project>? = null,
        lists: List<TaskList>? = null,
    ): List<Task> {
        val taskIds = tasks.mapTo(mutableSetOf()) { it.id }
        val projectIds = projects?.mapTo(mutableSetOf()) { it.id }
        val listIds = lists?.mapTo(mutableSetOf()) { it.id }
        return tasks.map { task ->
            var clean = task
            if (clean.dependsOn != null && clean.dependsOn !in taskIds) {
                clean = clean.copy(dependsOn = null)
            }
            if (projectIds != null && clean.dependsOnProject != null &&
                clean.dependsOnProject !in projectIds
            ) {
                clean = clean.copy(dependsOnProject = null)
            }
            if (listIds != null && clean.dependsOnList != null &&
                clean.dependsOnList !in listIds
            ) {
                clean = clean.copy(dependsOnList = null)
            }
            clean
        }
    }
}
