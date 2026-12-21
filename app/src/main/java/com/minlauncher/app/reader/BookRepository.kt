package com.minlauncher.app.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.minlauncher.app.model.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resolves SAF document metadata and opens PDF/EPUB files read-only.
 */
class BookRepository(private val context: Context) {

    data class BookMetadata(
        val title: String,
        val format: BookFormat
    )

    fun takePersistableReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun inspectBook(uri: Uri): BookMetadata? {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        var displayName: String? = null

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx)
                }
            }
        }

        val name = displayName?.trim().takeUnless { it.isNullOrEmpty() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.trim()
            ?: "Book"

        val format = when {
            mime.equals("application/pdf", ignoreCase = true) ||
                name.endsWith(".pdf", ignoreCase = true) -> BookFormat.PDF
            mime.equals("application/epub+zip", ignoreCase = true) ||
                name.endsWith(".epub", ignoreCase = true) -> BookFormat.EPUB
            else -> return null
        }

        val cleanTitle = name
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .removeSuffix(".epub")
            .removeSuffix(".EPUB")
            .ifBlank { "Untitled" }

        return BookMetadata(title = cleanTitle, format = format)
    }

    suspend fun loadEpubIndex(uri: Uri, fallbackTitle: String): EpubBookIndex = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            EpubParser.parseIndex(stream, fallbackTitle)
        } ?: throw IllegalStateException("Unable to open EPUB stream")
    }

    suspend fun loadEpubChapter(uri: Uri, chapterRef: EpubChapterRef): EpubChapter = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            EpubParser.parseChapter(stream, chapterRef)
        } ?: throw IllegalStateException("Unable to open EPUB stream")
    }

    suspend fun openPdf(uri: Uri): PdfDocumentSession = withContext(Dispatchers.IO) {
        PdfDocumentSession.open(context, uri)
    }
}
