package ar.matias.listmaster.data.sync

import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SyncException(mensaje: String, causa: Throwable? = null) : Exception(mensaje, causa)

data class RespuestaSync(val rev: Int, val filas: List<FilaSync>, val rechazadas: Int)

/** La conversación con Segundo Cerebro: sube cambios y recibe lo que cambió desde `desde`. */
interface SyncApi {
    suspend fun sync(desde: Int, cambios: List<FilaSync>): RespuestaSync
}

/** JSON del cable ↔ [FilaSync]. Las columnas son las mismas que usa el servidor. */
object SyncCodec {
    private val tablas = listOf(
        Tablas.PROYECTOS, Tablas.TAREAS, Tablas.LISTAS, Tablas.ITEMS, Tablas.PAPELERA, Tablas.PREFERENCIAS,
    )
    private val reservadas = setOf("id", "updated_at", "deleted", "rev")

    fun codificar(desde: Int, cambios: List<FilaSync>): String {
        val raiz = JsonObject()
        raiz.addProperty("desde", desde)
        val porTabla = JsonObject()
        for (tabla in tablas) {
            val filas = JsonArray()
            for (fila in cambios.filter { it.tabla == tabla }) {
                val json = JsonObject()
                json.addProperty("id", fila.id)
                json.addProperty("updated_at", fila.updatedAt)
                json.addProperty("deleted", fila.deleted)
                for ((columna, valor) in fila.datos) {
                    when (valor) {
                        null -> json.add(columna, JsonNull.INSTANCE)
                        is Boolean -> json.addProperty(columna, valor)
                        is Int -> json.addProperty(columna, valor)
                        else -> json.addProperty(columna, valor.toString())
                    }
                }
                filas.add(json)
            }
            if (filas.size() > 0) porTabla.add(tabla, filas)
        }
        raiz.add("cambios", porTabla)
        return raiz.toString()
    }

    fun decodificar(texto: String): RespuestaSync {
        try {
            val raiz = JsonParser.parseString(texto).asJsonObject
            val cambios = raiz.getAsJsonObject("cambios")
            val filas = mutableListOf<FilaSync>()
            for (tabla in tablas) {
                val arreglo = cambios.getAsJsonArray(tabla) ?: continue
                for (elemento in arreglo) {
                    val json = elemento.asJsonObject
                    val datos = linkedMapOf<String, Any?>()
                    for ((columna, valor) in json.entrySet()) {
                        if (columna in reservadas) continue
                        datos[columna] = when {
                            valor.isJsonNull -> null
                            valor.asJsonPrimitive.isBoolean -> valor.asBoolean
                            valor.asJsonPrimitive.isNumber -> valor.asInt
                            else -> valor.asString
                        }
                    }
                    filas += FilaSync(
                        tabla = tabla,
                        id = json.get("id").asString,
                        updatedAt = json.get("updated_at").asString,
                        deleted = json.get("deleted").asBoolean,
                        datos = datos,
                    )
                }
            }
            return RespuestaSync(raiz.get("rev").asInt, filas, raiz.get("rechazadas")?.asInt ?: 0)
        } catch (e: RuntimeException) {
            throw SyncException("la respuesta del servidor no se entiende", e)
        }
    }
}

class SyncApiHttp(urlBase: String, private val token: String?) : SyncApi {
    private val base = urlBase.trimEnd('/')

    override suspend fun sync(desde: Int, cambios: List<FilaSync>): RespuestaSync =
        withContext(Dispatchers.IO) {
            val conexion = try {
                URL("$base/api/lm/sync").openConnection() as HttpURLConnection
            } catch (e: IOException) {
                throw SyncException("dirección inválida", e)
            }
            try {
                conexion.requestMethod = "POST"
                conexion.connectTimeout = 4000
                conexion.readTimeout = 20000
                conexion.doOutput = true
                conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (!token.isNullOrBlank()) conexion.setRequestProperty("X-Token", token)
                conexion.outputStream.use { it.write(SyncCodec.codificar(desde, cambios).toByteArray(Charsets.UTF_8)) }
                when (val codigo = conexion.responseCode) {
                    200 -> SyncCodec.decodificar(conexion.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                    401 -> throw SyncException("token incorrecto")
                    else -> throw SyncException("el servidor respondió $codigo")
                }
            } catch (e: SyncException) {
                throw e
            } catch (e: IOException) {
                throw SyncException("sin conexión con la PC", e)
            } finally {
                conexion.disconnect()
            }
        }
}
