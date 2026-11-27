package com.amantran.app.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

class CardLoadException(message: String) : Exception(message)

/**
 * Turns the photo or PDF the host picks into the card image Amantran writes names on: at most
 * [MAX_SIDE] pixels on the long side (WhatsApp shrinks bigger photos anyway), saved as a JPEG.
 * All of this runs off the main thread so the screen never freezes while a card opens.
 */
object CardLoader {
    const val MAX_SIDE = 2000

    fun displayName(context: Context, uri: Uri): String = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "card"
    } catch (_: Exception) {
        "card"
    }

    fun isPdf(context: Context, uri: Uri): Boolean {
        val type = context.contentResolver.getType(uri) ?: ""
        return type == "application/pdf" || displayName(context, uri).lowercase().endsWith(".pdf")
    }

    fun pdfPageCount(context: Context, uri: Uri): Int = openPdf(context, uri) { it.pageCount }

    private fun <T> openPdf(context: Context, uri: Uri, block: (PdfRenderer) -> T): T {
        val fd = context.contentResolver.openFileDescriptor(uri, "r") ?: throw CardLoadException("Couldn't open the PDF.")
        try {
            val renderer = try {
                PdfRenderer(fd)
            } catch (_: SecurityException) {
                throw CardLoadException("This PDF is password-protected. Save it without a password and try again.")
            } catch (_: Exception) {
                throw CardLoadException("Couldn't read this PDF.")
            }
            return renderer.use(block)
        } finally {
            fd.close()
        }
    }

    /** One PDF page drawn on white, scaled so its long side is [longSide] pixels. */
    fun renderPdfPage(context: Context, uri: Uri, index: Int, longSide: Int = MAX_SIDE): Bitmap = openPdf(context, uri) { r ->
        if (r.pageCount == 0) throw CardLoadException("This PDF has no pages.")
        r.openPage(index.coerceIn(0, r.pageCount - 1)).use { page ->
            val scale = longSide.toFloat() / max(page.width, page.height)
            val w = (page.width * scale).roundToInt().coerceAtLeast(1)
            val h = (page.height * scale).roundToInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    /** Decodes a photo at a sensible size and turns it upright using its camera orientation. */
    fun decodeImage(context: Context, uri: Uri, longSide: Int = MAX_SIDE): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw CardLoadException("This file isn't a photo or PDF Amantran can open. Try a JPG, PNG or PDF.")
        }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw CardLoadException("Couldn't open this photo.")

        val rotation = try {
            resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }

        val scale = (longSide.toFloat() / max(decoded.width, decoded.height)).coerceAtMost(1f)
        if (rotation == 0f && scale == 1f) return decoded
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation)
        }
        val out = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (out !== decoded) decoded.recycle()
        return out
    }

    /** Saves a card picture as JPEG, replacing [target] only once the new file is complete. */
    fun saveJpeg(bitmap: Bitmap, target: File, quality: Int = 92) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            // Cards with transparency (PNG) get a white background, like paper.
            val opaque = if (bitmap.hasAlpha()) {
                Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also {
                    val c = android.graphics.Canvas(it)
                    c.drawColor(Color.WHITE)
                    c.drawBitmap(bitmap, 0f, 0f, null)
                }
            } else bitmap
            if (!opaque.compress(Bitmap.CompressFormat.JPEG, quality, out)) throw CardLoadException("Couldn't save the card.")
            if (opaque !== bitmap) opaque.recycle()
        }
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) throw CardLoadException("Couldn't save the card.")
        }
    }

    /** Reads the saved card at a size suited to the screen, for previews. */
    fun loadPreview(file: File, longSide: Int = 1400): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longSide) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun loadFull(file: File): Bitmap? = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
}
