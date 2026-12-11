package com.palan.hisaab.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * Account photos (avatars) live in the app's private storage, separate from bill photos. Each is
 * centre-cropped to a square and shrunk to 512px on the way in, so a long contact list stays tiny.
 */
object AccountPhotos {
    private const val SIZE_PX = 512
    private const val QUALITY = 85

    private fun dir(context: Context): File = File(context.filesDir, "avatars").apply { mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    /** Stores a picked or contact photo. Returns the stored file name, or null if it couldn't be read. */
    fun importFromUri(context: Context, uri: Uri): String? = runCatching {
        val temp = BillPhotos.newCameraFile(context)
        context.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { input.copyTo(it) } } ?: return null
        importFromFile(context, temp).also { temp.delete() }
    }.getOrNull()

    /** Crops [source] to a centred square, fixes its rotation, shrinks it and stores it as a JPEG. */
    fun importFromFile(context: Context, source: File): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE_PX) sample *= 2
        var bitmap = BitmapFactory.decodeFile(source.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        bitmap = rotateFromExif(source, bitmap)
        val side = minOf(bitmap.width, bitmap.height)
        bitmap = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        if (side > SIZE_PX) bitmap = Bitmap.createScaledBitmap(bitmap, SIZE_PX, SIZE_PX, true)
        val name = "avatar_${UUID.randomUUID()}.jpg"
        file(context, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        name
    }.getOrNull()

    private fun rotateFromExif(source: File, bitmap: Bitmap): Bitmap {
        val degrees = runCatching {
            when (ExifInterface(source.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (degrees == 0f) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    }

    fun decode(context: Context, name: String, maxPx: Int = 256): Bitmap? = runCatching {
        val f = file(context, name)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx) sample *= 2
        BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    fun delete(context: Context, name: String?) {
        if (name != null) runCatching { file(context, name).delete() }
    }

    /** Removes avatar files no account refers to any more (deleted accounts, replaced photos). Files under an hour old are kept. */
    fun sweepOrphans(context: Context, referenced: Set<String>) {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir(context).listFiles()?.forEach { f -> if (f.name !in referenced && f.lastModified() < cutoff) f.delete() }
    }
}
