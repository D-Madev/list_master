package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.MAX_COVER_LENGTH
import ar.matias.listmaster.domain.model.MAX_DESCRIPTION_LENGTH
import ar.matias.listmaster.domain.model.MAX_ICON_LENGTH
import ar.matias.listmaster.domain.model.MAX_ITEM_TITLE_LENGTH
import ar.matias.listmaster.domain.model.MAX_LOCATION_LENGTH
import ar.matias.listmaster.domain.model.MAX_TITLE_LENGTH

object Validation {

    fun title(raw: String, maxLength: Int = MAX_TITLE_LENGTH): String {
        val clean = raw.trim()
        require(clean.isNotEmpty()) { "El título no puede estar vacío." }
        require(clean.length <= maxLength) {
            "El título no puede superar los $maxLength caracteres."
        }
        return clean
    }

    fun itemTitle(raw: String): String = title(raw, MAX_ITEM_TITLE_LENGTH)

    fun description(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        require(clean.length <= MAX_DESCRIPTION_LENGTH) {
            "La descripción no puede superar los $MAX_DESCRIPTION_LENGTH caracteres."
        }
        return clean
    }

    fun location(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        require(clean.length <= MAX_LOCATION_LENGTH) {
            "La ubicación no puede superar los $MAX_LOCATION_LENGTH caracteres."
        }
        return clean
    }

    /** Normaliza el ícono: vacío es "sin ícono" y se recorta a un emoji corto. */
    fun icon(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        require(clean.length <= MAX_ICON_LENGTH) {
            "El ícono no puede superar los $MAX_ICON_LENGTH caracteres."
        }
        return clean
    }

    /** La portada viaja como data URI para que el respaldo y la PWA la entiendan. */
    fun cover(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        require(clean.length <= MAX_COVER_LENGTH) {
            "La portada es demasiado grande."
        }
        require(isCoverDataUri(clean)) {
            "La portada no es una imagen válida."
        }
        return clean
    }

    fun isCoverDataUri(value: String): Boolean {
        if (!value.startsWith("data:image/")) return false
        val marker = value.indexOf(";base64,")
        if (marker <= "data:image/".length) return false
        if (value.any { it.isWhitespace() }) return false
        return value.length > marker + ";base64,".length
    }
}
