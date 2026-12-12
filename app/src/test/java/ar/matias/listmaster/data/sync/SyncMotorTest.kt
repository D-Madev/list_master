package ar.matias.listmaster.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.matias.listmaster.data.local.ListMasterDatabase
import ar.matias.listmaster.data.local.ProjectEntity
import ar.matias.listmaster.data.local.TaskEntity
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Un Segundo Cerebro de mentira, con las mismas reglas que el real: gana el más nuevo y manda `rev`. */
class ServidorFalso : SyncApi {
    private data class Guardada(var fila: FilaSync, var rev: Int)

    private val filas = linkedMapOf<Clave, Guardada>()
    private var rev = 0
    var caido = false
    var alResponder: (() -> Unit)? = null
    var pedidos = 0

    override suspend fun sync(desde: Int, cambios: List<FilaSync>): RespuestaSync {
        pedidos++
        if (caido) throw SyncException("sin conexión con la PC")
        val enviadas = mutableSetOf<Clave>()
        for (c in cambios) {
            enviadas += c.clave
            val actual = filas[c.clave]
            if (actual == null || Instant.parse(c.updatedAt) > Instant.parse(actual.fila.updatedAt)) {
                filas[c.clave] = Guardada(c, ++rev)
            }
        }
        val respuesta = filas.filter { (k, g) -> g.rev > desde || k in enviadas }.values.map { it.fila }
        val salida = RespuestaSync(rev, respuesta, 0)
        alResponder?.invoke()
        return salida
    }

    fun vivas(tabla: String) = filas.values.map { it.fila }.filter { it.tabla == tabla && !it.deleted }
    fun fila(tabla: String, id: String) = filas[tabla to id]?.fila
    fun poner(fila: FilaSync) { filas[fila.clave] = Guardada(fila, ++rev) }
}

class Dispositivo(val servidor: ServidorFalso, var reloj: String) {
    val db: ListMasterDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), ListMasterDatabase::class.java,
    ).allowMainThreadQueries().build()
    val prefs = PrefsFalsas()
    private var rev = 0
    val motor = SyncMotor(SyncAlmacen(db, prefs), servidor, { reloj }, { rev }, { rev = it })

    fun sync() = runBlocking { motor.sincronizar() }
    fun proyecto(id: String, titulo: String = id, t: String = "2026-12-10T10:00:00Z") = runBlocking {
        db.projectDao().upsert(ProjectEntity(id, titulo, "Activo", null, null, t, t, null, null))
    }
    fun tarea(id: String, proyecto: String, t: String = "2026-12-10T10:00:00Z") = runBlocking {
        db.taskDao().upsert(TaskEntity(id, id, false, proyecto, null, t, t))
    }
    fun titulo(id: String) = runBlocking { db.projectDao().getById(id)?.title }
    fun cerrar() = db.close()
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SyncMotorTest {
    private val servidor = ServidorFalso()
    private val abiertos = mutableListOf<Dispositivo>()
    private val t0 = "2026-12-10T10:00:00Z"
    private val t5 = "2026-12-10T10:05:00Z"
    private val t10 = "2026-12-10T10:10:00Z"
    private val t20 = "2026-12-10T10:20:00Z"

    private fun dispositivo(reloj: String = t20) = Dispositivo(servidor, reloj).also { abiertos += it }

    @After
    fun cerrar() = abiertos.forEach { it.cerrar() }

    private fun filaServidor(id: String, titulo: String, t: String = t0, borrada: Boolean = false) =
        FilaSync("proyectos", id, t, borrada, linkedMapOf(
            "title" to titulo, "status" to "Activo", "parent_id" to null, "priority" to null,
            "created_at" to t0, "icon" to null, "description" to null, "cover" to null))

    @Test
    fun `primera conexion sube lo local y baja lo del servidor`() {
        servidor.poner(filaServidor("remoto", "Del servidor"))
        val a = dispositivo()
        a.proyecto("local", "Del celular")
        val r = a.sync()
        assertTrue(r.error, r.ok)
        assertEquals("Del servidor", a.titulo("remoto"))
        assertEquals(setOf("remoto", "local"), servidor.vivas("proyectos").map { it.id }.toSet())
    }

    @Test
    fun `conectar con datos en ambos lados no duplica`() {
        servidor.poner(filaServidor("p", "Igual"))
        val a = dispositivo()
        a.proyecto("p", "Igual")
        a.proyecto("solo-aca")
        a.sync()
        assertEquals(2, servidor.vivas("proyectos").size)
        assertEquals(2, runBlocking { a.db.projectDao().getAll().size })
    }

    @Test
    fun `la version mas vieja del celular pierde y queda igual que el servidor`() {
        servidor.poner(filaServidor("p", "Nueva en la PC", t = t10))
        val a = dispositivo()
        a.proyecto("p", "Vieja en el celular", t = t0)
        a.sync()
        assertEquals("Nueva en la PC", a.titulo("p"))
        val segunda = a.sync()
        assertEquals(0, segunda.subidas)
    }

    @Test
    fun `dos dispositivos convergen y gana el mas nuevo`() {
        val a = dispositivo()
        val b = dispositivo()
        a.proyecto("p", "Base")
        a.sync(); b.sync()
        a.proyecto("p", "Edicion de A", t = t5)
        b.proyecto("p", "Edicion de B", t = t10)
        a.sync(); b.sync(); a.sync()
        assertEquals("Edicion de B", a.titulo("p"))
        assertEquals("Edicion de B", b.titulo("p"))
    }

    @Test
    fun `un borrado local viaja y no resucita`() {
        val a = dispositivo()
        val b = dispositivo()
        a.proyecto("p")
        a.sync(); b.sync()
        runBlocking { a.db.projectDao().delete("p") }
        a.sync()
        assertTrue(servidor.fila("proyectos", "p")!!.deleted)
        a.sync()
        assertNull(a.titulo("p"))
        b.sync()
        assertNull(b.titulo("p"))
    }

    @Test
    fun `un borrado en cascada local viaja como lapidas de los hijos`() {
        val a = dispositivo()
        a.proyecto("p"); a.tarea("t1", "p"); a.tarea("t2", "p")
        a.sync()
        runBlocking { a.db.projectDao().delete("p") }
        a.sync()
        assertTrue(servidor.fila("tareas", "t1")!!.deleted)
        assertTrue(servidor.fila("tareas", "t2")!!.deleted)
        assertEquals(0, servidor.vivas("proyectos").size)
    }

    @Test
    fun `con el servidor caido no se pierde nada y llega una sola vez`() {
        val a = dispositivo()
        a.proyecto("p", "Pendiente de enviar")
        servidor.caido = true
        val r = a.sync()
        assertFalse(r.ok)
        assertEquals("sin conexión con la PC", r.error)
        assertEquals("Pendiente de enviar", a.titulo("p"))
        servidor.caido = false
        assertTrue(a.sync().ok)
        assertEquals(1, servidor.vivas("proyectos").size)
        assertEquals(0, a.sync().subidas)
    }

    @Test
    fun `una edicion hecha durante la ronda no se pisa y viaja en la siguiente`() {
        val a = dispositivo()
        a.proyecto("p", "Antes")
        a.sync()
        a.proyecto("p", "Primera edicion", t = t5)
        servidor.alResponder = {
            servidor.alResponder = null
            a.proyecto("p", "Edicion durante la ronda", t = t10)
        }
        a.sync()
        assertEquals("Edicion durante la ronda", a.titulo("p"))
        a.sync()
        assertEquals("Edicion durante la ronda", (servidor.fila("proyectos", "p")!!.datos["title"]))
    }

    @Test
    fun `sin cambios no sube ni baja nada`() {
        val a = dispositivo()
        a.proyecto("p"); a.tarea("t", "p")
        a.sync()
        val r = a.sync()
        assertEquals(0, r.subidas)
        assertEquals(0, r.bajadas)
    }

    @Test
    fun `las preferencias definidas viajan y las no definidas no`() {
        val a = dispositivo()
        a.prefs.valores["show_done_tasks"] = "true"
        a.sync()
        assertEquals("true", servidor.fila("preferencias", "show_done_tasks")!!.datos["valor"])
        assertEquals(1, servidor.vivas("preferencias").size)
    }
}
