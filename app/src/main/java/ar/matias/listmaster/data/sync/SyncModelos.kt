package ar.matias.listmaster.data.sync

/** (tabla, id): identifica una fila en toda la sincronización. */
typealias Clave = Pair<String, String>

/**
 * Una fila de cualquier tabla tal como viaja a Segundo Cerebro.
 * `datos` son las columnas propias de la tabla, sin `id`, `updated_at` ni `deleted`;
 * sus valores son `String?`, `Boolean` o `Int`.
 */
data class FilaSync(
    val tabla: String,
    val id: String,
    val updatedAt: String,
    val deleted: Boolean,
    val datos: Map<String, Any?>,
) {
    val clave: Clave get() = tabla to id
}

/** Cómo era una fila en la última sincronización: su hash y su fecha. */
data class Foto(val hash: String, val updatedAt: String)

data class ResultadoSync(
    val ok: Boolean,
    val subidas: Int = 0,
    val bajadas: Int = 0,
    val error: String? = null,
)
