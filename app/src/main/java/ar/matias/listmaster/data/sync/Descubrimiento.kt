package ar.matias.listmaster.data.sync

import com.google.gson.JsonParser
import java.net.Inet4Address
import java.net.HttpURLConnection
import java.net.NetworkInterface
import java.net.URL
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Busca Segundo Cerebro dentro de la red local, sin que el usuario tenga que saber la IP. */
object Descubrimiento {
    const val PUERTO = 8420

    /** De las IP propias, los prefijos /24 de redes privadas: `192.168.1.37` → `192.168.1.`. */
    fun subredes(direcciones: List<String>): List<String> =
        direcciones.filter(::esPrivada).map { it.substringBeforeLast('.') + "." }.distinct()

    private fun esPrivada(ip: String): Boolean {
        val partes = ip.split('.').mapNotNull { it.toIntOrNull() }
        if (partes.size != 4) return false
        return partes[0] == 10 || (partes[0] == 192 && partes[1] == 168) ||
            (partes[0] == 172 && partes[1] in 16..31)
    }

    /** ¿La respuesta de `/api/salud` es de Segundo Cerebro? */
    fun esServidor(cuerpo: String): Boolean = try {
        val json = JsonParser.parseString(cuerpo).asJsonObject
        json.get("ok")?.asBoolean == true && json.get("app")?.asString == "segundo-cerebro"
    } catch (e: RuntimeException) {
        false
    }

    private fun direccionesLocales(): List<String> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }
    } catch (e: Exception) {
        emptyList()
    }

    private fun probar(ip: String): String? {
        val conexion = URL("http://$ip:$PUERTO/api/salud").openConnection() as HttpURLConnection
        return try {
            conexion.connectTimeout = 600
            conexion.readTimeout = 1500
            if (conexion.responseCode != 200) return null
            val cuerpo = conexion.inputStream.bufferedReader().use { it.readText() }
            if (esServidor(cuerpo)) "http://$ip:$PUERTO" else null
        } catch (e: Exception) {
            null
        } finally {
            conexion.disconnect()
        }
    }

    /** Devuelve lo encontrado hasta cumplirse `tiempoMs` (puede ser vacío). */
    suspend fun buscar(tiempoMs: Long = 9000): List<String> = withContext(Dispatchers.IO) {
        val encontrados = ConcurrentLinkedQueue<String>()
        val candidatas = subredes(direccionesLocales()).flatMap { p -> (1..254).map { "$p$it" } }
        val cupo = Semaphore(48)
        withTimeoutOrNull(tiempoMs) {
            coroutineScope {
                for (ip in candidatas) {
                    launch { cupo.withPermit { probar(ip)?.let { encontrados += it } } }
                }
            }
        }
        encontrados.toList().sorted()
    }
}
