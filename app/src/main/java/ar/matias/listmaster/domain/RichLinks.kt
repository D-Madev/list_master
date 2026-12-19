package ar.matias.listmaster.domain

/** Un tramo de texto de una descripción: plano o con un link http(s) seguro. */
data class RichLinkPart(
    val text: String,
    val url: String? = null,
)

/**
 * Vínculos en descripciones al estilo markdown `[texto](https://…)` o una URL
 * pegada suelta. Solo se aceptan http(s): cualquier otro esquema queda como
 * texto plano, igual que en la PWA.
 */
object RichLinks {

    private val TOKEN = Regex(
        """\[([^\]\n]+)\]\((https?://[^\s)]+)\)|(https?://[^\s<>"']+)""",
        RegexOption.IGNORE_CASE,
    )

    fun isSafeUrl(raw: String): Boolean {
        if (raw.isBlank() || raw.any { it.isWhitespace() }) return false
        return try {
            val url = java.net.URL(raw)
            val protocol = url.protocol.lowercase()
            (protocol == "http" || protocol == "https") && !url.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun trimTrailingUrl(raw: String): Pair<String, String> {
        var url = raw
        var trailing = ""
        while (url.length > 1) {
            val last = url.last()
            if (last in ".,;:!?") {
                trailing = last + trailing
                url = url.dropLast(1)
                continue
            }
            if (last == ')') {
                val opens = url.count { it == '(' }
                val closes = url.count { it == ')' }
                if (closes > opens) {
                    trailing = last + trailing
                    url = url.dropLast(1)
                    continue
                }
            }
            break
        }
        return url to trailing
    }

    /** Partes en orden, sin perder ni un carácter del texto original. */
    fun parse(value: String): List<RichLinkPart> {
        if (value.isEmpty()) return emptyList()
        val parts = mutableListOf<RichLinkPart>()
        var last = 0

        fun addPlain(text: String) {
            if (text.isNotEmpty()) parts.add(RichLinkPart(text))
        }

        for (match in TOKEN.findAll(value)) {
            addPlain(value.substring(last, match.range.first))
            val labeled = match.groups[1]
            val urlGroup = match.groups[2]
            if (labeled != null && urlGroup != null) {
                val url = urlGroup.value
                if (isSafeUrl(url)) {
                    val label = labeled.value.trim().ifEmpty { url }
                    parts.add(RichLinkPart(label, url))
                } else {
                    addPlain(match.value)
                }
            } else {
                val raw = match.value
                val (url, trailing) = trimTrailingUrl(raw)
                if (isSafeUrl(url)) {
                    parts.add(RichLinkPart(url, url))
                    addPlain(trailing)
                } else {
                    addPlain(raw)
                }
            }
            last = match.range.last + 1
        }
        addPlain(value.substring(last))
        return parts
    }
}
