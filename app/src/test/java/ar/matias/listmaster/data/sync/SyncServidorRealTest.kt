package ar.matias.listmaster.data.sync

import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Prueba contra un Segundo Cerebro de verdad. Se salta salvo que exista la variable de
 * entorno LM_SERVIDOR (por ejemplo `http://127.0.0.1:8420`); LM_TOKEN es opcional.
 * Deja el servidor como estaba: lo que crea, lo borra con lápidas.
 */
class SyncServidorRealTest {
    @Test
    fun `el servidor real acepta y devuelve el formato de la app`() = runBlocking {
        val url = System.getenv("LM_SERVIDOR")
        assumeTrue("define LM_SERVIDOR para correr esta prueba", !url.isNullOrBlank())
        val api = SyncApiHttp(url!!, System.getenv("LM_TOKEN"))
        val t = "2026-12-10T10:00:00Z"
        val p = "prueba-" + UUID.randomUUID()
        val tarea = "prueba-" + UUID.randomUUID()

        val proyecto = FilaSync("proyectos", p, t, false, linkedMapOf(
            "title" to "Proyecto de prueba", "status" to "Activo", "parent_id" to null,
            "priority" to "Alta", "created_at" to t, "icon" to "🔥", "description" to "objetivo"))
        val unaTarea = FilaSync("tareas", tarea, t, false, linkedMapOf(
            "title" to "Tarea de prueba", "done" to true, "project_id" to p, "due_date" to "2026-12-24",
            "created_at" to t, "description" to null, "priority" to null,
            "location" to "Casa", "depends_on" to null))

        val subida = api.sync(0, listOf(proyecto, unaTarea))
        assertEquals(0, subida.rechazadas)
        val volvio = subida.filas.associateBy { it.id }
        assertEquals("Proyecto de prueba", volvio[p]!!.datos["title"])
        assertEquals("🔥", volvio[p]!!.datos["icon"])
        assertEquals(true, volvio[tarea]!!.datos["done"])
        assertEquals("Casa", volvio[tarea]!!.datos["location"])

        // Una versión más vieja pierde y el servidor devuelve la suya.
        val vieja = proyecto.copy(updatedAt = "2026-12-10T09:00:00Z",
            datos = proyecto.datos + ("title" to "Más vieja"))
        val perdida = api.sync(subida.rev, listOf(vieja))
        assertEquals("Proyecto de prueba", perdida.filas.single { it.id == p }.datos["title"])

        // Limpieza: lápidas (la del proyecto arrastra a la tarea por cascada).
        val borrado = api.sync(subida.rev, listOf(
            proyecto.copy(updatedAt = "2026-12-10T11:00:00Z", deleted = true, datos = emptyMap())))
        assertTrue(borrado.filas.single { it.id == p }.deleted)
        assertNotNull(borrado.rev)
    }

    @Test
    fun `la busqueda en la red local encuentra este servidor`() = runBlocking {
        assumeTrue("define LM_SERVIDOR para correr esta prueba", !System.getenv("LM_SERVIDOR").isNullOrBlank())
        val encontradas = Descubrimiento.buscar(tiempoMs = 20_000)
        println("Descubrimiento encontró: $encontradas")
        assertTrue("no encontró ningún servidor: $encontradas", encontradas.isNotEmpty())
        assertTrue(encontradas.all { it.endsWith(":8420") })
    }
}
