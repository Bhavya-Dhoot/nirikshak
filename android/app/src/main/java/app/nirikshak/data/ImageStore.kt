package app.nirikshak.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/** App-private copies of inspected photos. Never uploaded unless a second opinion is allowed to send the image. */
class ImageStore(context: Context) {
    private val dir = File(context.filesDir, "inspections").apply { mkdirs() }

    private fun file(id: String) = File(dir, "$id.jpg")

    fun save(id: String, bitmap: Bitmap) {
        val long = maxOf(bitmap.width, bitmap.height)
        val b = if (long > MAX_EDGE) {
            val s = MAX_EDGE.toFloat() / long
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * s).toInt(), (bitmap.height * s).toInt(), true)
        } else bitmap
        file(id).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    fun pathFor(id: String): String? = file(id).takeIf { it.exists() }?.absolutePath

    fun load(id: String): Bitmap? = pathFor(id)?.let { BitmapFactory.decodeFile(it) }

    private companion object { const val MAX_EDGE = 1024 }
}
