package ar.matias.listmaster.data.sync

import java.security.MessageDigest

/**
 * Las decisiones de la sincronización, sin Android ni red: qué hay que subir y qué de lo
 * que llega se puede aceptar. Los cambios locales no se avisan desde cada lugar donde la
 * app escribe: se detectan comparando cada fila con su [Foto] de la última sincronización.
 */
object SyncNucleo {
    /** Estado «no existe» de una fila, para comparar borrados. */
    const val BORRADO = "borrado"

    /** Hash del contenido. No incluye `updatedAt`: una fecha sola no es un cambio. */
    fun hash(fila: FilaSync): String {
        val partes = mutableListOf(fila.tabla, fila.id, if (fila.deleted) "1" else "0")
        for ((columna, valor) in fila.datos.toSortedMap()) {
            partes += "$columna=${marcar(valor)}"
        }
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(partes.joinToString("\u0001").toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun marcar(valor: Any?): String = when (valor) {
        null -> "n:"
        is Boolean -> if (valor) "b:1" else "b:0"
        is Int -> "i:$valor"
        else -> "s:$valor"
    }

    fun hashLocal(local: FilaSync?): String = if (local == null) BORRADO else hash(local)

    /**
     * Lo que hay que mandar: filas nuevas o cambiadas desde su foto, y una lápida por cada
     * fila que tenía foto y ya no existe. La fecha es la de la propia fila si ésta cambió
     * (o si nunca se había sincronizado); si no, `ahora`, que es cuando se detectó.
     */
    fun cambiosParaSubir(
        locales: List<FilaSync>,
        fotos: Map<Clave, Foto>,
        ahora: String,
    ): List<FilaSync> {
        val salida = mutableListOf<FilaSync>()
        val presentes = HashSet<Clave>()
        for (fila in locales) {
            presentes += fila.clave
            val foto = fotos[fila.clave]
            if (foto != null && foto.hash == hash(fila)) continue
            val fecha = when {
                fila.updatedAt.isBlank() -> ahora
                foto == null -> fila.updatedAt
                fila.updatedAt != foto.updatedAt -> fila.updatedAt
                else -> ahora
            }
            salida += fila.copy(updatedAt = fecha)
        }
        for ((clave, _) in fotos) {
            if (clave !in presentes) {
                salida += FilaSync(clave.first, clave.second, ahora, deleted = true, datos = emptyMap())
            }
        }
        return salida
    }

    /** Qué se mandó, por clave: sirve para reconocer ediciones hechas durante la ronda. */
    fun hashesSubidos(subidas: List<FilaSync>, locales: Map<Clave, FilaSync>): Map<Clave, String> =
        subidas.associate { it.clave to hashLocal(locales[it.clave]) }

    /**
     * De lo que llega, lo que se puede aplicar. Se omite una fila si el usuario la tocó
     * después de que se armó el envío: esa edición todavía no viajó y no hay que pisarla.
     */
    fun aceptarEntrantes(
        entrantes: List<FilaSync>,
        locales: Map<Clave, FilaSync>,
        fotos: Map<Clave, Foto>,
        subidos: Map<Clave, String>,
        subidas: List<FilaSync> = emptyList(),
    ): List<FilaSync> = entrantes.filter { entrante ->
        val clave = entrante.clave
        if (rechazaLoSubido(entrante, subidas.firstOrNull { it.clave == clave })) return@filter false
        val local = locales[clave]
        val foto = fotos[clave]
        val actual = hashLocal(local)
        val sucio = when {
            local != null -> foto == null || foto.hash != actual
            else -> foto != null  // la borró el usuario y todavía no se avisó
        }
        !sucio || subidos[clave] == actual
    }

    /**
     * El servidor devuelve la fila que subimos aunque no la haya aceptado tal cual: la
     * rechaza por una fecha igual o más vieja, o la guarda sin las columnas que no
     * conoce (un Segundo Cerebro viejo pierde el estado de la tarea). Si lo que vuelve no
     * es más nuevo que lo subido y el contenido difiere, no es una edición ajena: pisar
     * lo local con eso desharía el cambio del usuario. La fila sigue sucia y se reintenta.
     */
    private fun rechazaLoSubido(entrante: FilaSync, subida: FilaSync?): Boolean {
        if (subida == null || subida.deleted || entrante.deleted) return false
        if (hash(entrante) == hash(subida)) return false
        return !masNueva(entrante.updatedAt, subida.updatedAt)
    }

    private fun masNueva(a: String, b: String): Boolean = try {
        java.time.Instant.parse(a) > java.time.Instant.parse(b)
    } catch (e: Exception) {
        a > b
    }

    /** De lo aceptado, lo que de verdad cambia algo en la base (descarta lo idéntico). */
    fun soloLosQueCambian(aceptadas: List<FilaSync>, locales: Map<Clave, FilaSync>): List<FilaSync> =
        aceptadas.filter { entrante ->
            val local = locales[entrante.clave]
            if (entrante.deleted) local != null
            else local == null || hash(local) != hash(entrante) || local.updatedAt != entrante.updatedAt
        }

    fun fotosNuevas(aceptadas: List<FilaSync>): List<Pair<Clave, Foto>> =
        aceptadas.filter { !it.deleted }.map { it.clave to Foto(hash(it), it.updatedAt) }

    fun clavesAOlvidar(aceptadas: List<FilaSync>): List<Clave> =
        aceptadas.filter { it.deleted }.map { it.clave }
}
