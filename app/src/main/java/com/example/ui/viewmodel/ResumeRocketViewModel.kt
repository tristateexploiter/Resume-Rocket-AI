package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ResumeAiService
import com.example.data.model.AtsReportDoc
import com.example.data.model.AtsScanOutcome
import com.example.data.model.CoverLetterDoc
import com.example.data.model.CoverLetterTone
import com.example.data.model.ResumeDoc
import com.example.data.model.ResumeTemplate
import com.example.data.model.RewriteOption
import com.example.data.model.TailorOutcome
import com.example.data.repository.ResumeRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val statusLabel: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

class ResumeRocketViewModel(
    private val repository: ResumeRepository,
    private val aiService: ResumeAiService,
    private val currentUserId: String
) : ViewModel() {

    val resumesState: StateFlow<UiState<List<ResumeDoc>>> = repository.observeResumes(currentUserId)
        .map<List<ResumeDoc>, UiState<List<ResumeDoc>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Failed to observe resumes", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load resumes."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val coverLettersState: StateFlow<UiState<List<CoverLetterDoc>>> = repository.observeCoverLetters(currentUserId)
        .map<List<CoverLetterDoc>, UiState<List<CoverLetterDoc>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Failed to observe cover letters", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load cover letters."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val atsReportsState: StateFlow<UiState<List<AtsReportDoc>>> = repository.observeAtsReports(currentUserId)
        .map<List<AtsReportDoc>, UiState<List<AtsReportDoc>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Failed to observe ATS reports", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load ATS reports."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _aiState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiState: StateFlow<AiTaskState> = _aiState.asStateFlow()

    private val _rewriteOptions = MutableStateFlow<List<RewriteOption>>(emptyList())
    val rewriteOptions: StateFlow<List<RewriteOption>> = _rewriteOptions.asStateFlow()

    private val _tailorOutcome = MutableStateFlow<TailorOutcome?>(null)
    val tailorOutcome: StateFlow<TailorOutcome?> = _tailorOutcome.asStateFlow()

    private val _latestAtsOutcome = MutableStateFlow<AtsScanOutcome?>(null)
    val latestAtsOutcome: StateFlow<AtsScanOutcome?> = _latestAtsOutcome.asStateFlow()

    private val _streamingLetterText = MutableStateFlow("")
    val streamingLetterText: StateFlow<String> = _streamingLetterText.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearAiError() {
        if (_aiState.value is AiTaskState.Error) {
            _aiState.value = AiTaskState.Idle
        }
    }

    fun clearRewriteOptions() {
        _rewriteOptions.value = emptyList()
    }

    fun clearTailorOutcome() {
        _tailorOutcome.value = null
    }

    fun saveResume(resume: ResumeDoc, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.saveResume(resume)
            result.onSuccess { docId ->
                _statusBanner.value = "Resume saved to cloud"
                onSaved(docId)
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to save resume"
            }
        }
    }

    fun deleteResume(resumeId: String) {
        viewModelScope.launch {
            repository.deleteResume(resumeId).onSuccess {
                _statusBanner.value = "Resume deleted"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to delete resume"
            }
        }
    }

    fun parseAndImportResume(
        rawText: String,
        template: ResumeTemplate,
        onParsed: (ResumeDoc) -> Unit
    ) {
        if (rawText.isBlank()) {
            _aiState.value = AiTaskState.Error("Paste your existing resume or career notes first.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiTaskState.Running("Structuring your real background with Gemini...")
            try {
                val parsed = aiService.parseAndPolishResume(rawText, template)
                val saveRes = repository.saveResume(parsed)
                saveRes.onSuccess { newId ->
                    _aiState.value = AiTaskState.Idle
                    _statusBanner.value = "Resume structured & saved"
                    onParsed(parsed.copy(id = newId, userId = currentUserId))
                }.onFailure { err ->
                    _aiState.value = AiTaskState.Error(err.localizedMessage ?: "Failed to save parsed resume.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Resume import timed out", e)
                _aiState.value = AiTaskState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Resume import failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Failed to process resume.")
            }
        }
    }

    fun rewriteSection(sectionLabel: String, originalText: String, targetRole: String) {
        if (originalText.isBlank()) {
            _aiState.value = AiTaskState.Error("Enter some text in $sectionLabel before rewriting.")
            return
        }
        viewModelScope.launch {
            _rewriteOptions.value = emptyList()
            _aiState.value = AiTaskState.Running("Polishing $sectionLabel truthfully...")
            try {
                val options = aiService.rewriteSection(sectionLabel, originalText, targetRole)
                _rewriteOptions.value = options
                _aiState.value = if (options.isEmpty()) {
                    AiTaskState.Error("No rewrite options returned. Please try again.")
                } else {
                    AiTaskState.Idle
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Section rewrite timed out", e)
                _aiState.value = AiTaskState.Error("Rewrite timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Section rewrite failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Failed to rewrite section.")
            }
        }
    }

    fun tailorResumeForJob(
        source: ResumeDoc,
        targetCompany: String,
        targetRole: String,
        jobDescription: String
    ) {
        if (jobDescription.isBlank()) {
            _aiState.value = AiTaskState.Error("Paste the target job description to tailor your resume.")
            return
        }
        viewModelScope.launch {
            _tailorOutcome.value = null
            _aiState.value = AiTaskState.Running("Tailoring to $targetRole without fabricating facts...")
            try {
                val outcome = aiService.tailorResumeForJob(source, targetCompany, targetRole, jobDescription)
                _tailorOutcome.value = outcome
                _aiState.value = AiTaskState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tailoring timed out", e)
                _aiState.value = AiTaskState.Error("Tailoring timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tailoring failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Failed to tailor resume.")
            }
        }
    }

    fun runAtsScan(resume: ResumeDoc, targetRole: String, jobDescription: String) {
        if (jobDescription.isBlank()) {
            _aiState.value = AiTaskState.Error("Paste a job description to scan ATS compatibility.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiTaskState.Running("Scanning ATS keywords & impact...")
            try {
                val outcome = aiService.analyzeAtsCompatibility(resume, targetRole, jobDescription)
                _latestAtsOutcome.value = outcome

                val report = AtsReportDoc(
                    userId = currentUserId,
                    resumeId = resume.id,
                    resumeTitle = resume.title.ifBlank { resume.fullName.ifBlank { "Resume" } },
                    targetRole = outcome.targetRole,
                    jobDescriptionExcerpt = jobDescription.trim().take(500),
                    overallScore = outcome.overallScore.toLong(),
                    keywordMatchScore = outcome.keywordMatchScore.toLong(),
                    impactScore = outcome.impactScore.toLong(),
                    formattingScore = outcome.formattingScore.toLong(),
                    matchedKeywords = outcome.matchedKeywords,
                    missingKeywords = outcome.missingKeywords,
                    strengths = outcome.strengths,
                    improvements = outcome.improvements
                )
                repository.saveAtsReport(report)
                if (resume.id.isNotBlank()) {
                    repository.updateResumeAtsScore(resume.id, outcome.overallScore)
                }
                _aiState.value = AiTaskState.Idle
                _statusBanner.value = "ATS Scan complete: ${outcome.overallScore}/100"
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "ATS scan timed out", e)
                _aiState.value = AiTaskState.Error("ATS scan timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "ATS scan failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "ATS scan failed.")
            }
        }
    }

    fun deleteAtsReport(reportId: String) {
        viewModelScope.launch {
            repository.deleteAtsReport(reportId)
        }
    }

    fun generateCoverLetter(
        resume: ResumeDoc,
        company: String,
        roleTitle: String,
        recipientName: String,
        tone: CoverLetterTone,
        jobDescription: String,
        onFinished: (String) -> Unit
    ) {
        if (company.isBlank() || roleTitle.isBlank()) {
            _aiState.value = AiTaskState.Error("Enter both company and role title.")
            return
        }
        viewModelScope.launch {
            _streamingLetterText.value = ""
            _aiState.value = AiTaskState.Running("Drafting grounded cover letter...")
            try {
                var finalBody = ""
                aiService.generateCoverLetterStream(
                    resume = resume,
                    company = company,
                    roleTitle = roleTitle,
                    recipientName = recipientName,
                    tone = tone,
                    jobDescription = jobDescription
                ).collect { partial ->
                    finalBody = partial
                    _streamingLetterText.value = partial
                }
                _aiState.value = AiTaskState.Idle
                onFinished(finalBody)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Cover letter generation timed out", e)
                _aiState.value = AiTaskState.Error("Cover letter generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cover letter generation failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Cover letter generation failed.")
            }
        }
    }

    fun saveCoverLetter(letter: CoverLetterDoc, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveCoverLetter(letter).onSuccess {
                _statusBanner.value = "Cover letter saved"
                onSaved()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to save cover letter"
            }
        }
    }

    fun deleteCoverLetter(letterId: String) {
        viewModelScope.launch {
            repository.deleteCoverLetter(letterId).onSuccess {
                _statusBanner.value = "Cover letter deleted"
            }
        }
    }

    private companion object {
        const val TAG = "ResumeRocketVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
