package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class AttachmentManager(private val context: Context) {

  private val attachmentsDir: File
    get() = File(context.filesDir, "attachments").apply { mkdirs() }

  private val galleryDir: File
    get() = File(context.filesDir, "gallery").apply { mkdirs() }

  suspend fun importUri(uri: Uri, userId: String, forceImage: Boolean): Result<AttachmentEntity> =
    withContext(Dispatchers.IO) {
      try {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri) ?: if (forceImage) "image/jpeg" else "application/octet-stream"
        var displayName = "attachment"
        var sizeBytes = 0L

        resolver.query(uri, null, null, null, null)?.use { cursor ->
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (cursor.moveToFirst()) {
            if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
            if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
          }
        }

        if (sizeBytes > MAX_FILE_BYTES) {
          return@withContext Result.failure(
            IllegalArgumentException("File exceeds 15 MB limit.")
          )
        }

        val id = UUID.randomUUID().toString()
        val ext = displayName.substringAfterLast('.', if (forceImage) "jpg" else "bin")
          .take(10)
          .lowercase()
          .ifBlank { "bin" }
        val targetFile = File(attachmentsDir, "$id.$ext")

        resolver.openInputStream(uri)?.use { input ->
          FileOutputStream(targetFile).use { output ->
            val copied = input.copyTo(output)
            if (sizeBytes == 0L) sizeBytes = copied
          }
        } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file."))

        if (targetFile.length() > MAX_FILE_BYTES) {
          targetFile.delete()
          return@withContext Result.failure(IllegalArgumentException("File exceeds 15 MB limit."))
        }

        val isImage = forceImage || rawMime.startsWith("image/")
        val extractedText = if (!isImage) extractReadableText(targetFile, rawMime, displayName) else ""

        Result.success(
          AttachmentEntity(
            id = id,
            userId = userId,
            displayName = displayName,
            mimeType = rawMime,
            localPath = targetFile.absolutePath,
            sizeBytes = targetFile.length(),
            isImage = isImage,
            extractedText = extractedText,
          )
        )
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun encodeImageBase64(localPath: String, maxDimension: Int = 1280): String? =
    withContext(Dispatchers.IO) {
      try {
        val file = File(localPath)
        if (!file.exists()) return@withContext null
        val original = BitmapFactory.decodeFile(file.absolutePath) ?: return@withContext null
        val scaled = scaleBitmapIfNeeded(original, maxDimension)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        if (scaled !== original) scaled.recycle()
        original.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
      } catch (_: Exception) {
        null
      }
    }

  suspend fun saveGalleryBitmap(bitmap: Bitmap, prefix: String = "nova"): String =
    withContext(Dispatchers.IO) {
      val file = File(galleryDir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
      FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
      file.absolutePath
    }

  suspend fun saveGalleryBytes(bytes: ByteArray, prefix: String = "nova"): String =
    withContext(Dispatchers.IO) {
      val file = File(galleryDir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
      FileOutputStream(file).use { out ->
        out.write(bytes)
      }
      file.absolutePath
    }

  suspend fun exportImageToPictures(localPath: String, title: String): Result<String> =
    withContext(Dispatchers.IO) {
      try {
        val source = File(localPath)
        if (!source.exists()) {
          return@withContext Result.failure(IllegalStateException("Image file not found."))
        }
        val cleanName = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "nova_image" }
        val fileName = "${cleanName}_${System.currentTimeMillis()}.png"

        val values = ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
          put(MediaStore.Images.Media.MIME_TYPE, "image/png")
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NOVA AI Studio")
            put(MediaStore.Images.Media.IS_PENDING, 1)
          }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
          ?: return@withContext Result.failure(IllegalStateException("Failed to create MediaStore entry."))

        resolver.openOutputStream(uri)?.use { out ->
          source.inputStream().use { input -> input.copyTo(out) }
        } ?: return@withContext Result.failure(IllegalStateException("Failed to write exported image."))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          values.clear()
          values.put(MediaStore.Images.Media.IS_PENDING, 0)
          resolver.update(uri, values, null, null)
        }
        Result.success(fileName)
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun extractReadableText(file: File, mimeType: String, displayName: String): String {
    val textExtensions = setOf("txt", "md", "json", "csv", "kt", "java", "py", "js", "ts", "xml", "yaml", "yml", "log", "html", "sql")
    val ext = displayName.substringAfterLast('.', "").lowercase()
    if (!mimeType.startsWith("text/") && ext !in textExtensions) {
      return "[Binary/Document file: $displayName ($mimeType, ${file.length() / 1024} KB)]"
    }
    return try {
      file.bufferedReader().use { reader ->
        val buffer = CharArray(MAX_EXTRACTED_CHARS)
        val count = reader.read(buffer)
        if (count > 0) String(buffer, 0, count) else ""
      }
    } catch (_: Exception) {
      ""
    }
  }

  private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= maxDim && height <= maxDim) return bitmap
    val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
    val targetW = (width * ratio).toInt().coerceAtLeast(1)
    val targetH = (height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
  }

  companion object {
    private const val MAX_FILE_BYTES = 15L * 1024L * 1024L
    private const val MAX_EXTRACTED_CHARS = 24000
  }
}
