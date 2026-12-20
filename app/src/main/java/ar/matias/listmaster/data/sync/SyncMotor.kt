package ar.matias.listmaster.data.sync

import kotlinx.coroutines.CancellationException

/**
 * Una ronda de sincronización: sube lo que cambió, recibe lo que cambió en el servidor y
 * deja la base y las fotos al día. Si algo falla, no toca fotos ni `rev`: el próximo
 * intento arranca exactamente igual y no se pierde ni se repite nada.
 */
class SyncMotor(
    private val almacen: SyncAlmacen,
    private val api: SyncApi,
    private val ahora: () -> String,
    private val revGuardado: () -> Int,
    private val guardarRev: (Int) -> Unit,
) {
    suspend fun sincronizar(): ResultadoSync {
        return try {
            val locales = almacen.leerLocales().associateBy { it.clave }
            val fotos = almacen.fotos()
            val subir = SyncNucleo.cambiosParaSubir(locales.values.toList(), fotos, ahora())
            val subidos = SyncNucleo.hashesSubidos(subir, locales)

            val respuesta = api.sync(revGuardado(), subir)

            // Mientras esperábamos al servidor el usuario pudo seguir editando.
            val localesAhora = almacen.leerLocales().associateBy { it.clave }
            val aceptadas = SyncNucleo.aceptarEntrantes(respuesta.filas, localesAhora, fotos, subidos, subir)
            val aEscribir = SyncNucleo.soloLosQueCambian(aceptadas, localesAhora)

            almacen.aplicar(aEscribir)
            almacen.guardarFotos(SyncNucleo.fotosNuevas(aceptadas), SyncNucleo.clavesAOlvidar(aceptadas))
            guardarRev(respuesta.rev)
            ResultadoSync(ok = true, subidas = subir.size, bajadas = aEscribir.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            ResultadoSync(ok = false, error = e.message)
        } catch (e: Exception) {
            ResultadoSync(ok = false, error = e.message ?: e.javaClass.simpleName)
        }
    }
}
