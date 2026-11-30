package com.example.service.device

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class ImportedDocumentInfo(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val extractedText: String,
    val pagePreviewBase64List: List<String> = emptyList(),
    val importedAt: Long = System.currentTimeMillis()
)

class DocumentReader(private val context: Context) {

    suspend fun readDocument(uri: Uri): Result<ImportedDocumentInfo> = withContext(Dispatchers.IO) {
        try {
            val cr = context.contentResolver
            val mime = cr.getType(uri).orEmpty()
            var name = "document"
            var size = 0L

            cr.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }

            if (mime.contains("pdf") || name.lowercase().endsWith(".pdf")) {
                val pfd = cr.openFileDescriptor(uri, "r")
                    ?: return@withContext Result.failure(Exception("امکان باز کردن فایل PDF وجود ندارد."))
                val previews = mutableListOf<String>()
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val maxPages = minOf(renderer.pageCount, 3)
                        for (i in 0 until maxPages) {
                            renderer.openPage(i).use { page ->
                                val w = minOf(page.width * 2, 1280)
                                val h = (w * (page.height.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(1)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val baos = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                                bmp.recycle()
                                previews.add(Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
                            }
                        }
                    }
                }
                return@withContext Result.success(
                    ImportedDocumentInfo(
                        uriString = uri.toString(),
                        displayName = name,
                        mimeType = mime.ifBlank { "application/pdf" },
                        sizeBytes = size,
                        extractedText = "",
                        pagePreviewBase64List = previews
                    )
                )
            }

            // Plain text / JSON / CSV / Markdown
            val text = cr.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText().take(24000)
            }.orEmpty()

            Result.success(
                ImportedDocumentInfo(
                    uriString = uri.toString(),
                    displayName = name,
                    mimeType = mime.ifBlank { "text/plain" },
                    sizeBytes = size,
                    extractedText = text
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception("خطا در خواندن فایل: ${e.localizedMessage}"))
        }
    }

    suspend fun bitmapUriToBase64(uri: Uri, maxDim: Int = 1280): Result<String> = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception("تصویر قابل خواندن نیست."))
            val bmp = stream.use { android.graphics.BitmapFactory.decodeStream(it) }
                ?: return@withContext Result.failure(Exception("فایل تصویر معتبر نیست."))

            val scaled = scaleBitmap(bmp, maxDim)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, baos)
            if (scaled !== bmp) scaled.recycle()
            bmp.recycle()
            Result.success(Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = maxDim.toFloat() / maxSide
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
