package ar.matias.listmaster.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.matias.listmaster.data.local.ListMasterDatabase
import ar.matias.listmaster.data.local.ProjectEntity
import ar.matias.listmaster.data.local.TaskEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

class PrefsFalsas : PreferenciasSync {
    val valores = linkedMapOf<String, String>()
    override fun leer(): Map<String, String> = valores.toMap()
    override fun escribir(clave: String, valor: String) { valores[clave] = valor }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SyncAlmacenTest {
    private lateinit var db: ListMasterDatabase
    private lateinit var prefs: PrefsFalsas
    private lateinit var almacen: SyncAlmacen
    private val t = "2026-12-10T10:00:00Z"

    @Before
    fun abrir() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(contexto, ListMasterDatabase::class.java)
            .allowMainThreadQueries().build()
        prefs = PrefsFalsas()
        almacen = SyncAlmacen(db, prefs)
    }

    @After
    fun cerrar() = db.close()

    private fun proyecto(id: String, padre: String? = null, titulo: String = id) =
        FilaSync("proyectos", id, t, false, linkedMapOf(
            "title" to titulo, "status" to "Activo", "parent_id" to padre, "priority" to null,
            "created_at" to t, "icon" to null, "description" to null))

    private fun tarea(id: String, proyecto: String, hecha: Boolean = false) =
        FilaSync("tareas", id, t, false, linkedMapOf(
            "title" to id, "done" to hecha, "project_id" to proyecto, "due_date" to null,
            "created_at" to t, "description" to null, "priority" to null,
            "location" to null, "depends_on" to null))

    private fun lista(id: String, padre: String? = null) =
        FilaSync("listas", id, t, false, linkedMapOf(
            "title" to id, "project_id" to null, "parent_id" to padre, "position" to 2, "created_at" to t))

    private fun item(id: String, lista: String) =
        FilaSync("items", id, t, false, linkedMapOf(
            "list_id" to lista, "title" to id, "done" to true, "position" to 3))

    private fun lapida(tabla: String, id: String) = FilaSync(tabla, id, t, true, emptyMap())

    private fun locales() = runBlocking { almacen.leerLocales() }.associateBy { it.clave }

    @Test
    fun `lee todas las tablas como filas`() = runBlocking {
        almacen.aplicar(listOf(proyecto("p"), tarea("t", "p", hecha = true), lista("l"), item("i", "l"),
            FilaSync("papelera", "x", t, false, linkedMapOf(
                "kind" to "TASK", "title" to "borrada", "deleted_at" to t, "payload" to "{}"))))
        prefs.valores["show_done_tasks"] = "true"
        val filas = locales()
        assertEquals(6, filas.size)
        assertEquals(true, filas["tareas" to "t"]!!.datos["done"])
        assertEquals(3, filas["items" to "i"]!!.datos["position"])
        assertEquals("true", filas["preferencias" to "show_done_tasks"]!!.datos["valor"])
    }

    @Test
    fun `aplicar actualiza un proyecto sin borrar sus tareas`() = runBlocking {
        almacen.aplicar(listOf(proyecto("p"), tarea("t", "p")))
        almacen.aplicar(listOf(proyecto("p", titulo = "renombrado")))
        assertEquals("renombrado", db.projectDao().getById("p")!!.title)
        assertNotNull(db.taskDao().getById("t"))
    }

    @Test
    fun `una lapida de proyecto borra en cascada`() = runBlocking {
        almacen.aplicar(listOf(proyecto("p"), proyecto("sub", "p"), tarea("t", "sub")))
        almacen.aplicar(listOf(lapida("proyectos", "p")))
        assertNull(db.projectDao().getById("p"))
        assertNull(db.projectDao().getById("sub"))
        assertNull(db.taskDao().getById("t"))
    }

    @Test
    fun `respeta el orden padre hijo aunque lleguen al reves`() = runBlocking {
        almacen.aplicar(listOf(
            item("i", "hija"), lista("hija", "madre"), lista("madre"),
            tarea("t", "sub"), proyecto("sub", "p"), proyecto("p"),
        ))
        assertNotNull(db.listItemDao().getById("i"))
        assertNotNull(db.taskDao().getById("t"))
    }

    @Test
    fun `fotos se guardan y se olvidan`() = runBlocking {
        val a = "proyectos" to "a"
        val b = "proyectos" to "b"
        almacen.guardarFotos(listOf(a to Foto("h1", t), b to Foto("h2", t)), emptyList())
        assertEquals(setOf(a, b), almacen.fotos().keys)
        almacen.guardarFotos(listOf(a to Foto("h3", t)), listOf(b))
        assertEquals(mapOf(a to Foto("h3", t)), almacen.fotos())
        almacen.borrarFotos()
        assertEquals(emptyMap<Clave, Foto>(), almacen.fotos())
    }

    @Test
    fun `estado y dependencias de la tarea viajan en la sincronizacion`() = runBlocking {
        val fila = FilaSync("tareas", "t", t, false, linkedMapOf(
            "title" to "Tarea", "done" to false, "project_id" to "p", "due_date" to null,
            "created_at" to t, "description" to null, "priority" to null, "location" to null,
            "depends_on" to null, "state" to "en_curso",
            "depends_on_project" to "p", "depends_on_list" to "l",
        ))
        almacen.aplicar(listOf(proyecto("p"), lista("l"), fila))
        val guardada = db.taskDao().getById("t")!!
        assertEquals("en_curso", guardada.state)
        assertEquals("p", guardada.dependsOnProject)
        assertEquals("l", guardada.dependsOnList)

        val leida = locales()["tareas" to "t"]!!.datos
        assertEquals("en_curso", leida["state"])
        assertEquals("p", leida["depends_on_project"])
        assertEquals("l", leida["depends_on_list"])

        // Una fila vieja sin las columnas nuevas no rompe: queda pendiente.
        almacen.aplicar(listOf(tarea("t2", "p")))
        val vieja = db.taskDao().getById("t2")!!
        assertEquals("pendiente", vieja.state)
        assertTrue(vieja.dependsOnProject == null && vieja.dependsOnList == null)
    }

    @Test
    fun `las preferencias se escriben al aplicar`() = runBlocking {
        almacen.aplicar(listOf(FilaSync("preferencias", "show_done_tasks", t, false, mapOf("valor" to "true"))))
        assertEquals("true", prefs.valores["show_done_tasks"])
    }

    @Test
    fun `lo que se lee se puede volver a aplicar y queda igual`() = runBlocking {
        db.projectDao().upsert(
            ProjectEntity("p", "Uno", "Activo", null, "Alta", t, t, "🔥", "objetivo", "data:image/png;base64,AAAA"),
        )
        db.taskDao().upsert(TaskEntity("t", "Tarea", true, "p", "2026-12-24", t, t, "d", "Media", "Casa", null))
        val antes = locales()
        almacen.aplicar(antes.values.toList())
        assertEquals(antes, locales())
    }
}
