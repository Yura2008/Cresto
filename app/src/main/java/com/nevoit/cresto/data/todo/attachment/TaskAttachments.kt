// Personal V4: one original image per task; no database schema change.
package com.nevoit.cresto.data.todo.attachment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import android.util.Base64
import android.webkit.MimeTypeMap
import com.nevoit.cresto.data.todo.TodoItem
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TaskAttachments {
    private const val MAX_BYTES = 15 * 1024 * 1024
    @Volatile private var app: Context? = null
    fun initialize(context: Context) { app = context.applicationContext }

    private fun path(todo: TodoItem): File? {
        val context = app ?: return null
        if (todo.id <= 0) return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(todo.creationDateTime.toString().toByteArray(Charsets.UTF_8))
            .take(12).joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(File(context.filesDir, "task_attachments"), "${todo.id}-$digest.img")
    }

    fun file(todo: TodoItem): File? = path(todo)?.let { candidate ->
        if (candidate.isFile && candidate.length() in 1..MAX_BYTES.toLong()) candidate else null
    }

    private fun mime(file: File): String? = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, this)
    }.let { if (it.outWidth > 0 && it.outHeight > 0) it.outMimeType?.takeIf { type -> type.startsWith("image/") } else null }

    fun contentType(file: File): String = mime(file) ?: "image/*"
    fun displayName(file: File): String = "attachment." +
        (MimeTypeMap.getSingleton().getExtensionFromMimeType(contentType(file)) ?: "img")

    private fun store(todo: TodoItem, input: InputStream): File {
        val dest = requireNotNull(path(todo))
        requireNotNull(dest.parentFile).mkdirs()
        val temp = File.createTempFile("import-", ".tmp", dest.parentFile)
        try {
            temp.outputStream().use { out ->
                val buffer = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_BYTES) { "Image too large" }
                    out.write(buffer, 0, n)
                }
            }
            require(mime(temp) != null) { "Invalid image" }
            val atomic = AtomicFile(dest)
            val stream = atomic.startWrite()
            try {
                temp.inputStream().use { it.copyTo(stream) }
                atomic.finishWrite(stream)
            } catch (e: Exception) {
                atomic.failWrite(stream)
                throw e
            }
            return dest
        } finally { temp.delete() }
    }

    suspend fun attach(context: Context, todo: TodoItem, uri: Uri): File = withContext(Dispatchers.IO) {
        requireNotNull(context.contentResolver.openInputStream(uri)).use { store(todo, it) }
    }

    fun remove(todo: TodoItem) { path(todo)?.let { AtomicFile(it).delete() } }
    fun exportBase64(todo: TodoItem): String? = file(todo)?.let {
        Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)
    }
    fun importBase64(todo: TodoItem, encoded: String) {
        require(encoded.length <= ((MAX_BYTES + 2) / 3) * 4)
        Base64.decode(encoded, Base64.DEFAULT).inputStream().use { store(todo, it) }
    }

    fun thumbnail(todo: TodoItem, maxSide: Int): Bitmap? {
        val f = file(todo) ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
            val bitmap = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
            if (scale == 1f) bitmap else Bitmap.createScaledBitmap(bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
                .also { if (it !== bitmap) bitmap.recycle() }
        }.getOrNull()
    }
}
