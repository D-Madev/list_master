package ar.matias.listmaster.data.sync

import android.content.Context
import android.net.Uri
import android.os.Bundle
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
            val r = try {
                context.contentResolver.call(AUTORIDAD, "lm_sync", SyncCodec.codificar(desde, cambios), extras)
            } catch (e: Exception) {
                throw SyncException("no se pudo hablar con Segundo Cerebro: ${e.message ?: e.javaClass.simpleName}", e)
            } ?: throw SyncException("Segundo Cerebro no está instalado")
            r.getString("error")?.let { throw SyncException(it) }
            SyncCodec.decodificar(r.getString("respuesta") ?: throw SyncException("Segundo Cerebro no respondió"))
        }

    companion object {
        private val AUTORIDAD: Uri = Uri.parse("content://ar.matias.segundocerebro.sueno")
    }
}
