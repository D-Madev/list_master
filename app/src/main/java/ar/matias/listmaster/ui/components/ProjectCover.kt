package ar.matias.listmaster.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.domain.model.MAX_COVER_LENGTH
import ar.matias.listmaster.ui.theme.LocalExtendedColors
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

private const val MAX_COVER_DIMENSION = 1280
private const val MAX_DECODE_DIMENSION = 2560
private const val MAX_DRAW_DIMENSION = 1600
private const val CACHE_BYTES = 12 * 1024 * 1024

/**
 * Las portadas se guardan como data URI y se comparten en toda la app. El
 * caché evita decodificar la misma imagen en la fila, la tarjeta y el detalle.
 */
private object CoverImages {
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    fun get(cover: String): Bitmap? = cache.get(cover)

    fun put(cover: String, bitmap: Bitmap) {
        cache.put(cover, bitmap)
    }

    fun decode(cover: String): Bitmap? = runCatching {
        val comma = cover.indexOf(',')
        if (comma <= 0 || !cover.substring(0, comma).contains(";base64", ignoreCase = true)) {
            return null
        }
        val bytes = Base64.decode(cover.substring(comma + 1), Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                inSampleSize = drawSampleSize(bounds.outWidth, bounds.outHeight)
            }
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }.getOrNull()

    private fun drawSampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= MAX_DRAW_DIMENSION || height / (sample * 2) >= MAX_DRAW_DIMENSION) {
            sample *= 2
        }
        return sample
    }
}

@Composable
fun rememberCoverBitmap(cover: String?): Bitmap? = remember(cover) {
    if (cover.isNullOrBlank()) {
        null
    } else {
        CoverImages.get(cover) ?: CoverImages.decode(cover)?.also { CoverImages.put(cover, it) }
    }
}

/** Portada ya validada, recortada a la forma que pida quien la muestra. */
@Composable
fun ProjectCoverImage(
    cover: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap = rememberCoverBitmap(cover)
    Box(
        modifier = modifier
            .clip(shape)
            .background(LocalExtendedColors.current.surfaceAlt),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Toma una imagen elegida por el usuario, la orienta según su EXIF, la achica a
 * un tamaño razonable y la devuelve como data URI JPEG. Así la portada viaja en
 * Room, en el respaldo JSON y en la sesión web sin depender de archivos sueltos.
 */
object ProjectCoverEncoder {

    fun fromUri(context: Context, uri: Uri): String? {
        val decoded = decodeScaled(context, uri) ?: return null
        val oriented = applyOrientation(context, uri, decoded)
        val scaled = scaleToFit(oriented, MAX_COVER_DIMENSION)

        var quality = 76
        var bytes = compress(scaled, quality)
        var dataUri = toDataUri(bytes)
        while (dataUri.length > MAX_COVER_LENGTH && quality > 40) {
            quality -= 10
            bytes = compress(scaled, quality)
            dataUri = toDataUri(bytes)
        }
        if (dataUri.length > MAX_COVER_LENGTH) {
            val smaller = scaleToFit(scaled, MAX_COVER_DIMENSION / 2)
            dataUri = toDataUri(compress(smaller, 60))
        }
        return dataUri.takeIf { it.length <= MAX_COVER_LENGTH }
    }

    private fun decodeScaled(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_DECODE_DIMENSION)
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }

    private fun sampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        while (maxOf(width, height) / sample > maxDimension * 2) sample *= 2
        return sample
    }

    private fun applyOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleToFit(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest
        val width = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    private fun compress(bitmap: Bitmap, quality: Int): ByteArray {
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
        return output.toByteArray()
    }

    private fun toDataUri(bytes: ByteArray): String =
        "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
}
