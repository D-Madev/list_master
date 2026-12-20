package ar.matias.listmaster.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncNucleoTest {
    private val t0 = "2026-12-10T10:00:00Z"
    private val t1 = "2026-12-10T11:00:00Z"
    private val ahora = "2026-12-10T12:00:00Z"

    private fun proyecto(id: String = "p1", titulo: String = "A", t: String = t0, deleted: Boolean = false) =
        FilaSync("proyectos", id, t, deleted, linkedMapOf("title" to titulo, "status" to "Activo", "priority" to null))

    private fun mapa(vararg filas: FilaSync) = filas.associateBy { it.clave }
    private fun fotos(vararg filas: FilaSync) =
        filas.associate { it.clave to Foto(SyncNucleo.hash(it), it.updatedAt) }

    @Test
    fun `hash ignora updated_at y el orden de las columnas`() {
        val a = proyecto(t = t0)
        val b = FilaSync("proyectos", "p1", t1, false,
            linkedMapOf("priority" to null, "status" to "Activo", "title" to "A"))
        assertEquals(SyncNucleo.hash(a), SyncNucleo.hash(b))
    }

    @Test
    fun `hash cambia si cambia un dato o deleted`() {
        val base = SyncNucleo.hash(proyecto())
        assertNotEquals(base, SyncNucleo.hash(proyecto(titulo = "B")))
        assertNotEquals(base, SyncNucleo.hash(proyecto(deleted = true)))
    }

    @Test
    fun `fila nueva se sube con su propia fecha`() {
        val subir = SyncNucleo.cambiosParaSubir(listOf(proyecto(t = t0)), emptyMap(), ahora)
        assertEquals(listOf(t0), subir.map { it.updatedAt })
    }

    @Test
    fun `fila igual a su foto no se sube`() {
        val p = proyecto()
        assertTrue(SyncNucleo.cambiosParaSubir(listOf(p), fotos(p), ahora).isEmpty())
    }

    @Test
    fun `fila editada se sube con su propia fecha si la fecha cambio`() {
        val foto = fotos(proyecto(t = t0))
        val editada = proyecto(titulo = "B", t = t1)
        assertEquals(t1, SyncNucleo.cambiosParaSubir(listOf(editada), foto, ahora).single().updatedAt)
    }

    @Test
    fun `fila editada sin cambiar su fecha se sube con ahora`() {
        val foto = fotos(proyecto(t = t0))
        val editada = proyecto(titulo = "B", t = t0)
        assertEquals(ahora, SyncNucleo.cambiosParaSubir(listOf(editada), foto, ahora).single().updatedAt)
    }

    @Test
    fun `fila sin fecha se sube con ahora`() {
        assertEquals(ahora, SyncNucleo.cambiosParaSubir(listOf(proyecto(t = "")), emptyMap(), ahora).single().updatedAt)
    }

    @Test
    fun `fila borrada se sube como lapida`() {
        val lapida = SyncNucleo.cambiosParaSubir(emptyList(), fotos(proyecto()), ahora).single()
        assertTrue(lapida.deleted)
        assertEquals("p1", lapida.id)
        assertEquals(ahora, lapida.updatedAt)
    }

    @Test
    fun `lapida ya confirmada no se repite`() {
        // Confirmada = se olvidó su foto, así que ya no hay nada que comparar.
        assertTrue(SyncNucleo.cambiosParaSubir(emptyList(), emptyMap(), ahora).isEmpty())
    }

    @Test
    fun `entrante se acepta si la fila local esta limpia`() {
        val local = proyecto(titulo = "A")
        val entrante = proyecto(titulo = "B", t = t1)
        val r = SyncNucleo.aceptarEntrantes(listOf(entrante), mapa(local), fotos(local), emptyMap())
        assertEquals(listOf(entrante), r)
    }

    @Test
    fun `entrante se omite si hay edicion local nueva no subida`() {
        val enLaFoto = proyecto(titulo = "A")
        val editadaDespues = proyecto(titulo = "mi edicion")
        val entrante = proyecto(titulo = "B", t = t1)
        val subidoAntes = mapOf(enLaFoto.clave to SyncNucleo.hash(enLaFoto))
        val r = SyncNucleo.aceptarEntrantes(listOf(entrante), mapa(editadaDespues), fotos(enLaFoto), subidoAntes)
        assertTrue(r.isEmpty())
    }

    @Test
    fun `entrante se acepta si lo local es justo lo que se subio`() {
        val local = proyecto(titulo = "subida")
        val entrante = proyecto(titulo = "gano el servidor", t = t1)
        val subidos = mapOf(local.clave to SyncNucleo.hash(local))
        // Sin foto = fila nueva; lo local coincide con lo subido: la respuesta del servidor manda.
        val r = SyncNucleo.aceptarEntrantes(listOf(entrante), mapa(local), emptyMap(), subidos)
        assertEquals(listOf(entrante), r)
    }

    @Test
    fun `entrante que no es mas nuevo y difiere de lo subido no pisa la edicion`() {
        val local = proyecto(titulo = "con estado", t = t1)
        val subida = listOf(local)
        val subidos = mapOf(local.clave to SyncNucleo.hash(local))
        // El servidor devolvió la fila sin lo que no conoce, con la misma fecha.
        val recortada = proyecto(titulo = "sin estado", t = t1)
        assertTrue(SyncNucleo.aceptarEntrantes(listOf(recortada), mapa(local), emptyMap(), subidos, subida).isEmpty())
        // Una fila más vieja (la rechazó) tampoco.
        val vieja = proyecto(titulo = "vieja", t = t0)
        assertTrue(SyncNucleo.aceptarEntrantes(listOf(vieja), mapa(local), emptyMap(), subidos, subida).isEmpty())
        // Una realmente más nueva sí gana.
        val nueva = proyecto(titulo = "nueva", t = "2026-12-10T13:00:00Z")
        assertEquals(listOf(nueva), SyncNucleo.aceptarEntrantes(listOf(nueva), mapa(local), emptyMap(), subidos, subida))
    }

    @Test
    fun `entrante sobre un borrado local no avisado se omite, y si se aviso se acepta`() {
        val borrada = proyecto()
        val entrante = proyecto(titulo = "B", t = t1)
        assertTrue(SyncNucleo.aceptarEntrantes(listOf(entrante), emptyMap(), fotos(borrada), emptyMap()).isEmpty())
        val subidos = mapOf(borrada.clave to SyncNucleo.BORRADO)
        assertEquals(listOf(entrante), SyncNucleo.aceptarEntrantes(listOf(entrante), emptyMap(), fotos(borrada), subidos))
    }

    @Test
    fun `lo identico no se reescribe pero si se fotografia`() {
        val local = proyecto(t = t1)
        val entrante = proyecto(t = t1)
        assertTrue(SyncNucleo.soloLosQueCambian(listOf(entrante), mapa(local)).isEmpty())
        assertEquals(1, SyncNucleo.fotosNuevas(listOf(entrante)).size)
        assertEquals(listOf(entrante.clave), SyncNucleo.clavesAOlvidar(listOf(proyecto(deleted = true))))
    }
}
