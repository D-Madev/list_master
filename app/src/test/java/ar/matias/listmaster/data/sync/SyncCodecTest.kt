package ar.matias.listmaster.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCodecTest {
    @Test
    fun `codifica el cuerpo con la forma que espera el servidor`() {
        val fila = FilaSync("tareas", "t", "2026-12-10T10:00:00Z", false,
            linkedMapOf("title" to "Hacer", "done" to true, "depends_on" to null, "position" to 3))
        val texto = SyncCodec.codificar(7, listOf(fila))
        val json = com.google.gson.JsonParser.parseString(texto).asJsonObject
        assertEquals(7, json.get("desde").asInt)
        val t = json.getAsJsonObject("cambios").getAsJsonArray("tareas")[0].asJsonObject
        assertEquals("t", t.get("id").asString)
        assertEquals("2026-12-10T10:00:00Z", t.get("updated_at").asString)
        assertEquals(false, t.get("deleted").asBoolean)
        assertEquals(true, t.get("done").asBoolean)
        assertTrue(t.get("depends_on").isJsonNull)
        assertEquals(3, t.get("position").asInt)
    }

    @Test
    fun `decodifica la respuesta del servidor`() {
        val r = SyncCodec.decodificar("""
            {"rev": 12, "rechazadas": 1, "cambios": {
              "proyectos": [{"id":"p","title":"A","status":"Activo","parent_id":null,"priority":null,
                             "created_at":"x","updated_at":"2026-12-10T10:00:00Z","icon":null,
                             "description":null,"deleted":false,"rev":12}],
              "items": [{"id":"i","list_id":"l","title":"x","done":true,"position":4,
                         "updated_at":"2026-12-10T10:00:00Z","deleted":true,"rev":11}]}}
        """.trimIndent())
        assertEquals(12, r.rev)
        assertEquals(1, r.rechazadas)
        val p = r.filas.first { it.tabla == "proyectos" }
        assertEquals("A", p.datos["title"])
        assertEquals(null, p.datos["priority"])
        assertTrue(!p.datos.containsKey("rev"))
        val i = r.filas.first { it.tabla == "items" }
        assertEquals(true, i.datos["done"])
        assertEquals(4, i.datos["position"])
        assertTrue(i.deleted)
    }

    @Test(expected = SyncException::class)
    fun `una respuesta rota da SyncException`() {
        SyncCodec.decodificar("<html>no es json</html>")
    }
}
