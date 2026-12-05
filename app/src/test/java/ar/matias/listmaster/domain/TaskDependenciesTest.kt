package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.Task
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDependenciesTest {

    private val base = Instant.parse("2026-10-29T12:00:00Z")

    private fun task(
        id: String,
        done: Boolean = false,
        dependsOn: String? = null,
    ) = Task(
        id = id,
        title = "Tarea $id",
        done = done,
        projectId = "project",
        dueDate = null,
        createdAt = base,
        updatedAt = base,
        dependsOn = dependsOn,
    )

    @Test
    fun `una tarea espera a que la dependencia este hecha`() {
        val previous = task("a")
        val current = task("b", dependsOn = "a")

        assertEquals(previous, TaskDependencies.blockedBy(current, listOf(previous, current)))
        assertTrue(TaskDependencies.isBlocked(current, listOf(previous, current)))

        val done = previous.copy(done = true)
        assertNull(TaskDependencies.blockedBy(current, listOf(done, current)))
        assertFalse(TaskDependencies.isBlocked(current, listOf(done, current)))
    }

    @Test
    fun `una tarea hecha no queda bloqueada`() {
        val previous = task("a")
        val current = task("b", done = true, dependsOn = "a")
        assertNull(TaskDependencies.blockedBy(current, listOf(previous, current)))
    }

    @Test
    fun `una dependencia que ya no existe deja de bloquear`() {
        val current = task("b", dependsOn = "borrada")
        assertNull(TaskDependencies.blockedBy(current, listOf(current)))
    }

    @Test
    fun `detecta el circulo directo y el indirecto`() {
        val chain = listOf(
            task("a"),
            task("b", dependsOn = "a"),
            task("c", dependsOn = "b"),
        )
        // a -> b -> c; hacer que a dependa de c cierra el círculo.
        assertTrue(TaskDependencies.wouldCreateCycle("a", "c", chain))
        // a -> b ya es un círculo porque b depende de a.
        assertTrue(TaskDependencies.wouldCreateCycle("a", "b", chain))
        assertTrue(TaskDependencies.wouldCreateCycle("a", "a", chain))
        // c -> a solo reemplaza su dependencia y no forma círculo.
        assertFalse(TaskDependencies.wouldCreateCycle("c", "a", chain))
        assertFalse(TaskDependencies.wouldCreateCycle(null, "a", chain))
        assertFalse(TaskDependencies.wouldCreateCycle("a", null, chain))
    }

    @Test
    fun `un circulo que ya existe en los datos se detecta`() {
        val tasks = listOf(
            task("a", dependsOn = "c"),
            task("b", dependsOn = "a"),
            task("c", dependsOn = "b"),
        )
        assertTrue(TaskDependencies.wouldCreateCycle("a", "b", tasks))
    }

    @Test
    fun `limpia solo las dependencias huerfanas`() {
        val tasks = listOf(
            task("a"),
            task("b", dependsOn = "a"),
            task("c", dependsOn = "borrada"),
        )
        val clean = TaskDependencies.clearMissing(tasks)
        assertEquals("a", clean.single { it.id == "b" }.dependsOn)
        assertNull(clean.single { it.id == "c" }.dependsOn)
    }
}
