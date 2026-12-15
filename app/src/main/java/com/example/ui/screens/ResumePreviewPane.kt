package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ResumeDoc
import com.example.data.model.ResumeTemplate
import com.example.pdf.PdfExporter
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResumePreviewPane(
    resume: ResumeDoc,
    onSelectTemplate: (ResumeTemplate) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }

    val suggestedFileName = remember(resume.title, resume.fullName) {
        (resume.fullName.ifBlank { resume.title }.ifBlank { "Resume" })
            .replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".pdf"
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        PdfExporter.writeResumePdf(out, resume)
                    }
                    Toast.makeText(context, "PDF saved successfully", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, e.localizedMessage ?: "PDF export failed", Toast.LENGTH_LONG).show()
                } finally {
                    isExporting = false
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Professional Template",
            style = MaterialTheme.typography.titleMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ResumeTemplate.entries.forEach { tpl ->
                val selected = resume.templateEnum() == tpl
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTemplate(tpl) }
                        .testTag("template_option_${tpl.name.lowercase()}")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = tpl.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = tpl.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2
                        )
                    }
                }
            }
        }

        // PDF Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        scope.launch {
                            isExporting = true
                            try {
                                val savedUri = PdfExporter.savePdfToDownloads(context, suggestedFileName) { out ->
                                    PdfExporter.writeResumePdf(out, resume)
                                }
                                if (savedUri != null) {
                                    Toast.makeText(
                                        context,
                                        "Saved to Downloads/ResumeRocket/$suggestedFileName",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    createDocumentLauncher.launch(suggestedFileName)
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, e.localizedMessage ?: "Export failed", Toast.LENGTH_LONG).show()
                            } finally {
                                isExporting = false
                            }
                        }
                    } else {
                        createDocumentLauncher.launch(suggestedFileName)
                    }
                },
                enabled = !isExporting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("download_resume_pdf_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download PDF")
            }

            OutlinedButton(
                onClick = { createDocumentLauncher.launch(suggestedFileName) },
                enabled = !isExporting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_as_pdf_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Choose folder", modifier = Modifier.size(18.dp))
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        isExporting = true
                        try {
                            val shareUri = PdfExporter.createShareablePdfUri(context, suggestedFileName) { out ->
                                PdfExporter.writeResumePdf(out, resume)
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Resume PDF"))
                        } catch (e: Exception) {
                            Toast.makeText(context, e.localizedMessage ?: "Share failed", Toast.LENGTH_LONG).show()
                        } finally {
                            isExporting = false
                        }
                    }
                },
                enabled = !isExporting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("share_resume_pdf_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Share PDF", modifier = Modifier.size(18.dp))
            }
        }

        // Paper Sheet Live Preview
        val tpl = resume.templateEnum()
        val headingFont: FontFamily = when (tpl) {
            ResumeTemplate.CLASSIC_EXECUTIVE -> PlayfairDisplayFontFamily
            ResumeTemplate.MODERN_SLATE -> PlusJakartaSansFontFamily
            ResumeTemplate.MINIMAL_MONO -> JetBrainsMonoFontFamily
        }
        val bodyFont: FontFamily = when (tpl) {
            ResumeTemplate.CLASSIC_EXECUTIVE -> PlayfairDisplayFontFamily
            ResumeTemplate.MODERN_SLATE, ResumeTemplate.MINIMAL_MONO -> PlusJakartaSansFontFamily
        }
        val paperAccent = when (tpl) {
            ResumeTemplate.CLASSIC_EXECUTIVE -> Color(0xFF1B2A5B)
            ResumeTemplate.MODERN_SLATE -> Color(0xFFE05222)
            ResumeTemplate.MINIMAL_MONO -> Color(0xFF191F2E)
        }

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (tpl == ResumeTemplate.MODERN_SLATE) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(paperAccent)
                    )
                }
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = resume.fullName.ifBlank { resume.title.ifBlank { "Your Name" } },
                        fontFamily = headingFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = if (tpl == ResumeTemplate.CLASSIC_EXECUTIVE) paperAccent else Color(0xFF121726)
                    )
                    if (resume.headline.isNotBlank()) {
                        Text(
                            text = resume.headline,
                            fontFamily = bodyFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = paperAccent
                        )
                    }
                    val contact = listOf(resume.email, resume.phone, resume.location, resume.links)
                        .filter { it.isNotBlank() }
                        .joinToString("  •  ")
                    if (contact.isNotBlank()) {
                        Text(
                            text = contact,
                            fontFamily = bodyFont,
                            fontSize = 11.sp,
                            color = Color(0xFF4B5563)
                        )
                    }
                    HorizontalDivider(
                        thickness = if (tpl == ResumeTemplate.CLASSIC_EXECUTIVE) 1.5.dp else 1.dp,
                        color = if (tpl == ResumeTemplate.CLASSIC_EXECUTIVE) paperAccent else Color(0xFFD6DCE9)
                    )

                    if (resume.summary.isNotBlank()) {
                        PaperSectionTitle("01", "Summary", tpl, headingFont, paperAccent)
                        Text(
                            text = resume.summary,
                            fontFamily = bodyFont,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = Color(0xFF1F2937)
                        )
                    }

                    if (resume.experiences.isNotEmpty()) {
                        PaperSectionTitle("02", "Experience", tpl, headingFont, paperAccent)
                        resume.experiences.forEach { exp ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = listOf(exp.role, exp.company).filter { it.isNotBlank() }.joinToString(" — "),
                                    fontFamily = bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF111827)
                                )
                                val meta = listOf(exp.period, exp.location).filter { it.isNotBlank() }.joinToString("  |  ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        fontFamily = bodyFont,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 11.sp,
                                        color = Color(0xFF6B7280)
                                    )
                                }
                                exp.bullets.forEach { bullet ->
                                    Text(
                                        text = "• $bullet",
                                        fontFamily = bodyFont,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        color = Color(0xFF1F2937),
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }

                    if (resume.skills.isNotEmpty()) {
                        PaperSectionTitle("03", "Skills", tpl, headingFont, paperAccent)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            resume.skills.forEach { skill ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF1F5F9)
                                ) {
                                    Text(
                                        text = skill,
                                        fontFamily = if (tpl == ResumeTemplate.MINIMAL_MONO) JetBrainsMonoFontFamily else bodyFont,
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF1E293B),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (resume.education.isNotEmpty()) {
                        PaperSectionTitle("04", "Education", tpl, headingFont, paperAccent)
                        resume.education.forEach { edu ->
                            Text(
                                text = listOf(edu.degree, edu.school).filter { it.isNotBlank() }.joinToString(" — "),
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = Color(0xFF111827)
                            )
                            val eduMeta = listOf(edu.period, edu.details).filter { it.isNotBlank() }.joinToString(" • ")
                            if (eduMeta.isNotBlank()) {
                                Text(
                                    text = eduMeta,
                                    fontFamily = bodyFont,
                                    fontSize = 11.sp,
                                    color = Color(0xFF6B7280)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaperSectionTitle(
    index: String,
    title: String,
    tpl: ResumeTemplate,
    font: FontFamily,
    accent: Color
) {
    val label = if (tpl == ResumeTemplate.MINIMAL_MONO) "$index / ${title.uppercase()}" else title.uppercase()
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text(
            text = label,
            fontFamily = font,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            color = accent
        )
        HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 0.8.dp)
    }
}
