package ar.matias.listmaster.ui.components

import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import ar.matias.listmaster.domain.RichLinks
import ar.matias.listmaster.ui.theme.LocalExtendedColors

private const val URL_TAG = "URL"

/** Texto con links azules clickeables. Abre el navegador del sistema. */
@Suppress("DEPRECATION")
@Composable
fun RichText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = LocalExtendedColors.current.highlight,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onPlainClick: (() -> Unit)? = null,
) {
    val parts = remember(text) { RichLinks.parse(text) }
    if (parts.none { it.url != null }) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier,
        )
        return
    }
    val annotated = remember(parts, linkColor, color) {
        buildAnnotatedString {
            parts.forEach { part ->
                val url = part.url
                if (url == null) {
                    append(part.text)
                } else {
                    val start = length
                    pushStyle(
                        SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline,
                        ),
                    )
                    append(part.text)
                    pop()
                    addStringAnnotation(URL_TAG, url, start, length)
                }
            }
        }
    }
    val uriHandler = LocalUriHandler.current
    ClickableText(
        text = annotated,
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier,
        onClick = { offset ->
            val link = annotated.getStringAnnotations(URL_TAG, offset, offset).firstOrNull()
            if (link != null) {
                runCatching { uriHandler.openUri(link.item) }
            } else {
                onPlainClick?.invoke()
            }
        },
    )
}
