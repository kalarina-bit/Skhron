package cc.skysparkle.skhron

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.AtomicFile
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException

/** App state in one file; AtomicFile keeps it intact if the phone dies. */
class Store(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "state.json"))

    fun load(): Saved = runCatching { AppJson.decodeFromString<Saved>(file.readFully().decodeToString()) }.getOrElse {
        // Keep a broken file, it may hold unsent places.
        if (file.baseFile.exists()) file.baseFile.copyTo(File(file.baseFile.path + ".broken"), overwrite = true)
        Saved()
    }

    @Synchronized fun save(s: Saved) {
        val out = file.startWrite()
        try {
            out.write(AppJson.encodeToString(Saved.serializer(), s).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }
}

class Photos(private val context: Context) {
    private val dir = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(id: String) = File(dir, "$id.jpg")
    fun delete(id: String) { file(id).delete() }

    /** Re-encodes to at most 1920 px, which also drops EXIF, GPS and the phone model. */
    fun import(uri: Uri, id: String) {
        val resolver = context.contentResolver
        fun open() = resolver.openInputStream(uri) ?: throw IOException("no stream")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (longSide <= 0) throw IOException("not an image")
        var sample = 1
        while (longSide / (sample * 2) >= MAX_SIDE) sample *= 2
        var bmp = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw IOException("not an image")
        val k = MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
        if (k < 1) bmp = bmp.scale((bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1))
        val exif = runCatching { open().use { ExifInterface(it) } }.getOrNull()
        if (exif != null && (exif.rotationDegrees != 0 || exif.isFlipped)) {
            val m = Matrix().apply { if (exif.isFlipped) postScale(-1f, 1f); postRotate(exif.rotationDegrees.toFloat()) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        file(id).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    private companion object { const val MAX_SIDE = 1920 }
}
