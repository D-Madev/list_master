package ar.matias.listmaster.data.sync

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Dirección especial: «el Segundo Cerebro de este mismo celular», sin pasar por la red. */
const val DIRECCION_LOCAL = "app://segundocerebro"

/**
 * La misma conversación que [SyncApiHttp], pero con la app Segundo Cerebro instalada en este
 * celular: le pasa el pedido por su ContentProvider y recibe la misma respuesta. La clave es la
 * del celular (la que muestra Segundo Cerebro en Conexión).
 */
class SyncApiLocal(private val context: Context, private val token: String) : SyncApi {
    override suspend fun sync(desde: Int, cambios: List<FilaSync>): RespuestaSync =
        withContext(Dispatchers.IO) {
            val extras = Bundle().apply { putString("token", token) }
            val pedido = SyncCodec.codificar(desde, cambios)
            // Un Bundle tiene un tope (1 MB, 2 bytes por carácter): lo grande viaja por archivo (tubería).
            val tuberia = if (pedido.length > UMBRAL_CARACTERES) ParcelFileDescriptor.createPipe() else null
            if (tuberia != null) {
                extras.putParcelable("pedido_fd", tuberia[0])
                Thread {
                    try {
                        ParcelFileDescriptor.AutoCloseOutputStream(tuberia[1]).use { it.write(pedido.toByteArray(Charsets.UTF_8)) }
                    } catch (_: java.io.IOException) {
                        // El otro lado cerró antes de leer todo: el error lo informa la llamada principal.
                    }
                }.start()
            }
            val r = try {
                context.contentResolver.call(AUTORIDAD, "lm_sync", if (tuberia == null) pedido else "", extras)
            } catch (e: Exception) {
                throw SyncException("no se pudo hablar con Segundo Cerebro: ${e.message ?: e.javaClass.simpleName}", e)
            } finally {
                tuberia?.get(0)?.close()
            } ?: throw SyncException("Segundo Cerebro no está instalado")
            r.getString("error")?.let { throw SyncException(it) }
            r.classLoader = ParcelFileDescriptor::class.java.classLoader
            val fd = r.getParcelable<ParcelFileDescriptor>("respuesta_fd")
            val texto = if (fd != null) {
                ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes().toString(Charsets.UTF_8) }
            } else r.getString("respuesta")
            SyncCodec.decodificar(texto ?: throw SyncException("Segundo Cerebro no respondió"))
        }

    companion object {
        /** Hasta cuántos caracteres viajan dentro del Bundle; lo mayor va por archivo. */
        internal const val UMBRAL_CARACTERES = 100_000
        private val AUTORIDAD: Uri = Uri.parse("content://ar.matias.segundocerebro.sueno")
    }
}
