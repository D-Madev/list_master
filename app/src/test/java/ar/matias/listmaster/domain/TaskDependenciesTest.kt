package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.ListItem
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList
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
        dependsOnProject: String? = null,
        dependsOnList: String? = null,
    ) = Task(
        id = id,
        title = "Tarea $id",
        done = done,
        projectId = "project",
        dueDate = null,
        createdAt = base,
        updatedAt = base,
        dependsOn = dependsOn,
        dependsOnProject = dependsOnProject,
        dependsOnList = dependsOnList,
    )

    private fun project(
        id: String,
        title: String = "Proyecto $id",
        status: ProjectStatus = ProjectStatus.ACTIVE,
    ) = Project(
        id = id,
        title = title,
        status = status,
        parentId = null,
        priority = null,
        createdAt = base,
        updatedAt = base,
    )

    private fun list(
        id: String,
        title: String = "Lista $id",
        items: List<ListItem> = emptyList(),
        parentId: String? = null,
    ) = TaskList(
        id = id,
        title = title,
        projectId = null,
        parentId = parentId,
        createdAt = base,
        updatedAt = base,
        items = items,
    )

    private fun item(id: String, done: Boolean) = ListItem(
        id = id,
        title = "Ítem $id",
        done = done,
        position = 0,
    )

    @Test
    fun `una tarea espera a que la dependencia este hecha`() {
        val previous = task("a")
        val current = task("b", dependsOn = "a")

        assertEquals(
            TaskBlocker(BlockerKind.TASK, "a", "Tarea a"),
            TaskDependencies.blockedBy(current, listOf(previous, current)),
        )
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
    fun `un proyecto bloquea salvo que este terminado`() {
        val projects = listOf(
            project("activo", "Casa", ProjectStatus.ACTIVE),
            project("hecho", "Viejo", ProjectStatus.DONE),
            project("cancelado", "Cancelado", ProjectStatus.CANCELLED),
        )

        val blocked = task("b", dependsOnProject = "activo")
        val blocker = TaskDependencies.blockedBy(blocked, listOf(blocked), projects)
        assertEquals(TaskBlocker(BlockerKind.PROJECT, "activo", "Casa"), blocker)
        assertTrue(blocker!!.message().contains("Terminado"))
        assertTrue(blocker.message().contains("Casa"))

        assertNull(
            TaskDependencies.blockedBy(
                task("c", dependsOnProject = "hecho"),
                listOf(task("c")),
                projects,
            ),
        )
        // Sólo Terminado habilita; Cancelado sigue bloqueando.
        assertEquals(
            BlockerKind.PROJECT,
            TaskDependencies.blockedBy(
                task("d", dependsOnProject = "cancelado"),
                listOf(task("d")),
                projects,
            )?.kind,
        )
        // Proyecto eliminado: la dependencia no bloquea.
        assertNull(
            TaskDependencies.blockedBy(
                task("e", dependsOnProject = "borrado"),
                listOf(task("e")),
                projects,
            ),
        )
        // Una tarea hecha nunca se muestra bloqueada.
        assertNull(
            TaskDependencies.blockedBy(
                task("f", done = true, dependsOnProject = "activo"),
                listOf(task("f", done = true)),
                projects,
            ),
        )
    }

    @Test
    fun `una lista bloquea si esta vacia o incompleta y se libera completa`() {
        val lists = listOf(
            list(
                "compras",
                "Compras",
                listOf(item("pan", true), item("leche", false)),
            ),
            list("vacia", "Vacía"),
        )

        val blocked = task("b", dependsOnList = "compras")
        val blocker = TaskDependencies.blockedBy(blocked, listOf(blocked), lists = lists)
        assertEquals(TaskBlocker(BlockerKind.LIST, "compras", "Compras"), blocker)
        assertTrue(blocker!!.message().contains("completás todos"))

        assertEquals(
            BlockerKind.LIST,
            TaskDependencies.blockedBy(
                task("c", dependsOnList = "vacia"),
                listOf(task("c")),
                lists = lists,
            )?.kind,
        )

        val complete = lists.map { candidate ->
            if (candidate.id == "compras") {
                candidate.copy(items = candidate.items.map { it.copy(done = true) })
            } else {
                candidate
            }
        }
        assertNull(TaskDependencies.blockedBy(blocked, listOf(blocked), lists = complete))
        // Lista eliminada: no bloquea.
        assertNull(
            TaskDependencies.blockedBy(
                task("d", dependsOnList = "borrada"),
                listOf(task("d")),
                lists = lists,
            ),
        )
    }

    @Test
    fun `la lista cuenta tambien los items de sus sublistas`() {
        val lists = listOf(
            list("madre", "Madre", listOf(item("a", true))),
            list("hija", "Hija", listOf(item("b", false)), parentId = "madre"),
        )
        assertFalse(TaskDependencies.listIsComplete(lists[0], lists))
        assertFalse(TaskDependencies.listIsComplete(lists[1], lists))

        val completeChild = lists.map { candidate ->
            if (candidate.id == "hija") {
                candidate.copy(items = candidate.items.map { it.copy(done = true) })
            } else {
                candidate
            }
        }
        assertTrue(TaskDependencies.listIsComplete(completeChild[0], completeChild))
        assertTrue(TaskDependencies.listIsComplete(completeChild[1], completeChild))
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
            task("d", dependsOnProject = "p1", dependsOnList = "l1"),
        )
        val clean = TaskDependencies.clearMissing(
            tasks,
            projects = listOf(project("p1")),
            lists = listOf(list("l1")),
        )
        assertEquals("a", clean.single { it.id == "b" }.dependsOn)
        assertNull(clean.single { it.id == "c" }.dependsOn)
        assertEquals("p1", clean.single { it.id == "d" }.dependsOnProject)
        assertEquals("l1", clean.single { it.id == "d" }.dependsOnList)

        val missing = TaskDependencies.clearMissing(
            tasks,
            projects = emptyList(),
            lists = emptyList(),
        )
        assertNull(missing.single { it.id == "d" }.dependsOnProject)
        assertNull(missing.single { it.id == "d" }.dependsOnList)
        // Sin proyectos/listas pasadas, esos campos no se tocan (compatibilidad).
        val untouched = TaskDependencies.clearMissing(tasks)
        assertEquals("p1", untouched.single { it.id == "d" }.dependsOnProject)
        assertEquals("l1", untouched.single { it.id == "d" }.dependsOnList)
    }
}
