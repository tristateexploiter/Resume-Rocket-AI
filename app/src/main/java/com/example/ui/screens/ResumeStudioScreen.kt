package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EducationItem
import com.example.data.model.ExperienceItem
import com.example.data.model.ResumeDoc
import com.example.data.model.RewriteOption
import com.example.data.model.TailorOutcome
import com.example.ui.viewmodel.AiTaskState

private enum class StudioTab(val label: String) {
    EDIT("Edit"),
    PREVIEW_PDF("Templates & PDF"),
    TAILOR("Tailor")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ResumeStudioScreen(
    initialResume: ResumeDoc,
    aiState: AiTaskState,
    rewriteOptions: List<RewriteOption>,
    tailorOutcome: TailorOutcome?,
    onBack: () -> Unit,
    onSaveResume: (ResumeDoc) -> Unit,
    onRequestRewrite: (String, String, String) -> Unit,
    onClearRewrite: () -> Unit,
    onTailorForJob: (ResumeDoc, String, String, String) -> Unit,
    onSaveTailoredCopy: (ResumeDoc) -> Unit,
    onClearTailorOutcome: () -> Unit
) {
    BackHandler(onBack = onBack)

    var draft by remember(initialResume.id) { mutableStateOf(initialResume) }
    var activeTab by remember { mutableStateOf(StudioTab.EDIT) }
    var activeRewriteTarget by remember { mutableStateOf<String?>(null) }
    var activeExperienceIndex by remember { mutableIntStateOf(-1) }
    var newSkillInput by remember { mutableStateOf("") }
    var newCertInput by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
                .align(Alignment.TopCenter)
        ) {
            // Studio Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("studio_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = draft.title.ifBlank { "Resume Studio" },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1
                    )
                    Text(
                        text = if (draft.tailored) "Tailored • ${draft.targetCompany}" else "Master Resume",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { onSaveResume(draft) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("studio_save_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                StudioTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = StudioTab.entries.size),
                        modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                    ) {
                        Text(tab.label, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTab) {
                    StudioTab.EDIT -> {
                        OutlinedTextField(
                            value = draft.title,
                            onValueChange = { draft = draft.copy(title = it) },
                            label = { Text("Resume Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("edit_resume_title")
                        )

                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Contact & Header", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = draft.fullName,
                                    onValueChange = { draft = draft.copy(fullName = it) },
                                    label = { Text("Full Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = draft.headline,
                                    onValueChange = { draft = draft.copy(headline = it) },
                                    label = { Text("Headline / Target Role") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = draft.email,
                                        onValueChange = { draft = draft.copy(email = it) },
                                        label = { Text("Email") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = draft.phone,
                                        onValueChange = { draft = draft.copy(phone = it) },
                                        label = { Text("Phone") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = draft.location,
                                        onValueChange = { draft = draft.copy(location = it) },
                                        label = { Text("Location") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = draft.links,
                                        onValueChange = { draft = draft.copy(links = it) },
                                        label = { Text("LinkedIn / Portfolio") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // Summary + AI Polish
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Professional Summary", style = MaterialTheme.typography.titleMedium)
                                    TextButton(
                                        onClick = {
                                            activeRewriteTarget = "Summary"
                                            activeExperienceIndex = -1
                                            onRequestRewrite("Professional Summary", draft.summary, draft.headline)
                                        },
                                        modifier = Modifier.testTag("rewrite_summary_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("AI Rewrite")
                                    }
                                }
                                OutlinedTextField(
                                    value = draft.summary,
                                    onValueChange = { draft = draft.copy(summary = it) },
                                    placeholder = { Text("Concise summary of your verified experience & strengths...") },
                                    minLines = 3,
                                    maxLines = 7,
                                    modifier = Modifier.fillMaxWidth().testTag("edit_summary_field")
                                )
                            }
                        }

                        // Experience Section
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Employment History", style = MaterialTheme.typography.titleMedium)
                                    OutlinedButton(
                                        onClick = {
                                            draft = draft.copy(
                                                experiences = draft.experiences + ExperienceItem(
                                                    company = "",
                                                    role = "",
                                                    period = "",
                                                    bullets = listOf("")
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("add_experience_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Role")
                                    }
                                }

                                draft.experiences.forEachIndexed { idx, exp ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Role #${idx + 1}", style = MaterialTheme.typography.labelLarge)
                                                Row {
                                                    TextButton(
                                                        onClick = {
                                                            activeRewriteTarget = "Bullets"
                                                            activeExperienceIndex = idx
                                                            onRequestRewrite(
                                                                "Experience Bullets for ${exp.role}",
                                                                exp.bullets.joinToString("\n"),
                                                                draft.headline
                                                            )
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Polish")
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            draft = draft.copy(
                                                                experiences = draft.experiences.filterIndexed { i, _ -> i != idx }
                                                            )
                                                        },
                                                        modifier = Modifier.minimumInteractiveComponentSize()
                                                    ) {
                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove role")
                                                    }
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = exp.role,
                                                    onValueChange = { v ->
                                                        draft = draft.copy(experiences = draft.experiences.mapIndexed { i, e -> if (i == idx) e.copy(role = v) else e })
                                                    },
                                                    label = { Text("Job Title") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = exp.company,
                                                    onValueChange = { v ->
                                                        draft = draft.copy(experiences = draft.experiences.mapIndexed { i, e -> if (i == idx) e.copy(company = v) else e })
                                                    },
                                                    label = { Text("Company") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = exp.period,
                                                    onValueChange = { v ->
                                                        draft = draft.copy(experiences = draft.experiences.mapIndexed { i, e -> if (i == idx) e.copy(period = v) else e })
                                                    },
                                                    label = { Text("Dates (e.g. 2022 - Present)") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = exp.location,
                                                    onValueChange = { v ->
                                                        draft = draft.copy(experiences = draft.experiences.mapIndexed { i, e -> if (i == idx) e.copy(location = v) else e })
                                                    },
                                                    label = { Text("Location") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            OutlinedTextField(
                                                value = exp.bullets.joinToString("\n"),
                                                onValueChange = { raw ->
                                                    val lines = raw.split("\n")
                                                    draft = draft.copy(
                                                        experiences = draft.experiences.mapIndexed { i, e ->
                                                            if (i == idx) e.copy(bullets = lines) else e
                                                        }
                                                    )
                                                },
                                                label = { Text("Accomplishment bullets (one per line)") },
                                                minLines = 3,
                                                maxLines = 8,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Skills Chip Manager
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Verified Skills", style = MaterialTheme.typography.titleMedium)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newSkillInput,
                                        onValueChange = { newSkillInput = it },
                                        label = { Text("Add verified skill") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            val trimmed = newSkillInput.trim()
                                            if (trimmed.isNotEmpty() && trimmed !in draft.skills) {
                                                draft = draft.copy(skills = draft.skills + trimmed)
                                                newSkillInput = ""
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(52.dp)
                                    ) {
                                        Text("Add")
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    draft.skills.forEach { skill ->
                                        InputChip(
                                            selected = false,
                                            onClick = { draft = draft.copy(skills = draft.skills - skill) },
                                            label = { Text(skill) },
                                            trailingIcon = {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove $skill", modifier = Modifier.size(16.dp))
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Education & Certifications
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Education & Certifications", style = MaterialTheme.typography.titleMedium)
                                    OutlinedButton(
                                        onClick = {
                                            draft = draft.copy(education = draft.education + EducationItem())
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Education")
                                    }
                                }
                                draft.education.forEachIndexed { idx, edu ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = edu.degree,
                                            onValueChange = { v ->
                                                draft = draft.copy(education = draft.education.mapIndexed { i, it -> if (i == idx) it.copy(degree = v) else it })
                                            },
                                            label = { Text("Degree") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = edu.school,
                                            onValueChange = { v ->
                                                draft = draft.copy(education = draft.education.mapIndexed { i, it -> if (i == idx) it.copy(school = v) else it })
                                            },
                                            label = { Text("School") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                draft = draft.copy(education = draft.education.filterIndexed { i, _ -> i != idx })
                                            }
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove education")
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newCertInput,
                                        onValueChange = { newCertInput = it },
                                        label = { Text("Add certification") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val trimmed = newCertInput.trim()
                                            if (trimmed.isNotEmpty()) {
                                                draft = draft.copy(certifications = draft.certifications + trimmed)
                                                newCertInput = ""
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(52.dp)
                                    ) {
                                        Text("Add")
                                    }
                                }
                            }
                        }
                    }

                    StudioTab.PREVIEW_PDF -> {
                        ResumePreviewPane(
                            resume = draft,
                            onSelectTemplate = { tpl ->
                                draft = draft.copy(templateId = tpl.name)
                            }
                        )
                    }

                    StudioTab.TAILOR -> {
                        TailorResumePane(
                            sourceResume = draft,
                            aiState = aiState,
                            tailorOutcome = tailorOutcome,
                            onTailorForJob = onTailorForJob,
                            onSaveTailoredCopy = { tailored ->
                                onSaveTailoredCopy(tailored)
                                onClearTailorOutcome()
                            }
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // AI Rewrite Variants Sheet
    if (activeRewriteTarget != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                activeRewriteTarget = null
                onClearRewrite()
            },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "AI Polish: $activeRewriteTarget",
                    style = MaterialTheme.typography.titleLarge
                )
                if (aiState is AiTaskState.Running) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 16.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(aiState.statusLabel)
                    }
                } else if (aiState is AiTaskState.Error) {
                    Text(
                        text = aiState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                rewriteOptions.forEach { option ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = option.rewrittenText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (option.rationale.isNotBlank()) {
                                Text(
                                    text = option.rationale,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    if (activeExperienceIndex >= 0) {
                                        val newBullets = option.rewrittenText
                                            .split("\n")
                                            .map { it.removePrefix("•").removePrefix("-").trim() }
                                            .filter { it.isNotEmpty() }
                                        draft = draft.copy(
                                            experiences = draft.experiences.mapIndexed { i, exp ->
                                                if (i == activeExperienceIndex) exp.copy(bullets = newBullets) else exp
                                            }
                                        )
                                    } else {
                                        draft = draft.copy(summary = option.rewrittenText)
                                    }
                                    activeRewriteTarget = null
                                    onClearRewrite()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Apply Version")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TailorResumePane(
    sourceResume: ResumeDoc,
    aiState: AiTaskState,
    tailorOutcome: TailorOutcome?,
    onTailorForJob: (ResumeDoc, String, String, String) -> Unit,
    onSaveTailoredCopy: (ResumeDoc) -> Unit
) {
    var company by remember { mutableStateOf(sourceResume.targetCompany) }
    var role by remember { mutableStateOf(sourceResume.targetRole) }
    var jobDesc by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Tailoring reorders verified skills and sharpens phrasing for the target job—it never adds missing qualifications or invents work history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = company,
                onValueChange = { company = it },
                label = { Text("Target Company") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("tailor_company_input")
            )
            OutlinedTextField(
                value = role,
                onValueChange = { role = it },
                label = { Text("Target Role") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("tailor_role_input")
            )
        }

        OutlinedTextField(
            value = jobDesc,
            onValueChange = { jobDesc = it },
            label = { Text("Target Job Description") },
            placeholder = { Text("Paste responsibilities, requirements, and preferred skills...") },
            minLines = 5,
            maxLines = 10,
            modifier = Modifier.fillMaxWidth().testTag("tailor_jd_input")
        )

        if (aiState is AiTaskState.Error) {
            Text(
                text = aiState.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Button(
            onClick = { onTailorForJob(sourceResume, company, role, jobDesc) },
            enabled = aiState !is AiTaskState.Running && jobDesc.isNotBlank(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("run_tailor_button")
        ) {
            if (aiState is AiTaskState.Running) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(10.dp))
                Text(aiState.statusLabel)
            } else {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Tailor Resume for This Role")
            }
        }

        if (tailorOutcome != null) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Tailored Preview: ${tailorOutcome.tailoredResume.title}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (tailorOutcome.changeHighlights.isNotEmpty()) {
                        Text("What Changed", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        tailorOutcome.changeHighlights.forEach { change ->
                            Text("• $change", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (tailorOutcome.unmetJobRequirements.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Unmet Job Requirements (Not Added)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                tailorOutcome.unmetJobRequirements.forEach { gap ->
                                    Text(
                                        text = "• $gap",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                    Text("Tailored Summary", style = MaterialTheme.typography.labelLarge)
                    Text(tailorOutcome.tailoredResume.summary, style = MaterialTheme.typography.bodySmall)

                    Button(
                        onClick = { onSaveTailoredCopy(tailorOutcome.tailoredResume) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_tailored_copy_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Save as Tailored Resume Copy")
                    }
                }
            }
        }
    }
}
