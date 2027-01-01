package ar.matias.listmaster.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.matias.listmaster.data.local.ListMasterDatabase
import ar.matias.listmaster.domain.model.AppData
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.TaskState
import ar.matias.listmaster.domain.model.TrashKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RepositoryTest {

    private lateinit var db: ListMasterDatabase
    private lateinit var repository: ListMasterRepository
    private var clock: Instant = Instant.parse("2026-10-29T12:00:00Z")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ListMasterDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ListMasterRepository(db) { clock }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun tick() {
        clock = clock.plusSeconds(1)
    }

    @Test
    fun `borrar un proyecto arrastra el arbol y suelta las listas`() = runBlocking {
        val root = repository.createProject("Diseño Web")
        tick()
        val child = repository.createProject("Identidad", parentId = root)
        tick()
        repository.createTask(child, "Definir la paleta", LocalDate.parse("2026-11-05"))
        tick()
        val list = repository.createList("Compras", projectId = child)
        tick()
        repository.addListItem(list, "Leche")

        repository.deleteProject(root)

        val data = repository.snapshot()
        assertTrue(data.projects.isEmpty())
        assertTrue(data.tasks.isEmpty())
        assertEquals(1, data.lists.size)
        assertNull(data.lists.single().projectId)
        assertEquals(1, data.lists.single().items.size)
    }

    @Test
    fun `borrar devuelve el id de la papelera para poder deshacer`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val task = repository.createTask(project, "Llamar", dueDate = null)

        val trashId = repository.deleteTask(task)
        assertEquals(repository.snapshot().trash.single().id, trashId)
        assertNull(repository.deleteTask(task)) // ya no existe: nada que deshacer

        repository.restoreTrashEntry(trashId!!)
        assertEquals(listOf("Llamar"), repository.snapshot().tasks.map { it.title })

        val projectTrash = repository.deleteProject(project)
        repository.restoreTrashEntry(projectTrash!!)
        assertEquals(listOf("Proyecto"), repository.snapshot().projects.map { it.title })
    }

    @Test
    fun `borrar una tarea la guarda en la papelera y se puede restaurar`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val task = repository.createTask(project, "Llamar al plomero", dueDate = null)

        repository.deleteTask(task)

        val afterDelete = repository.snapshot()
        assertTrue(afterDelete.tasks.isEmpty())
        assertEquals(1, afterDelete.trash.size)
        assertEquals(TrashKind.TASK, afterDelete.trash.single().kind)
        assertEquals("Llamar al plomero", afterDelete.trash.single().title)

        repository.restoreTrashEntry(afterDelete.trash.single().id)

        val restored = repository.snapshot()
        assertEquals(listOf("Llamar al plomero"), restored.tasks.map { it.title })
        assertTrue(restored.trash.isEmpty())
    }

    @Test
    fun `restaurar un proyecto devuelve su arbol, tareas y listas vinculadas`() = runBlocking {
        val root = repository.createProject("Casa")
        tick()
        val child = repository.createProject("Cocina", parentId = root)
        tick()
        repository.createTask(child, "Cambiar la canilla", dueDate = null)
        tick()
        val list = repository.createList("Compras", projectId = child)
        tick()
        repository.addListItem(list, "Pintura")

        repository.deleteProject(root)
        val entry = repository.snapshot().trash.single()
        assertEquals(TrashKind.PROJECT, entry.kind)

        repository.restoreTrashEntry(entry.id)

        val restored = repository.snapshot()
        assertEquals(listOf("Casa", "Cocina"), restored.projects.map { it.title })
        val cocina = restored.projects.first { it.title == "Cocina" }
        assertEquals("Casa", restored.projects.first { it.id == cocina.parentId }.title)
        assertEquals(listOf("Cambiar la canilla"), restored.tasks.map { it.title })
        // La papelera guarda qué listas estaban vinculadas al árbol; al
        // restaurar vuelven al proyecto raíz, igual que en la PWA.
        assertEquals(root, restored.lists.single().projectId)
        assertEquals(listOf("Pintura"), restored.lists.single().items.map { it.title })
        assertTrue(restored.trash.isEmpty())
    }

    @Test
    fun `vaciar la papelera borra todo sin tocar los datos`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val task = repository.createTask(project, "Tarea", dueDate = null)
        repository.deleteTask(task)

        repository.emptyTrash()

        val data = repository.snapshot()
        assertEquals(listOf("Proyecto"), data.projects.map { it.title })
        assertTrue(data.tasks.isEmpty())
        assertTrue(data.trash.isEmpty())
    }

    @Test
    fun `el orden de creacion se conserva`() = runBlocking {
        val first = repository.createProject("Primero")
        tick()
        val second = repository.createProject("Segundo")
        tick()
        repository.createProject("Tercero")

        val projects = repository.snapshot().projects
        assertEquals(listOf(first, second), projects.take(2).map { it.id })
        assertEquals(listOf("Primero", "Segundo", "Tercero"), projects.map { it.title })
    }

    @Test
    fun `no permite un cuarto nivel de subproyectos`() = runBlocking {
        val level1 = repository.createProject("Nivel 1")
        tick()
        val level2 = repository.createProject("Nivel 2", parentId = level1)
        tick()
        val level3 = repository.createProject("Nivel 3", parentId = level2)
        tick()
        val level4 = repository.createProject("Nivel 4", parentId = level3)
        tick()

        // level4 ya está en el tercer nivel de subproyectos: no admite hijos.
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.createProject("Nivel 5", parentId = level4) }
        }
        Unit
    }

    @Test
    fun `valida titulos vacios y largos`() = runBlocking {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.createProject("   ") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.createProject("a".repeat(121)) }
        }

        val id = repository.createProject("  Con espacios  ")
        assertEquals("Con espacios", repository.snapshot().projects.single().title)
        assertTrue(id.isNotBlank())
    }

    @Test
    fun `marcar una tarea actualiza el progreso y la fecha`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val task = repository.createTask(project, "Tarea", LocalDate.parse("2026-11-05"))
        tick()
        repository.setTaskDone(task, true)

        val saved = repository.snapshot().tasks.single()
        assertTrue(saved.done)
        assertEquals(LocalDate.parse("2026-11-05"), saved.dueDate)
    }

    @Test
    fun `la ubicacion se guarda y se puede cambiar`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val task = repository.createTask(
            project,
            "Comprar filtros",
            null,
            location = "Ferretería",
        )
        assertEquals("Ferretería", repository.snapshot().tasks.single().location)

        tick()
        repository.updateTask(task, "Comprar filtros", null, location = "Casa")
        assertEquals("Casa", repository.snapshot().tasks.single().location)

        tick()
        repository.updateTask(task, "Comprar filtros", null)
        assertEquals("", repository.snapshot().tasks.single().location)
    }

    @Test
    fun `mover una tarea conserva sus datos y cambia solo el proyecto`() = runBlocking {
        val origin = repository.createProject("Área")
        tick()
        val target = repository.createProject("Proyecto específico")
        tick()
        val task = repository.createTask(
            origin,
            "Definir la paleta",
            LocalDate.parse("2026-11-05"),
            description = "Notas",
            priority = Priority.HIGH,
        )
        tick()
        repository.setTaskDone(task, true)
        tick()

        repository.updateTask(
            task,
            "Definir la paleta",
            LocalDate.parse("2026-11-05"),
            description = "Notas",
            priority = Priority.HIGH,
            newProjectId = target,
        )

        val moved = repository.snapshot().tasks.single()
        assertEquals(target, moved.projectId)
        assertEquals("Definir la paleta", moved.title)
        assertEquals(LocalDate.parse("2026-11-05"), moved.dueDate)
        assertEquals("Notas", moved.description)
        assertEquals(Priority.HIGH, moved.priority)
        assertTrue(moved.done)
        assertEquals(clock, moved.updatedAt)
    }

    @Test
    fun `mover una tarea a un proyecto inexistente falla y no la toca`() = runBlocking {
        val origin = repository.createProject("Área")
        tick()
        val task = repository.createTask(origin, "Tarea", null)
        tick()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.updateTask(task, "Tarea", null, newProjectId = "no-existe")
            }
        }

        assertEquals(origin, repository.snapshot().tasks.single().projectId)
    }

    @Test
    fun `los items de lista conservan el orden y se pueden marcar`() = runBlocking {
        val list = repository.createList("Compras", projectId = null)
        repository.addListItem(list, "Leche")
        tick()
        repository.addListItem(list, "Pan")
        tick()
        repository.addListItem(list, "Café")

        val items = repository.snapshot().lists.single().items
        assertEquals(listOf("Leche", "Pan", "Café"), items.map { it.title })
        assertEquals(listOf(0, 1, 2), items.map { it.position })

        repository.setListItemDone(items[1].id, true)
        assertTrue(repository.snapshot().lists.single().items[1].done)
    }

    @Test
    fun `un item se puede mover al final de una sublista`() = runBlocking {
        val root = repository.createList("Compras", projectId = null)
        tick()
        val item = repository.addListItem(root, "Leche")
        repository.addListItem(root, "Pan")
        tick()
        val sublist = repository.createList("Verdulería", projectId = null, parentId = root)
        tick()
        repository.addListItem(sublist, "Tomate")

        repository.moveItemToList(item, sublist)

        val lists = repository.snapshot().lists
        val rootList = lists.first { it.id == root }
        val sub = lists.first { it.id == sublist }
        assertEquals(listOf("Pan"), rootList.items.map { it.title })
        assertEquals(listOf("Tomate", "Leche"), sub.items.map { it.title })
        assertEquals(listOf(0, 1), sub.items.map { it.position })
    }

    @Test
    fun `estado y prioridad se guardan`() = runBlocking {
        val id = repository.createProject("Proyecto", priority = Priority.HIGH)
        tick()
        repository.setProjectStatus(id, ProjectStatus.DONE)
        tick()
        repository.setProjectPriority(id, null)

        val project = repository.snapshot().projects.single()
        assertEquals(ProjectStatus.DONE, project.status)
        assertNull(project.priority)
    }

    @Test
    fun `el objetivo del proyecto se guarda y se puede cambiar`() = runBlocking {
        val id = repository.createProject(
            "Proyecto",
            description = "  Rediseñar el sitio  ",
        )
        assertEquals("Rediseñar el sitio", repository.snapshot().projects.single().description)

        tick()
        repository.updateProject(
            id,
            "Proyecto",
            ProjectStatus.ACTIVE,
            null,
            description = "Nuevo objetivo",
        )
        assertEquals("Nuevo objetivo", repository.snapshot().projects.single().description)

        tick()
        repository.updateProject(id, "Proyecto", ProjectStatus.ACTIVE, null)
        assertEquals("", repository.snapshot().projects.single().description)
    }

    @Test
    fun `la portada del proyecto se guarda, se cambia y se quita`() = runBlocking {
        val cover = "data:image/jpeg;base64,AAAA"
        val id = repository.createProject("Proyecto", cover = cover)
        assertEquals(cover, repository.snapshot().projects.single().cover)

        tick()
        repository.updateProject(
            id,
            "Proyecto",
            ProjectStatus.ACTIVE,
            null,
            cover = "data:image/png;base64,BBBB",
        )
        assertEquals(
            "data:image/png;base64,BBBB",
            repository.snapshot().projects.single().cover,
        )

        tick()
        repository.updateProject(id, "Proyecto", ProjectStatus.ACTIVE, null)
        assertNull(repository.snapshot().projects.single().cover)
    }

    @Test
    fun `una tarea bloqueada no se puede completar hasta la dependencia`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val previous = repository.createTask(project, "Previa", null)
        tick()
        val current = repository.createTask(project, "Dependiente", null, dependsOn = previous)

        val error = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.setTaskDone(current, true) }
        }
        assertTrue(error.message.orEmpty().contains("Previa"))
        assertTrue(repository.snapshot().tasks.single { it.id == current }.done.not())

        tick()
        repository.setTaskDone(previous, true)
        tick()
        repository.setTaskDone(current, true)
        assertTrue(repository.snapshot().tasks.single { it.id == current }.done)
    }

    @Test
    fun `no se puede crear una dependencia circular y borrar libera a las dependientes`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val first = repository.createTask(project, "A", null)
        tick()
        val second = repository.createTask(project, "B", null, dependsOn = first)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.updateTask(first, "A", null, dependsOn = second)
            }
        }

        tick()
        repository.deleteTask(first)
        assertNull(repository.snapshot().tasks.single { it.id == second }.dependsOn)
    }

    @Test
    fun `el estado y las dependencias de proyecto y lista se guardan`() = runBlocking {
        val project = repository.createProject("Casa")
        tick()
        val dependency = repository.createProject("Pintura")
        tick()
        val list = repository.createList("Compras", projectId = project)
        tick()
        val item = repository.addListItem(list, "Leche")
        tick()
        val task = repository.createTask(
            project,
            "Pintar",
            null,
            state = TaskState.IN_PROGRESS,
            dependsOnProject = dependency,
            dependsOnList = list,
        )

        val saved = repository.snapshot().tasks.single { it.id == task }
        assertEquals(TaskState.IN_PROGRESS, saved.state)
        assertEquals(dependency, saved.dependsOnProject)
        assertEquals(list, saved.dependsOnList)

        // El proyecto sigue Activo: bloquea hasta Terminado.
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.setTaskDone(task, true) }
        }
        tick()
        repository.setProjectStatus(dependency, ProjectStatus.DONE)
        // La lista todavía tiene un ítem pendiente: sigue bloqueando.
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.setTaskDone(task, true) }
        }
        tick()
        repository.setListItemDone(item, true)
        repository.setTaskDone(task, true)
        assertTrue(repository.snapshot().tasks.single { it.id == task }.done)

        tick()
        repository.updateTask(
            task,
            "Pintar",
            null,
            state = TaskState.PAUSED,
            dependsOnProject = dependency,
            dependsOnList = list,
        )
        val updated = repository.snapshot().tasks.single { it.id == task }
        assertEquals(TaskState.PAUSED, updated.state)
        assertEquals(list, updated.dependsOnList)
    }

    @Test
    fun `una lista vacia bloquea y borrar proyecto o lista limpia dependencias`() = runBlocking {
        val project = repository.createProject("Proyecto")
        tick()
        val blockedProject = repository.createProject("Requisito")
        tick()
        val emptyList = repository.createList("Vacía", projectId = null)
        tick()
        val byProject = repository.createTask(
            project,
            "Espera proyecto",
            null,
            dependsOnProject = blockedProject,
        )
        tick()
        val byList = repository.createTask(
            project,
            "Espera lista",
            null,
            dependsOnList = emptyList,
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.setTaskDone(byList, true) }
        }

        tick()
        repository.deleteProject(blockedProject)
        tick()
        repository.deleteList(emptyList)
        val data = repository.snapshot()
        assertNull(data.tasks.single { it.id == byProject }.dependsOnProject)
        assertNull(data.tasks.single { it.id == byList }.dependsOnList)
        repository.setTaskDone(byProject, true)
        repository.setTaskDone(byList, true)
    }

    @Test
    fun `reemplazar todo deja exactamente los datos importados`() = runBlocking {
        val old = repository.createProject("Viejo")
        tick()
        repository.createTask(old, "Tarea vieja", null)

        val imported = AppData(
            projects = listOf(
                Project(
                    id = "550e8400-e29b-41d4-a716-446655440000",
                    title = "Importado",
                    status = ProjectStatus.ACTIVE,
                    parentId = null,
                    priority = Priority.MEDIUM,
                    createdAt = clock,
                    updatedAt = clock,
                ),
            ),
            tasks = emptyList(),
            lists = emptyList(),
        )

        repository.replaceAll(imported)

        val data = repository.snapshot()
        assertEquals(listOf("Importado"), data.projects.map { it.title })
        assertTrue(data.tasks.isEmpty())
        assertTrue(data.lists.isEmpty())
    }
}
