package com.palan.hisaab.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Bill photos live in the app's private storage (nothing goes to the gallery or the cloud). Each
 * photo is downscaled once on the way in so a few hundred bills stay small, and transactions
 * refer to a photo by file name only.
 */
object BillPhotos {
    private const val MAX_STORED_PX = 1600
    private const val STORED_QUALITY = 82

    private fun dir(context: Context): File = File(context.filesDir, "bills").apply { mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    /** A fresh temp file in the camera folder (see res/xml/file_paths.xml) for the camera app to write into. */
    fun newCameraFile(context: Context): File =
        File(File(context.cacheDir, "camera").apply { mkdirs() }, "capture_${System.currentTimeMillis()}.jpg")

    /** Copies a picked image (gallery) into a temp file and stores it. Returns the stored file name, or null if it couldn't be read. */
    fun importFromUri(context: Context, uri: Uri): String? = runCatching {
        val temp = newCameraFile(context)
        context.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { input.copyTo(it) } } ?: return null
        importFromFile(context, temp).also { temp.delete() }
    }.getOrNull()

    /** Downscales, fixes rotation and stores [source] as a JPEG in the bills folder. Returns the stored file name. */
    fun importFromFile(context: Context, source: File): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_STORED_PX || bounds.outHeight / (sample * 2) >= MAX_STORED_PX) sample *= 2
        var bitmap = BitmapFactory.decodeFile(source.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest > MAX_STORED_PX) {
            val scale = MAX_STORED_PX.toFloat() / longest
            bitmap = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        }
        bitmap = rotateFromExif(source, bitmap)
        val name = "bill_${UUID.randomUUID()}.jpg"
        file(context, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, STORED_QUALITY, it) }
        name
    }.getOrNull()

    private fun rotateFromExif(source: File, bitmap: Bitmap): Bitmap {
        val degrees = when (ExifInterface(source.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    }

    /** A small decoded copy for thumbnails and the viewer. */
    fun decodeSampled(context: Context, name: String, maxPx: Int): Bitmap? = runCatching {
        val f = file(context, name)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    /** The photo as base64 JPEG (longest side ≤ [maxPx]) for sending to an AI service. */
    fun toBase64Jpeg(context: Context, name: String, maxPx: Int = 1568): String? {
        val bitmap = decodeSampled(context, name, maxPx) ?: return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun delete(context: Context, name: String?) {
        if (name != null) runCatching { file(context, name).delete() }
    }

    /**
     * Deletes bill files no transaction refers to any more (deleted transactions or accounts,
     * replaced photos, cancelled captures). Files younger than an hour are kept so a photo that is
     * still being attached is never removed from under the user.
     */
    fun sweepOrphans(context: Context, referenced: Set<String>) {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir(context).listFiles()?.forEach { f ->
            if (f.name !in referenced && f.lastModified() < cutoff) f.delete()
        }
    }
}
