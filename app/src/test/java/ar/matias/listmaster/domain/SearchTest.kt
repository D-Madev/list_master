package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.AppData
import ar.matias.listmaster.domain.model.ListItem
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {

    private val base = Instant.parse("2026-12-07T12:00:00Z")

    private val project = Project(
        id = "p1",
        title = "Diseño Web",
        status = ProjectStatus.ACTIVE,
        parentId = null,
        priority = null,
        createdAt = base,
        updatedAt = base,
    )

    private val task = Task(
        id = "t1",
        title = "Revisar señal",
        done = false,
        projectId = "p1",
        dueDate = null,
        createdAt = base,
        updatedAt = base,
    )

    private val list = TaskList(
        id = "l1",
        title = "Compras",
        projectId = null,
        parentId = null,
        position = 0,
        createdAt = base,
        updatedAt = base,
        items = listOf(ListItem(id = "i1", title = "Leche", done = false, position = 0)),
    )

    private val data = AppData(
        projects = listOf(project),
        tasks = listOf(task),
        lists = listOf(list),
    )

    @Test
    fun `busca proyectos sin importar acentos ni mayusculas`() {
        val result = buildSearchResults(data, "DISENO")

        assertEquals(SearchKind.PROJECT, result.single().kind)
        assertEquals("p1", result.single().id)
    }

    @Test
    fun `encuentra tareas e items con su camino`() {
        assertEquals(SearchKind.TASK, buildSearchResults(data, "senal").single().kind)
        assertEquals(SearchKind.ITEM, buildSearchResults(data, "leche").single().kind)
    }

    @Test
    fun `el resaltado conserva las posiciones del texto original`() {
        val ranges = matchRanges("Diseño Web", "diseno")

        assertEquals(0 until 6, ranges.single())
    }

    @Test
    fun `sin consulta no devuelve nada`() {
        assertTrue(buildSearchResults(data, "   ").isEmpty())
    }

    @Test
    fun `el indice reutilizable encuentra lo mismo en consultas sucesivas`() {
        val index = buildSearchIndex(data)

        assertEquals(SearchKind.PROJECT, index.search("diseno").single().kind)
        assertEquals(SearchKind.TASK, index.search("senal").single().kind)
        assertEquals(SearchKind.ITEM, index.search("leche").single().kind)
        assertTrue(index.search("   ").isEmpty())
    }
}
