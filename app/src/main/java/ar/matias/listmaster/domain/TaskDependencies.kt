package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.Task

/**
 * Reglas de las dependencias entre tareas. Una tarea puede depender de otra de
 * cualquier proyecto o lista, pero no puede formar un círculo. Mientras la
 * tarea previa no esté hecha, la dependiente queda bloqueada.
 */
object TaskDependencies {

    /** La tarea que bloquea a [task], si existe y todavía no está hecha. */
    fun blockedBy(task: Task?, tasks: List<Task>): Task? {
        if (task == null || task.done) return null
        val dependencyId = task.dependsOn ?: return null
        val dependency = tasks.firstOrNull { it.id == dependencyId } ?: return null
        return dependency.takeUnless { it.done }
    }

    fun isBlocked(task: Task?, tasks: List<Task>): Boolean = blockedBy(task, tasks) != null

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

    /** Las dependencias que apuntan a una tarea que ya no existe dejan de bloquear. */
    fun clearMissing(tasks: List<Task>): List<Task> {
        val ids = tasks.mapTo(mutableSetOf()) { it.id }
        return tasks.map { task ->
            if (task.dependsOn != null && task.dependsOn !in ids) {
                task.copy(dependsOn = null)
            } else {
                task
            }
        }
    }
}
