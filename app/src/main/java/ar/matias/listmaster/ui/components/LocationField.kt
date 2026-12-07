package ar.matias.listmaster.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.BuildConfig
import ar.matias.listmaster.R
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Un lugar encontrado para la ubicación de una tarea. */
data class PlaceSuggestion(
    val label: String,
    val lat: Double,
    val lon: Double,
)

/**
 * Búsqueda de lugares con Nominatim. Sólo funciona con internet; si no hay red
 * devuelve listas vacías y la ubicación se puede escribir a mano igual.
 */
object PlaceSearch {

    private const val SEARCH_URL = "https://nominatim.openstreetmap.org/search"
    private val USER_AGENT = "ListMaster-Android/${BuildConfig.VERSION_NAME} (app personal)"

    suspend fun search(query: String, limit: Int = 5): List<PlaceSuggestion> {
        val clean = query.trim()
        if (clean.length < 3) return emptyList()
        return withContext(Dispatchers.IO) {
            val url = buildString {
                append(SEARCH_URL)
                append("?format=jsonv2&limit=")
                append(limit)
                append("&accept-language=es&q=")
                append(URLEncoder.encode(clean, "UTF-8"))
            }
            runCatching {
                val connection = open(url)
                try {
                    if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                        return@runCatching emptyList()
                    }
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    parse(body)
                } finally {
                    connection.disconnect()
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun first(query: String): PlaceSuggestion? = search(query, limit = 1).firstOrNull()

    private fun parse(body: String): List<PlaceSuggestion> {
        val array = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
        val seen = mutableSetOf<String>()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val label = item.optString("display_name").trim()
                if (label.isEmpty() || !seen.add(label)) continue
                val lat = item.optString("lat").toDoubleOrNull() ?: continue
                val lon = item.optString("lon").toDoubleOrNull() ?: continue
                add(PlaceSuggestion(label, lat, lon))
            }
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
}

/**
 * Vista previa del lugar elegido. Es una tarjeta local, sin mosaicos: abre
 * OpenStreetMap en el navegador o en la app de mapas. Así no depende de la
 * política de uso de mosaicos y nunca queda un recuadro roto sin conexión.
 */
@Composable
fun LocationMiniMap(
    place: PlaceSuggestion,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    val lat = String.format(java.util.Locale.US, "%.6f", place.lat)
    val lon = String.format(java.util.Locale.US, "%.6f", place.lon)
    val url = "https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=17/$lat/$lon"
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceVariant)
            .border(1.dp, scheme.outline, shape)
            .clickable {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                runCatching { context.startActivity(intent) }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_place),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = scheme.onPrimary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = place.label,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 2,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Abrir en mapas",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
            )
        }
    }
}
