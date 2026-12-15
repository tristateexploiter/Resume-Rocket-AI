package com.example.ai

import android.util.Log
import com.example.data.model.AtsScanOutcome
import com.example.data.model.CoverLetterTone
import com.example.data.model.EducationItem
import com.example.data.model.ExperienceItem
import com.example.data.model.ResumeDoc
import com.example.data.model.ResumeTemplate
import com.example.data.model.RewriteOption
import com.example.data.model.TailorOutcome
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "ResumeAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val INTEGRITY_SYSTEM_PROMPT = """
You are ResumeRocket AI, a precision career strategist and ATS compatibility specialist.
ABSOLUTE TRUTHFULNESS & ANTI-FABRICATION CONTRACT:
1. NEVER invent, fabricate, embellish, or infer qualifications, job titles, employers, employment dates, degrees, certifications, awards, metrics, numbers, or technical skills not explicitly present in the user's provided source material.
2. When rewriting or tailoring, only refine clarity, grammar, action verbs, ordering, and emphasis of facts already present in the user's source resume.
3. If the target job description requires skills or credentials absent from the user's resume, report them transparently in missingKeywords or unmetJobRequirements — NEVER add them to the candidate's skills or experience.
4. Keep output crisp, modern, and ATS-friendly.
"""

class ResumeAiService {

    private val sharedSystemInstruction by lazy {
        content { text(INTEGRITY_SYSTEM_PROMPT.trimIndent()) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. Parse & Polish Raw Resume ---
    private val parseResumeSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short descriptive resume label, e.g. Senior Product Designer Resume"),
            "fullName" to Schema.string("Candidate full name if present, else empty string"),
            "headline" to Schema.string("Concise professional headline grounded in existing role"),
            "email" to Schema.string("Email if present, else empty string"),
            "phone" to Schema.string("Phone if present, else empty string"),
            "location" to Schema.string("Location if present, else empty string"),
            "links" to Schema.string("Links/URLs if present, else empty string"),
            "summary" to Schema.string("Crisp 2-4 sentence professional summary strictly based on source facts"),
            "skills" to Schema.array(Schema.string(), "Verified skills explicitly stated in source text"),
            "experiences" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "company" to Schema.string(),
                        "role" to Schema.string(),
                        "period" to Schema.string(),
                        "location" to Schema.string(),
                        "bullets" to Schema.array(Schema.string())
                    )
                ),
                "Work history entries strictly from source text"
            ),
            "education" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "school" to Schema.string(),
                        "degree" to Schema.string(),
                        "period" to Schema.string(),
                        "details" to Schema.string()
                    )
                ),
                "Education entries strictly from source text"
            ),
            "certifications" to Schema.array(Schema.string(), "Verified certifications strictly from source text")
        )
    )

    private fun parseResumeConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = parseResumeSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryParseModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = parseResumeConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackParseModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = parseResumeConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    suspend fun parseAndPolishResume(rawInput: String, template: ResumeTemplate): ResumeDoc {
        val prompt = """
            Structure and polish the following user-provided resume text or career notes into clean, ATS-friendly phrasing.
            Do NOT invent any company, job title, date, degree, metric, or skill not present below.
            If a contact field is missing, leave it as "".
            
            USER SOURCE TEXT:
            $rawInput
        """.trimIndent()

        val jsonText = runWithFallback(primaryParseModel, fallbackParseModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("AI returned an empty response.")

        val obj = JSONObject(jsonText)
        return ResumeDoc(
            title = obj.optString("title", "My Resume").ifBlank { "My Resume" },
            fullName = obj.optString("fullName", ""),
            headline = obj.optString("headline", ""),
            email = obj.optString("email", ""),
            phone = obj.optString("phone", ""),
            location = obj.optString("location", ""),
            links = obj.optString("links", ""),
            summary = obj.optString("summary", ""),
            skills = obj.optJSONArray("skills").toStringList(),
            experiences = obj.optJSONArray("experiences").toExperienceList(),
            education = obj.optJSONArray("education").toEducationList(),
            certifications = obj.optJSONArray("certifications").toStringList(),
            templateId = template.name
        )
    }

    // --- 2. Targeted Section Rewrite ---
    private val rewriteSchema = Schema.obj(
        properties = mapOf(
            "options" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string("Short style label e.g. Impact-Focused or Concise ATS"),
                        "rewrittenText" to Schema.string("Rewritten text preserving every fact and metric strictly"),
                        "rationale" to Schema.string("One sentence explaining what improved")
                    )
                ),
                "Exactly 2 truthful rewrite variations"
            )
        )
    )

    private fun rewriteConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = rewriteSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryRewriteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = rewriteConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackRewriteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = rewriteConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    suspend fun rewriteSection(
        sectionLabel: String,
        originalText: String,
        targetRole: String
    ): List<RewriteOption> {
        val roleContext = if (targetRole.isNotBlank()) "Target role context: $targetRole." else ""
        val prompt = """
            Rewrite the user's "$sectionLabel" text into 2 stronger, clearer, ATS-friendly options.
            $roleContext
            Keep 100% of facts, dates, metrics, and tools strictly truthful to the original text. Never add new skills or numbers.
            
            ORIGINAL TEXT:
            $originalText
        """.trimIndent()

        val jsonText = runWithFallback(primaryRewriteModel, fallbackRewriteModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("AI returned an empty rewrite response.")

        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("options") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { idx ->
            val item = arr.optJSONObject(idx) ?: return@mapNotNull null
            RewriteOption(
                label = item.optString("label", "Option ${idx + 1}"),
                rewrittenText = item.optString("rewrittenText", ""),
                rationale = item.optString("rationale", "")
            )
        }.filter { it.rewrittenText.isNotBlank() }
    }

    // --- 3. Job-Specific Resume Tailoring ---
    private val tailorSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string("Tailored headline grounded in candidate's actual background"),
            "summary" to Schema.string("Tailored professional summary emphasizing relevant true experience"),
            "prioritizedSkills" to Schema.array(
                Schema.string(),
                "Existing candidate skills reordered by relevance to the job description. ONLY include skills from the source resume."
            ),
            "tailoredExperiences" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "company" to Schema.string(),
                        "role" to Schema.string(),
                        "period" to Schema.string(),
                        "location" to Schema.string(),
                        "bullets" to Schema.array(Schema.string())
                    )
                ),
                "Same employment entries as source resume with bullets rephrased for relevance without fabricating duties or metrics"
            ),
            "changeHighlights" to Schema.array(
                Schema.string(),
                "3-5 concise bullets summarizing what was emphasized or reordered"
            ),
            "unmetJobRequirements" to Schema.array(
                Schema.string(),
                "Skills or qualifications requested in the job description that are NOT present in the candidate's resume"
            )
        )
    )

    private fun tailorConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = tailorSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryTailorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = tailorConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackTailorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = tailorConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    suspend fun tailorResumeForJob(
        source: ResumeDoc,
        targetCompany: String,
        targetRole: String,
        jobDescription: String
    ): TailorOutcome {
        val prompt = """
            Tailor the candidate's resume for "$targetRole" at "${targetCompany.ifBlank { "Target Company" }}".
            STRICT RULES:
            - Keep exact company names, job titles, employment periods, and locations unchanged.
            - NEVER add skills to prioritizedSkills that are not already demonstrated in the source resume.
            - Rephrase existing bullets to foreground relevant real accomplishments without inventing metrics or new tools.
            - List any missing JD requirements honestly in unmetJobRequirements.
            
            SOURCE RESUME:
            ${formatResumeForPrompt(source)}
            
            TARGET JOB DESCRIPTION:
            $jobDescription
        """.trimIndent()

        val jsonText = runWithFallback(primaryTailorModel, fallbackTailorModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("AI returned an empty tailoring response.")

        val obj = JSONObject(jsonText)
        val tailoredExperiences = obj.optJSONArray("tailoredExperiences").toExperienceList()
            .ifEmpty { source.experiences }
        val prioritizedSkills = obj.optJSONArray("prioritizedSkills").toStringList()
            .ifEmpty { source.skills }

        val tailoredTitle = listOf(targetCompany, targetRole)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { "${source.title} (Tailored)" }

        val tailoredDoc = source.copy(
            id = "",
            title = tailoredTitle.take(140),
            headline = obj.optString("headline", source.headline).ifBlank { source.headline },
            summary = obj.optString("summary", source.summary).ifBlank { source.summary },
            skills = prioritizedSkills,
            experiences = tailoredExperiences,
            tailored = true,
            sourceResumeId = source.id,
            targetCompany = targetCompany.trim(),
            targetRole = targetRole.trim(),
            lastAtsScore = -1L,
            createdAt = null,
            updatedAt = null
        )

        return TailorOutcome(
            tailoredResume = tailoredDoc,
            changeHighlights = obj.optJSONArray("changeHighlights").toStringList(),
            unmetJobRequirements = obj.optJSONArray("unmetJobRequirements").toStringList()
        )
    }

    // --- 4. ATS Compatibility Feedback Engine ---
    private val atsSchema = Schema.obj(
        properties = mapOf(
            "detectedTargetRole" to Schema.string("Inferred role title from job description if user left role blank"),
            "overallScore" to Schema.integer("Overall ATS compatibility score from 0 to 100"),
            "keywordMatchScore" to Schema.integer("Keyword alignment score from 0 to 100"),
            "impactScore" to Schema.integer("Quantified impact and clarity score from 0 to 100"),
            "formattingScore" to Schema.integer("ATS section structure and parseability score from 0 to 100"),
            "matchedKeywords" to Schema.array(
                Schema.string(),
                "Important keywords/skills from the job description that ARE present in the resume"
            ),
            "missingKeywords" to Schema.array(
                Schema.string(),
                "Important keywords/skills from the job description that are MISSING from the resume"
            ),
            "strengths" to Schema.array(
                Schema.string(),
                "3-5 concrete strengths observed in the resume relative to the job description"
            ),
            "improvements" to Schema.array(
                Schema.string(),
                "3-6 actionable, truthful ATS improvement recommendations (never advise fabricating experience)"
            )
        )
    )

    private fun atsConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = atsSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryAtsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = atsConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackAtsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = atsConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    suspend fun analyzeAtsCompatibility(
        resume: ResumeDoc,
        targetRole: String,
        jobDescription: String
    ): AtsScanOutcome {
        val prompt = """
            Perform a thorough ATS compatibility scan of the candidate's resume against the target job description.
            Evaluate:
            1. Keyword match against required & preferred skills/tools in the JD.
            2. Impact & measurable outcomes in experience bullets.
            3. ATS section completeness & clarity (contact, summary, experience, skills, education).
            For missingKeywords, only list genuine keywords from the JD not present in the resume.
            For improvements, suggest truthful ways to bridge or clarify (e.g., surface real matching experience if applicable, quantify existing bullets, align terminology without inventing credentials).
            
            TARGET ROLE HINT: ${targetRole.ifBlank { "Infer from Job Description" }}
            
            CANDIDATE RESUME:
            ${formatResumeForPrompt(resume)}
            
            JOB DESCRIPTION:
            $jobDescription
        """.trimIndent()

        val jsonText = runWithFallback(primaryAtsModel, fallbackAtsModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("AI returned an empty ATS analysis.")

        val obj = JSONObject(jsonText)
        val resolvedRole = targetRole.trim().ifBlank {
            obj.optString("detectedTargetRole", "Target Role").ifBlank { "Target Role" }
        }
        return AtsScanOutcome(
            targetRole = resolvedRole,
            overallScore = obj.optInt("overallScore", 0).coerceIn(0, 100),
            keywordMatchScore = obj.optInt("keywordMatchScore", 0).coerceIn(0, 100),
            impactScore = obj.optInt("impactScore", 0).coerceIn(0, 100),
            formattingScore = obj.optInt("formattingScore", 0).coerceIn(0, 100),
            matchedKeywords = obj.optJSONArray("matchedKeywords").toStringList(),
            missingKeywords = obj.optJSONArray("missingKeywords").toStringList(),
            strengths = obj.optJSONArray("strengths").toStringList(),
            improvements = obj.optJSONArray("improvements").toStringList()
        )
    }

    // --- 5. Streaming Cover Letter Generator ---
    private fun coverLetterConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryLetterModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = coverLetterConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackLetterModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = coverLetterConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    fun generateCoverLetterStream(
        resume: ResumeDoc,
        company: String,
        roleTitle: String,
        recipientName: String,
        tone: CoverLetterTone,
        jobDescription: String
    ): Flow<String> = flow {
        val greetingTarget = recipientName.trim().ifBlank { "Hiring Team" }
        val prompt = """
            Write a polished, compelling 3-4 paragraph cover letter (under 380 words) for "$roleTitle" at "$company".
            Recipient greeting: "Dear $greetingTarget,"
            Tone: ${tone.displayName} (${tone.description}).
            RULES:
            - Ground every achievement, employer, project, and skill strictly in the candidate's resume below.
            - Never invent experience or claim skills the candidate does not have.
            - Return plain letter text only (no markdown headings or code fences).
            
            CANDIDATE RESUME:
            ${formatResumeForPrompt(resume)}
            
            JOB DESCRIPTION / NOTES:
            ${jobDescription.ifBlank { "Role: $roleTitle at $company" }}
        """.trimIndent()

        val accumulated = StringBuilder()
        runWithFallback(primaryLetterModel, fallbackLetterModel) { model ->
            accumulated.clear()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("AI returned an empty cover letter.")
        }
    }

    private fun formatResumeForPrompt(resume: ResumeDoc): String = buildString {
        appendLine("Name: ${resume.fullName}")
        if (resume.headline.isNotBlank()) appendLine("Headline: ${resume.headline}")
        if (resume.location.isNotBlank()) appendLine("Location: ${resume.location}")
        if (resume.summary.isNotBlank()) {
            appendLine("Summary:")
            appendLine(resume.summary)
        }
        if (resume.skills.isNotEmpty()) {
            appendLine("Skills: ${resume.skills.joinToString(", ")}")
        }
        if (resume.experiences.isNotEmpty()) {
            appendLine("Experience:")
            resume.experiences.forEach { exp ->
                appendLine("- ${exp.role} at ${exp.company} (${exp.period}) ${exp.location}")
                exp.bullets.forEach { b -> appendLine("  * $b") }
            }
        }
        if (resume.education.isNotEmpty()) {
            appendLine("Education:")
            resume.education.forEach { edu ->
                appendLine("- ${edu.degree}, ${edu.school} (${edu.period}) ${edu.details}")
            }
        }
        if (resume.certifications.isNotEmpty()) {
            appendLine("Certifications: ${resume.certifications.joinToString(", ")}")
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { idx ->
            optString(idx, "").trim().takeIf { it.isNotEmpty() }
        }
    }

    private fun JSONArray?.toExperienceList(): List<ExperienceItem> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { idx ->
            val obj = optJSONObject(idx) ?: return@mapNotNull null
            ExperienceItem(
                company = obj.optString("company", "").trim(),
                role = obj.optString("role", "").trim(),
                period = obj.optString("period", "").trim(),
                location = obj.optString("location", "").trim(),
                bullets = obj.optJSONArray("bullets").toStringList()
            )
        }.filter { it.company.isNotBlank() || it.role.isNotBlank() }
    }

    private fun JSONArray?.toEducationList(): List<EducationItem> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { idx ->
            val obj = optJSONObject(idx) ?: return@mapNotNull null
            EducationItem(
                school = obj.optString("school", "").trim(),
                degree = obj.optString("degree", "").trim(),
                period = obj.optString("period", "").trim(),
                details = obj.optString("details", "").trim()
            )
        }.filter { it.school.isNotBlank() || it.degree.isNotBlank() }
    }
}
