package ar.matias.listmaster.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import ar.matias.listmaster.data.AppPreferences
import ar.matias.listmaster.data.BackupCodec
import ar.matias.listmaster.data.ListMasterRepository
import ar.matias.listmaster.domain.BackupPolicy
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Guarda una copia del respaldo en la carpeta elegida (selector de archivos del sistema,
 * sin permisos de almacenamiento) y deja solo las últimas N copias propias.
 */
class RespaldoAutomatico(
    private val context: Context,
    private val repository: ListMasterRepository,
    private val preferences: AppPreferences,
) {
    private val cerrojo = Mutex()

    /** Hace la copia si hay carpeta, está activo y toca (o si [forzar]). Devuelve null si no hizo nada. */
    suspend fun ejecutar(forzar: Boolean = false): Result<String>? {
        val config = preferences.respaldoAuto.value
        val carpeta = config.carpeta
        if (carpeta == null || (!config.activo && !forzar)) return null
        val ahora = Instant.now()
        val ultimo = config.ultimo?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (!forzar && !BackupPolicy.isDue(ultimo, ahora)) return null
        if (!cerrojo.tryLock()) return null
        try {
            val resultado = runCatching {
                withContext(Dispatchers.IO) {
                    val json = BackupCodec.encode(repository.snapshot())
                    val nombre = escribir(Uri.parse(carpeta), json)
                    podar(Uri.parse(carpeta), config.conservar)
                    nombre
                }
            }
            resultado.onSuccess { preferences.guardarEstadoRespaldoAuto(ahora.toString(), null) }
                .onFailure {
                    preferences.guardarEstadoRespaldoAuto(
                        config.ultimo,
                        it.message?.takeIf { m -> m.isNotBlank() } ?: "No se pudo escribir en la carpeta.",
                    )
                }
            return resultado
        } finally {
            cerrojo.unlock()
        }
    }

    private fun raiz(arbol: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(arbol, DocumentsContract.getTreeDocumentId(arbol))

    private fun escribir(arbol: Uri, json: String): String {
        val resolver = context.contentResolver
        val nombre = BackupPolicy.fileName(ZonedDateTime.now())
        val documento = DocumentsContract.createDocument(resolver, raiz(arbol), "application/json", nombre)
            ?: throw IllegalStateException("No se pudo crear el archivo en la carpeta elegida.")
        resolver.openOutputStream(documento)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: throw IllegalStateException("No se pudo abrir el archivo de la copia.")
        return nombre
    }

    private fun podar(arbol: Uri, conservar: Int) {
        val resolver = context.contentResolver
        val hijos = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, DocumentsContract.getTreeDocumentId(arbol))
        val porNombre = linkedMapOf<String, String>()
        resolver.query(
            hijos,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) porNombre[c.getString(1)] = c.getString(0)
        }
        for (nombre in BackupPolicy.toDelete(porNombre.keys.toList(), conservar)) {
            val id = porNombre[nombre] ?: continue
            runCatching {
                DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(arbol, id))
            }
        }
    }
}
