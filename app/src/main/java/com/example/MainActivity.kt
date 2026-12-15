package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.ResumeAiService
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.model.ResumeDoc
import com.example.data.repository.ResumeRepository
import com.example.firebase.configureAppCheck
import com.example.ui.screens.AtsScannerScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CoverLettersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ResumeStudioScreen
import com.example.ui.screens.ResumesListScreen
import com.example.ui.theme.ResumeRocketTheme
import com.example.ui.viewmodel.ResumeRocketViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD(R.string.nav_dashboard, Icons.Rounded.Home, Icons.Outlined.Home, "nav_dashboard"),
    RESUMES(R.string.nav_resumes, Icons.Rounded.Description, Icons.Outlined.Description, "nav_resumes"),
    ATS(R.string.nav_ats, Icons.Rounded.TrackChanges, Icons.Outlined.TrackChanges, "nav_ats"),
    LETTERS(R.string.nav_cover_letters, Icons.Rounded.Email, Icons.Outlined.Email, "nav_letters")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch Intent extras before any UI, ViewModel, or Firebase call.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            ResumeRocketTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ResumeRocketApp()
                }
            }
        }
    }
}

@Composable
fun ResumeRocketApp(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedWorkspace(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Builder",
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val viewModel: ResumeRocketViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ResumeRocketViewModel(
                    repository = ResumeRepository(db),
                    aiService = ResumeAiService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val resumesState by viewModel.resumesState.collectAsStateWithLifecycle()
    val coverLettersState by viewModel.coverLettersState.collectAsStateWithLifecycle()
    val atsReportsState by viewModel.atsReportsState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val rewriteOptions by viewModel.rewriteOptions.collectAsStateWithLifecycle()
    val tailorOutcome by viewModel.tailorOutcome.collectAsStateWithLifecycle()
    val latestAtsOutcome by viewModel.latestAtsOutcome.collectAsStateWithLifecycle()
    val streamingLetterText by viewModel.streamingLetterText.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var editingResume by remember { mutableStateOf<ResumeDoc?>(null) }
    var showImportSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val openBlankResume = {
        editingResume = ResumeDoc(
            userId = currentUserId,
            title = "My Resume",
            fullName = userDisplayName,
            email = userEmail
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail && editingResume == null) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    viewModel.clearAiError()
                                    activeTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && editingResume == null) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    viewModel.clearAiError()
                                    activeTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val studioResume = editingResume
                    if (studioResume != null) {
                        ResumeStudioScreen(
                            initialResume = studioResume,
                            aiState = aiState,
                            rewriteOptions = rewriteOptions,
                            tailorOutcome = tailorOutcome,
                            onBack = {
                                viewModel.clearAiError()
                                viewModel.clearRewriteOptions()
                                viewModel.clearTailorOutcome()
                                editingResume = null
                            },
                            onSaveResume = { updated ->
                                viewModel.saveResume(updated) { savedId ->
                                    editingResume = updated.copy(id = savedId)
                                }
                            },
                            onRequestRewrite = { label, text, role ->
                                viewModel.rewriteSection(label, text, role)
                            },
                            onClearRewrite = { viewModel.clearRewriteOptions() },
                            onTailorForJob = { src, comp, role, jd ->
                                viewModel.tailorResumeForJob(src, comp, role, jd)
                            },
                            onSaveTailoredCopy = { tailored ->
                                viewModel.saveResume(tailored) { savedId ->
                                    editingResume = tailored.copy(id = savedId)
                                }
                            },
                            onClearTailorOutcome = { viewModel.clearTailorOutcome() }
                        )
                    } else {
                        when (activeTab) {
                            MainTab.DASHBOARD -> {
                                DashboardScreen(
                                    userName = userDisplayName,
                                    resumesState = resumesState,
                                    coverLettersState = coverLettersState,
                                    atsReportsState = atsReportsState,
                                    onCreateBlankResume = openBlankResume,
                                    onOpenImportSheet = {
                                        activeTab = MainTab.RESUMES
                                        showImportSheet = true
                                    },
                                    onOpenResume = { editingResume = it },
                                    onOpenAtsTab = { activeTab = MainTab.ATS },
                                    onOpenCoverLettersTab = { activeTab = MainTab.LETTERS },
                                    onSignOut = {
                                        signOut(credentialManager = credentialManager, scope = scope)
                                    }
                                )
                            }

                            MainTab.RESUMES -> {
                                ResumesListScreen(
                                    resumesState = resumesState,
                                    aiState = aiState,
                                    showImportSheet = showImportSheet,
                                    onDismissImportSheet = { showImportSheet = false },
                                    onOpenImportSheet = { showImportSheet = true },
                                    onCreateBlank = openBlankResume,
                                    onOpenResume = { editingResume = it },
                                    onDeleteResume = { viewModel.deleteResume(it) },
                                    onParseAndImport = { raw, template ->
                                        viewModel.parseAndImportResume(raw, template) { parsed ->
                                            showImportSheet = false
                                            editingResume = parsed
                                        }
                                    }
                                )
                            }

                            MainTab.ATS -> {
                                AtsScannerScreen(
                                    resumesState = resumesState,
                                    atsReportsState = atsReportsState,
                                    aiState = aiState,
                                    latestOutcome = latestAtsOutcome,
                                    onRunAtsScan = { resume, role, jd ->
                                        viewModel.runAtsScan(resume, role, jd)
                                    },
                                    onDeleteReport = { viewModel.deleteAtsReport(it) },
                                    onOpenResumeForEdit = { editingResume = it },
                                    onCreateResumePrompt = {
                                        activeTab = MainTab.RESUMES
                                        showImportSheet = true
                                    }
                                )
                            }

                            MainTab.LETTERS -> {
                                CoverLettersScreen(
                                    resumesState = resumesState,
                                    coverLettersState = coverLettersState,
                                    aiState = aiState,
                                    streamingText = streamingLetterText,
                                    onGenerateCoverLetter = { resume, company, role, recipient, tone, jd, onDone ->
                                        viewModel.generateCoverLetter(resume, company, role, recipient, tone, jd, onDone)
                                    },
                                    onSaveCoverLetter = { letter, onSaved ->
                                        viewModel.saveCoverLetter(letter, onSaved)
                                    },
                                    onDeleteCoverLetter = { viewModel.deleteCoverLetter(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
