package ar.matias.listmaster.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ar.matias.listmaster.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan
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
 * Búsqueda de lugares y mosaicos del mapa. Usa Nominatim y OpenStreetMap, así
 * que sólo funciona con internet; si no hay red devuelve listas vacías y la
 * ubicación se puede escribir a mano igual.
 */
object PlaceSearch {

    private const val SEARCH_URL = "https://nominatim.openstreetmap.org/search"
    private const val TILE_URL = "https://tile.openstreetmap.org"
    private val USER_AGENT = "ListMaster-Android/${BuildConfig.VERSION_NAME} (app personal)"

    private val tileCache = LruCache<String, ImageBitmap>(48)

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

    /** Mosaicos alrededor del punto; el mapa dibuja sólo los que llegan. */
    suspend fun tiles(lat: Double, lon: Double, zoom: Int = 17): Map<TileRef, ImageBitmap> =
        withContext(Dispatchers.IO) {
            val centerX = lonToTile(lon, zoom)
            val centerY = latToTile(lat, zoom)
            val baseX = floor(centerX).toInt()
            val baseY = floor(centerY).toInt()
            val limit = 1 shl zoom
            val result = mutableMapOf<TileRef, ImageBitmap>()
            for (dx in -1..1) {
                for (dy in -1..1) {
                    val x = baseX + dx
                    val y = baseY + dy
                    if (x < 0 || y < 0 || x >= limit || y >= limit) continue
                    val image = tile(zoom, x, y) ?: continue
                    result[TileRef(zoom, x, y)] = image
                }
            }
            result
        }

    private fun tile(zoom: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$zoom/$x/$y"
        tileCache.get(key)?.let { return it }
        return runCatching {
            val connection = open("$TILE_URL/$key.png")
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                bitmap?.asImageBitmap()?.also { tileCache.put(key, it) }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    internal fun lonToTile(lon: Double, zoom: Int): Double {
        val limit = (1 shl zoom).toDouble()
        return (lon.coerceIn(-180.0, 180.0) + 180.0) / 360.0 * limit
    }

    internal fun latToTile(lat: Double, zoom: Int): Double {
        val limit = (1 shl zoom).toDouble()
        val clamped = lat.coerceIn(-MAX_LATITUDE, MAX_LATITUDE)
        val radians = clamped * PI / 180.0
        return (1.0 - ln(tan(radians) + 1.0 / cos(radians)) / PI) / 2.0 * limit
    }

    private const val MAX_LATITUDE = 85.05112878
}

data class TileRef(val zoom: Int, val x: Int, val y: Int)

/**
 * Oscurece los mosaicos estándar de OpenStreetMap: invierte los colores y gira
 * el tono, así el mapa acompaña el tema oscuro y los parques quedan en verde
 * oscuro. El pin se dibuja después, por eso conserva su rojo.
 */
private val DarkMapFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.3859f, -1.1196f, -0.1127f, 0f, 226.032f,
            -0.3335f, -0.4001f, -0.1127f, 0f, 226.032f,
            -0.3335f, -1.1196f, 0.6067f, 0f, 226.032f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

/**
 * Vista previa del mapa del lugar elegido. Pinta unos mosaicos de
 * OpenStreetMap con un marcador en el centro y la atribución que pide la
 * licencia. Sin conexión queda el pin sobre el fondo, sin inventar calles.
 */
@Composable
fun LocationMiniMap(
    place: PlaceSuggestion,
    modifier: Modifier = Modifier,
) {
    val tiles by produceState(
        initialValue = emptyMap<TileRef, ImageBitmap>(),
        key1 = place.lat,
        key2 = place.lon,
    ) {
        value = PlaceSearch.tiles(place.lat, place.lon)
    }
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .height(150.dp)
            .clip(shape)
            .background(Color(0xFF1D201F))
            .border(1.dp, MaterialTheme.colorScheme.outline, shape),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Siempre dibujamos el fondo oscuro y el pin, aunque aún no carguen los mosaicos
            drawPin(
                tip = Offset(size.width / 2f, size.height / 2f),
                height = 30.dp.toPx(),
                color = Color(0xFFC2403A),
            )
            if (tiles.isNotEmpty()) {
                drawTiles(place, tiles)
            } else {
                // Fallback: mostrar una X centered cuando no hay mosaicos disponibles
                val center = Offset(size.width / 2f, size.height / 2f)
                // Dibujar una X usando las funciones de dibujo de Compose
                drawLine(
                    start = center - Offset(60f, 60f),
                    end = center + Offset(60f, 60f),
                    color = Color(0xFF888888).copy(alpha = 0.5f),
                    strokeWidth = 2f,
                )
                drawLine(
                    start = center - Offset(60f, -60f),
                    end = center + Offset(60f, -60f),
                    color = Color(0xFF888888).copy(alpha = 0.5f),
                    strokeWidth = 2f,
                )
            }
        }
        Text(
            text = "© OpenStreetMap",
            fontSize = 9.sp,
            color = Color(0xFF303030),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.82f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

private fun DrawScope.drawTiles(
    place: PlaceSuggestion,
    tiles: Map<TileRef, ImageBitmap>,
) {
    val zoom = tiles.keys.first().zoom
    // Un mosaico cubre el alto del recuadro; a lo ancho entran dos y un poco.
    val scale = size.height / 256f
    val centerX = PlaceSearch.lonToTile(place.lon, zoom) * 256.0
    val centerY = PlaceSearch.latToTile(place.lat, zoom) * 256.0
    val tileSize = 256f * scale
    val halfWidth = size.width / 2f
    val halfHeight = size.height / 2f

    tiles.forEach { (ref, image) ->
        val left = ((ref.x * 256.0 - centerX) * scale).toFloat() + halfWidth
        val top = ((ref.y * 256.0 - centerY) * scale).toFloat() + halfHeight
        if (left > size.width || top > size.height || left + tileSize < 0f || top + tileSize < 0f) {
            return@forEach
        }
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(
                (256f * scale).roundToInt().coerceAtLeast(1),
                (256f * scale).roundToInt().coerceAtLeast(1),
            ),
            colorFilter = DarkMapFilter,
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** Pin clásico con la punta apoyada en [tip]. */
private fun DrawScope.drawPin(tip: Offset, height: Float, color: Color) {
    val radius = height * 0.32f
    val centerY = tip.y - height + radius
    val body = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - radius * 0.78f, centerY + radius * 0.5f)
        lineTo(tip.x + radius * 0.78f, centerY + radius * 0.5f)
        close()
    }
    drawPath(body, color)
    drawCircle(color = color, radius = radius, center = Offset(tip.x, centerY))
    drawCircle(
        color = Color.White,
        radius = radius * 0.38f,
        center = Offset(tip.x, centerY),
    )
}
