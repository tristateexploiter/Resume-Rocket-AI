package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CoverLetterDoc
import com.example.data.model.CoverLetterTone
import com.example.data.model.ResumeDoc
import com.example.pdf.PdfExporter
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoverLettersScreen(
    resumesState: UiState<List<ResumeDoc>>,
    coverLettersState: UiState<List<CoverLetterDoc>>,
    aiState: AiTaskState,
    streamingText: String,
    onGenerateCoverLetter: (ResumeDoc, String, String, String, CoverLetterTone, String, (String) -> Unit) -> Unit,
    onSaveCoverLetter: (CoverLetterDoc, () -> Unit) -> Unit,
    onDeleteCoverLetter: (String) -> Unit
) {
    val resumes = (resumesState as? UiState.Success)?.data.orEmpty()
    val letters = (coverLettersState as? UiState.Success)?.data.orEmpty()

    var editingLetter by remember { mutableStateOf<CoverLetterDoc?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cover Letter Studio",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Tailored, truthful cover letters with instant PDF export",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { editingLetter = CoverLetterDoc() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("new_cover_letter_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Draft")
                    }
                }
            }

            when (coverLettersState) {
                UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = coverLettersState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (letters.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Email,
                                title = "No cover letters yet",
                                description = "Generate a crisp, role-specific cover letter grounded in your saved resume.",
                                actionLabel = "Draft Cover Letter",
                                onAction = { editingLetter = CoverLetterDoc() }
                            )
                        }
                    } else {
                        items(letters, key = { it.id }) { letter ->
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingLetter = letter }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Email,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = letter.title.ifBlank { "Untitled Cover Letter" },
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${letter.toneEnum().displayName} • ${letter.body.take(80).replace("\n", " ")}...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCoverLetter(letter.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete cover letter")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    val currentEdit = editingLetter
    if (currentEdit != null) {
        CoverLetterEditorSheet(
            initialLetter = currentEdit,
            resumes = resumes,
            aiState = aiState,
            streamingText = streamingText,
            onDismiss = { editingLetter = null },
            onGenerate = onGenerateCoverLetter,
            onSave = { saved ->
                onSaveCoverLetter(saved) {
                    editingLetter = null
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoverLetterEditorSheet(
    initialLetter: CoverLetterDoc,
    resumes: List<ResumeDoc>,
    aiState: AiTaskState,
    streamingText: String,
    onDismiss: () -> Unit,
    onGenerate: (ResumeDoc, String, String, String, CoverLetterTone, String, (String) -> Unit) -> Unit,
    onSave: (CoverLetterDoc) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var letter by remember(initialLetter.id) { mutableStateOf(initialLetter) }
    var selectedResume by remember(resumes, initialLetter.resumeId) {
        mutableStateOf(resumes.firstOrNull { it.id == initialLetter.resumeId } ?: resumes.firstOrNull())
    }
    var resumeExpanded by remember { mutableStateOf(false) }
    var jobDescription by remember { mutableStateOf("") }

    LaunchedEffect(streamingText, aiState) {
        if (aiState is AiTaskState.Running && streamingText.isNotBlank()) {
            letter = letter.copy(body = streamingText)
        }
    }

    val pdfFileName = remember(letter.company, letter.roleTitle) {
        val base = listOf(letter.company, letter.roleTitle).filter { it.isNotBlank() }.joinToString("_")
            .ifBlank { "Cover_Letter" }
        base.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".pdf"
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        PdfExporter.writeCoverLetterPdf(out, letter, selectedResume)
                    }
                    Toast.makeText(context, "Cover letter PDF saved", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, e.localizedMessage ?: "PDF export failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (letter.id.isBlank()) "Generate Cover Letter" else "Edit Cover Letter",
                style = MaterialTheme.typography.titleLarge
            )

            if (resumes.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = resumeExpanded,
                    onExpandedChange = { resumeExpanded = !resumeExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedResume?.title ?: "Select Resume",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Source Resume") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = resumeExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = resumeExpanded,
                        onDismissRequest = { resumeExpanded = false }
                    ) {
                        resumes.forEach { res ->
                            DropdownMenuItem(
                                text = { Text(res.title.ifBlank { "Untitled Resume" }) },
                                onClick = {
                                    selectedResume = res
                                    letter = letter.copy(resumeId = res.id)
                                    resumeExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = letter.company,
                    onValueChange = { letter = letter.copy(company = it) },
                    label = { Text("Company") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("letter_company_input")
                )
                OutlinedTextField(
                    value = letter.roleTitle,
                    onValueChange = { letter = letter.copy(roleTitle = it) },
                    label = { Text("Role Title") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("letter_role_input")
                )
            }

            OutlinedTextField(
                value = letter.recipientName,
                onValueChange = { letter = letter.copy(recipientName = it) },
                label = { Text("Hiring Manager / Team (optional)") },
                placeholder = { Text("Hiring Team") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoverLetterTone.entries.forEach { tone ->
                    FilterChip(
                        selected = letter.toneEnum() == tone,
                        onClick = { letter = letter.copy(tone = tone.name) },
                        label = { Text(tone.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = jobDescription,
                onValueChange = { jobDescription = it },
                label = { Text("Job Description / Key Notes (optional)") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val source = selectedResume ?: ResumeDoc(title = "Candidate", fullName = "Candidate")
                    onGenerate(
                        source,
                        letter.company,
                        letter.roleTitle,
                        letter.recipientName,
                        letter.toneEnum(),
                        jobDescription
                    ) { finishedBody ->
                        letter = letter.copy(
                            body = finishedBody,
                            resumeId = selectedResume?.id.orEmpty(),
                            title = listOf(letter.company, letter.roleTitle).filter { it.isNotBlank() }.joinToString(" — ")
                        )
                    }
                },
                enabled = aiState !is AiTaskState.Running && letter.company.isNotBlank() && letter.roleTitle.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_letter_button")
            ) {
                if (aiState is AiTaskState.Running) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text(aiState.statusLabel)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Generate with Gemini")
                }
            }

            if (aiState is AiTaskState.Error) {
                Text(aiState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = letter.body,
                onValueChange = { letter = letter.copy(body = it) },
                label = { Text("Cover Letter Body") },
                minLines = 8,
                maxLines = 16,
                modifier = Modifier.fillMaxWidth().testTag("letter_body_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(letter.body))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    enabled = letter.body.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }

                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            scope.launch {
                                val uri = PdfExporter.savePdfToDownloads(context, pdfFileName) { out ->
                                    PdfExporter.writeCoverLetterPdf(out, letter, selectedResume)
                                }
                                if (uri != null) {
                                    Toast.makeText(context, "Saved PDF to Downloads/ResumeRocket", Toast.LENGTH_SHORT).show()
                                } else {
                                    saveAsLauncher.launch(pdfFileName)
                                }
                            }
                        } else {
                            saveAsLauncher.launch(pdfFileName)
                        }
                    },
                    enabled = letter.body.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("download_letter_pdf_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val shareUri = PdfExporter.createShareablePdfUri(context, pdfFileName) { out ->
                                PdfExporter.writeCoverLetterPdf(out, letter, selectedResume)
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Cover Letter PDF"))
                        }
                    },
                    enabled = letter.body.isNotBlank(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share PDF", modifier = Modifier.size(16.dp))
                }
            }

            Button(
                onClick = { onSave(letter) },
                enabled = letter.body.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_letter_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save Cover Letter")
            }
        }
    }
}
