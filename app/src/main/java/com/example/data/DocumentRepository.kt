package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.example.docx.DocxParser
import com.example.docx.DocxWriter
import com.example.docx.PdfExporter
import com.example.docx.SampleDocxGenerator
import com.example.model.DocumentTag
import com.example.model.MathRun
import com.example.model.ParagraphBlock
import com.example.model.ParsedDocxDocument
import com.example.model.TextAlignment
import com.example.model.TextRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class DocumentRepository(
    private val context: Context,
    private val dao: DocumentDao,
) {
    val allDocuments: Flow<List<DocumentEntity>> = dao.observeAll()

    private val docsDir: File
        get() = File(context.filesDir, "docs").apply { if (!exists()) mkdirs() }

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    suspend fun seedStarterDocumentsIfNeeded() = withContext(Dispatchers.IO) {
        if (dao.count() > 0) return@withContext
        val seeded = SampleDocxGenerator.ensureStarterDocs(docsDir)
        val now = System.currentTimeMillis()
        seeded.forEachIndexed { idx, info ->
            dao.insert(
                DocumentEntity(
                    title = info.title,
                    fileName = info.file.name,
                    localPath = info.file.absolutePath,
                    tag = info.tag.name,
                    formulaCount = info.formulaCount,
                    lastOpenedAt = now - idx * 60_000L,
                    isSample = true,
                )
            )
        }
    }

    suspend fun getDocumentEntity(id: Long): DocumentEntity? = withContext(Dispatchers.IO) {
        dao.getById(id)
    }

    suspend fun importFromUri(uri: Uri): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        runCatching {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Non-persistable URI (e.g., Zalo/Telegram share cache) — local copy handles durability
            }

            val displayName = resolveDisplayName(uri) ?: "Tai_lieu_${System.currentTimeMillis()}.docx"
            val safeName = if (displayName.endsWith(".docx", ignoreCase = true)) displayName else "$displayName.docx"
            val destFile = File(docsDir, "${System.currentTimeMillis()}_$safeName")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Không thể đọc nội dung tệp đã chọn.")

            val parsed = FileInputStream(destFile).use { DocxParser.parse(it, safeName) }
            val guessedTag = guessTag(parsed.title, safeName)

            val entity = DocumentEntity(
                title = parsed.title,
                fileName = safeName,
                localPath = destFile.absolutePath,
                sourceUri = uri.toString(),
                tag = guessedTag.name,
                formulaCount = parsed.countFormulas(),
                lastOpenedAt = System.currentTimeMillis(),
                isSample = false,
            )
            val insertedId = dao.insert(entity)
            entity.copy(id = insertedId)
        }
    }

    suspend fun createBlankMathDocument(
        title: String,
        tag: DocumentTag,
    ): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title.trim().ifEmpty { "Bài tập Toán mới" }
            val slug = cleanTitle.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifEmpty { "bai_toan" }
            val fileName = "${slug}.docx"
            val file = File(docsDir, "${System.currentTimeMillis()}_$fileName")

            val initialDoc = ParsedDocxDocument(
                title = cleanTitle,
                fileName = fileName,
                blocks = listOf(
                    ParagraphBlock(
                        elements = listOf(TextRun(text = cleanTitle, isBold = true)),
                        alignment = TextAlignment.CENTER,
                        headingLevel = 1,
                    ),
                    ParagraphBlock(
                        elements = listOf(
                            TextRun(text = "Câu 1. ", isBold = true),
                            TextRun(text = "Tính giá trị biểu thức sau: "),
                            MathRun(latex = "A = \\frac{\\sqrt{x^2 + 1}}{x - 1}", isDisplayBlock = false),
                        ),
                    ),
                ),
            )

            FileOutputStream(file).use { out ->
                DocxWriter.writeDocx(initialDoc, out)
            }

            val entity = DocumentEntity(
                title = cleanTitle,
                fileName = fileName,
                localPath = file.absolutePath,
                tag = tag.name,
                formulaCount = initialDoc.countFormulas(),
                lastOpenedAt = System.currentTimeMillis(),
                isSample = false,
            )
            val id = dao.insert(entity)
            entity.copy(id = id)
        }
    }

    suspend fun loadParsedDocument(entity: DocumentEntity): Result<ParsedDocxDocument> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(entity.localPath)
                if (!file.exists()) {
                    throw IllegalStateException("Không tìm thấy file cục bộ: ${entity.fileName}")
                }
                val parsed = FileInputStream(file).use { DocxParser.parse(it, entity.fileName) }
                dao.updateMetadata(
                    id = entity.id,
                    title = parsed.title,
                    formulaCount = parsed.countFormulas(),
                    timestamp = System.currentTimeMillis(),
                )
                parsed
            }
        }

    suspend fun saveOverwrite(entity: DocumentEntity, document: ParsedDocxDocument): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val localFile = File(entity.localPath)
                val tempFile = File(docsDir, "tmp_${System.currentTimeMillis()}.docx")
                FileOutputStream(tempFile).use { out ->
                    DocxWriter.writeDocx(
                        document = document,
                        outputStream = out,
                        sourceDocxFile = if (localFile.exists()) localFile else null,
                    )
                }
                tempFile.copyTo(localFile, overwrite = true)
                tempFile.delete()

                // Also try writing back to original SAF URI if writable
                entity.sourceUri?.let { uriStr ->
                    runCatching {
                        val uri = Uri.parse(uriStr)
                        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                            FileInputStream(localFile).use { inp -> inp.copyTo(out) }
                        }
                    }
                }

                dao.updateMetadata(
                    id = entity.id,
                    title = document.title,
                    formulaCount = document.countFormulas(),
                    timestamp = System.currentTimeMillis(),
                )
            }
        }

    suspend fun saveCopyToUri(
        entity: DocumentEntity,
        document: ParsedDocxDocument,
        destinationUri: Uri,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(entity.localPath).takeIf { it.exists() }
            context.contentResolver.openOutputStream(destinationUri, "wt")?.use { out ->
                DocxWriter.writeDocx(document, out, sourceDocxFile = sourceFile)
            } ?: throw IllegalStateException("Không thể mở tệp đích để lưu bản sao.")
        }
    }

    suspend fun exportDocxForShare(entity: DocumentEntity, document: ParsedDocxDocument): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sourceFile = File(entity.localPath).takeIf { it.exists() }
                val outName = entity.fileName.removeSuffix(".docx") + "_MathDocx.docx"
                val outFile = File(exportsDir, outName)
                FileOutputStream(outFile).use { out ->
                    DocxWriter.writeDocx(document, out, sourceDocxFile = sourceFile)
                }
                outFile
            }
        }

    suspend fun exportPdfToCache(document: ParsedDocxDocument): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseName = document.fileName.removeSuffix(".docx")
                val pdfFile = File(exportsDir, "${baseName}.pdf")
                FileOutputStream(pdfFile).use { out ->
                    PdfExporter.export(document, out)
                }
                pdfFile
            }
        }

    suspend fun exportPdfToUri(document: ParsedDocxDocument, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    PdfExporter.export(document, out)
                } ?: throw IllegalStateException("Không thể ghi tệp PDF.")
            }
        }

    suspend fun updateTag(id: Long, tag: DocumentTag) = withContext(Dispatchers.IO) {
        dao.updateTag(id, tag.name)
    }

    suspend fun deleteDocument(entity: DocumentEntity) = withContext(Dispatchers.IO) {
        dao.deleteById(entity.id)
        runCatching { File(entity.localPath).delete() }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun guessTag(title: String, fileName: String): DocumentTag {
        val combined = "$title $fileName".lowercase()
        return when {
            combined.contains("đề") || combined.contains("de_") || combined.contains("kiem_tra") || combined.contains("thi") -> DocumentTag.EXAM
            combined.contains("giáo án") || combined.contains("giao_an") || combined.contains("bài giảng") -> DocumentTag.LESSON
            combined.contains("lời giải") || combined.contains("loi_giai") || combined.contains("đáp án") -> DocumentTag.SOLUTION
            else -> DocumentTag.OTHER
        }
    }
}
