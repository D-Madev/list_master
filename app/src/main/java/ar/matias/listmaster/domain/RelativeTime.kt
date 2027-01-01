package ar.matias.listmaster.domain

import java.time.Duration
import java.time.Instant

/** «hace 3 min», en español rioplatense y sin depender de Android. */
object RelativeTime {
    fun format(then: Instant, now: Instant): String {
        val s = Duration.between(then, now).seconds
        return when {
            s < 45 -> "hace un momento"
            s < 90 -> "hace 1 min"
            s < 3_600 -> "hace ${s / 60} min"
            s < 86_400 -> "hace ${s / 3_600} h"
            else -> "hace ${s / 86_400} ${if (s / 86_400 == 1L) "día" else "días"}"
        }
    }

    fun formatIso(iso: String?, now: Instant): String? =
        iso?.let { runCatching { format(Instant.parse(it), now) }.getOrNull() }
}
