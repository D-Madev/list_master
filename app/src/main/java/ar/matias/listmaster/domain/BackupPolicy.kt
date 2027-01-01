package ar.matias.listmaster.domain

import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Reglas del respaldo automático: cuándo toca, cómo se llama y cuáles se descartan. */
object BackupPolicy {
    const val PREFIX = "list-master-auto-"
    const val EXTENSION = ".json"
    const val MIN_INTERVAL_HOURS = 20L
    val KEEP_OPTIONS = listOf(3, 5, 10)
    const val DEFAULT_KEEP = 5

    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

    fun fileName(now: ZonedDateTime): String = PREFIX + now.format(stamp) + EXTENSION

    fun isAutoBackup(name: String): Boolean = name.startsWith(PREFIX) && name.endsWith(EXTENSION)

    fun isDue(last: Instant?, now: Instant): Boolean =
        last == null || Duration.between(last, now).toHours() >= MIN_INTERVAL_HOURS

    /** De los nombres que hay en la carpeta, los que sobran. Solo toca los propios. */
    fun toDelete(names: List<String>, keep: Int): List<String> =
        names.filter(::isAutoBackup).sortedDescending().drop(keep.coerceAtLeast(1))
}
