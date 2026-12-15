package com.example.pdf

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.CoverLetterDoc
import com.example.data.model.ResumeDoc
import com.example.data.model.ResumeTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object PdfExporter {

    private const val PAGE_WIDTH = 612  // US Letter 8.5in * 72pt
    private const val PAGE_HEIGHT = 792 // US Letter 11in * 72pt
    private const val MARGIN_X = 46f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 44f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN_X

    private class PageCursor(private val pdf: PdfDocument) {
        private var pageNumber = 1
        var page: PdfDocument.Page = pdf.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        )
            private set
        var canvas: Canvas = page.canvas
            private set
        var y: Float = MARGIN_TOP

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                pdf.finishPage(page)
                pageNumber++
                page = pdf.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                canvas = page.canvas
                y = MARGIN_TOP
            }
        }

        fun finish() {
            pdf.finishPage(page)
        }
    }

    suspend fun writeResumePdf(outputStream: OutputStream, resume: ResumeDoc) = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        try {
            val cursor = PageCursor(pdf)
            val template = resume.templateEnum()

            val primaryTypeface = when (template) {
                ResumeTemplate.CLASSIC_EXECUTIVE -> Typeface.SERIF
                ResumeTemplate.MODERN_SLATE -> Typeface.SANS_SERIF
                ResumeTemplate.MINIMAL_MONO -> Typeface.MONOSPACE
            }
            val bodyTypeface = when (template) {
                ResumeTemplate.CLASSIC_EXECUTIVE -> Typeface.SERIF
                ResumeTemplate.MODERN_SLATE, ResumeTemplate.MINIMAL_MONO -> Typeface.SANS_SERIF
            }
            val accentColor = when (template) {
                ResumeTemplate.CLASSIC_EXECUTIVE -> Color.rgb(27, 42, 91)
                ResumeTemplate.MODERN_SLATE -> Color.rgb(224, 82, 34)
                ResumeTemplate.MINIMAL_MONO -> Color.rgb(25, 31, 46)
            }
            val darkInk = Color.rgb(18, 23, 38)
            val mutedInk = Color.rgb(75, 85, 105)
            val dividerColor = Color.rgb(212, 218, 232)

            // Top accent bar for Modern Slate
            if (template == ResumeTemplate.MODERN_SLATE) {
                val barPaint = Paint().apply { color = accentColor }
                cursor.canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 10f, barPaint)
            }

            // Header: Full Name
            val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (template == ResumeTemplate.CLASSIC_EXECUTIVE) accentColor else darkInk
                textSize = 21f
                typeface = Typeface.create(primaryTypeface, Typeface.BOLD)
            }
            drawWrappedText(cursor, resume.fullName.ifBlank { resume.title }, namePaint, 4f)

            if (resume.headline.isNotBlank()) {
                val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    textSize = 11.5f
                    typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
                }
                drawWrappedText(cursor, resume.headline, headlinePaint, 4f)
            }

            val contactLine = listOf(resume.email, resume.phone, resume.location, resume.links)
                .filter { it.isNotBlank() }
                .joinToString("  •  ")
            if (contactLine.isNotBlank()) {
                val contactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = mutedInk
                    textSize = 9.5f
                    typeface = bodyTypeface
                }
                drawWrappedText(cursor, contactLine, contactPaint, 10f)
            } else {
                cursor.y += 8f
            }

            // Header divider
            val rulePaint = Paint().apply {
                color = if (template == ResumeTemplate.CLASSIC_EXECUTIVE) accentColor else dividerColor
                strokeWidth = if (template == ResumeTemplate.CLASSIC_EXECUTIVE) 1.5f else 1f
            }
            cursor.canvas.drawLine(MARGIN_X, cursor.y, PAGE_WIDTH - MARGIN_X, cursor.y, rulePaint)
            cursor.y += 14f

            fun drawSectionHeader(index: String, title: String) {
                cursor.ensureSpace(28f)
                val label = if (template == ResumeTemplate.MINIMAL_MONO) "$index / $title" else title
                val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    textSize = if (template == ResumeTemplate.MINIMAL_MONO) 10f else 11f
                    typeface = Typeface.create(primaryTypeface, Typeface.BOLD)
                    letterSpacing = 0.08f
                }
                drawWrappedText(cursor, label.uppercase(), headerPaint, 3f)
                val subRule = Paint().apply {
                    color = dividerColor
                    strokeWidth = 0.8f
                }
                cursor.canvas.drawLine(MARGIN_X, cursor.y, PAGE_WIDTH - MARGIN_X, cursor.y, subRule)
                cursor.y += 8f
            }

            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 10f
                typeface = bodyTypeface
            }
            val subBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 10.5f
                typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 9.5f
                typeface = Typeface.create(bodyTypeface, Typeface.ITALIC)
            }

            if (resume.summary.isNotBlank()) {
                drawSectionHeader("01", "Professional Summary")
                drawWrappedText(cursor, resume.summary, bodyPaint, 12f)
            }

            if (resume.experiences.isNotEmpty()) {
                drawSectionHeader("02", "Experience")
                resume.experiences.forEach { exp ->
                    cursor.ensureSpace(44f)
                    val titleLine = listOf(exp.role, exp.company).filter { it.isNotBlank() }.joinToString(" — ")
                    if (titleLine.isNotBlank()) {
                        drawWrappedText(cursor, titleLine, subBoldPaint, 2f)
                    }
                    val metaLine = listOf(exp.period, exp.location).filter { it.isNotBlank() }.joinToString("  |  ")
                    if (metaLine.isNotBlank()) {
                        drawWrappedText(cursor, metaLine, metaPaint, 4f)
                    }
                    exp.bullets.forEach { bullet ->
                        drawWrappedText(cursor, "•  $bullet", bodyPaint, 3f, indent = 10f)
                    }
                    cursor.y += 6f
                }
            }

            if (resume.skills.isNotEmpty()) {
                drawSectionHeader("03", "Core Skills")
                drawWrappedText(cursor, resume.skills.joinToString("  •  "), bodyPaint, 12f)
            }

            if (resume.education.isNotEmpty()) {
                drawSectionHeader("04", "Education")
                resume.education.forEach { edu ->
                    cursor.ensureSpace(32f)
                    val degLine = listOf(edu.degree, edu.school).filter { it.isNotBlank() }.joinToString(" — ")
                    if (degLine.isNotBlank()) {
                        drawWrappedText(cursor, degLine, subBoldPaint, 2f)
                    }
                    val meta = listOf(edu.period, edu.details).filter { it.isNotBlank() }.joinToString("  •  ")
                    if (meta.isNotBlank()) {
                        drawWrappedText(cursor, meta, metaPaint, 6f)
                    }
                }
            }

            if (resume.certifications.isNotEmpty()) {
                drawSectionHeader("05", "Certifications")
                resume.certifications.forEach { cert ->
                    drawWrappedText(cursor, "•  $cert", bodyPaint, 3f, indent = 10f)
                }
            }

            cursor.finish()
            pdf.writeTo(outputStream)
        } finally {
            pdf.close()
        }
    }

    suspend fun writeCoverLetterPdf(
        outputStream: OutputStream,
        letter: CoverLetterDoc,
        senderResume: ResumeDoc?
    ) = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        try {
            val cursor = PageCursor(pdf)
            val accentColor = Color.rgb(27, 42, 91)
            val darkInk = Color.rgb(18, 23, 38)
            val mutedInk = Color.rgb(75, 85, 105)

            if (senderResume != null && senderResume.fullName.isNotBlank()) {
                val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    textSize = 18f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                drawWrappedText(cursor, senderResume.fullName, namePaint, 3f)
                val contact = listOf(senderResume.email, senderResume.phone, senderResume.location)
                    .filter { it.isNotBlank() }
                    .joinToString("  •  ")
                if (contact.isNotBlank()) {
                    val contactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = mutedInk
                        textSize = 9.5f
                    }
                    drawWrappedText(cursor, contact, contactPaint, 10f)
                }
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 12f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subtitle = listOf(letter.roleTitle, letter.company)
                .filter { it.isNotBlank() }
                .joinToString(" — ")
                .ifBlank { letter.title }
            drawWrappedText(cursor, subtitle, titlePaint, 8f)

            val rule = Paint().apply {
                color = Color.rgb(212, 218, 232)
                strokeWidth = 1f
            }
            cursor.canvas.drawLine(MARGIN_X, cursor.y, PAGE_WIDTH - MARGIN_X, cursor.y, rule)
            cursor.y += 18f

            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 10.5f
                typeface = Typeface.SERIF
            }

            letter.body.split("\n\n").forEach { paragraph ->
                val clean = paragraph.trim()
                if (clean.isNotEmpty()) {
                    drawWrappedText(cursor, clean, bodyPaint, 11f, lineSpacingMult = 1.25f)
                }
            }

            cursor.finish()
            pdf.writeTo(outputStream)
        } finally {
            pdf.close()
        }
    }

    private fun drawWrappedText(
        cursor: PageCursor,
        text: String,
        paint: TextPaint,
        spacingAfter: Float,
        indent: Float = 0f,
        lineSpacingMult: Float = 1.15f
    ) {
        val width = (CONTENT_WIDTH - indent).toInt().coerceAtLeast(100)
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .build()

        cursor.ensureSpace(layout.height.toFloat())
        cursor.canvas.save()
        cursor.canvas.translate(MARGIN_X + indent, cursor.y)
        layout.draw(cursor.canvas)
        cursor.canvas.restore()
        cursor.y += layout.height + spacingAfter
    }

    suspend fun savePdfToDownloads(
        context: Context,
        fileName: String,
        writePdf: suspend (OutputStream) -> Unit
    ): Uri? = withContext(Dispatchers.IO) {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ResumeRocket")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    writePdf(out)
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            null
        }
    }

    suspend fun createShareablePdfUri(
        context: Context,
        fileName: String,
        writePdf: suspend (OutputStream) -> Unit
    ): Uri = withContext(Dispatchers.IO) {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
        val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val file = File(pdfDir, safeName)
        FileOutputStream(file).use { out ->
            writePdf(out)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
