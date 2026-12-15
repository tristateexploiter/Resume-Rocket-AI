package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ResumeTemplate(
    val displayName: String,
    val subtitle: String,
    val badge: String
) {
    CLASSIC_EXECUTIVE(
        displayName = "Classic Executive",
        subtitle = "Editorial serif headers with traditional hierarchy",
        badge = "Serif"
    ),
    MODERN_SLATE(
        displayName = "Modern Slate",
        subtitle = "Clean geometric layout with structured skill pills",
        badge = "Balanced"
    ),
    MINIMAL_MONO(
        displayName = "Minimalist Mono",
        subtitle = "Sharp technical grid with monospace section tags",
        badge = "ATS Crisp"
    );

    companion object {
        fun fromRaw(raw: String): ResumeTemplate =
            entries.firstOrNull { it.name == raw } ?: MODERN_SLATE
    }
}

enum class CoverLetterTone(val displayName: String, val description: String) {
    EXECUTIVE("Executive", "Authoritative, concise, outcome-driven"),
    MODERN("Crisp Modern", "Direct, energetic, collaborative"),
    WARM("Warm & Story-Led", "Personable, mission-aligned, thoughtful");

    companion object {
        fun fromRaw(raw: String): CoverLetterTone =
            entries.firstOrNull { it.name == raw } ?: MODERN
    }
}

@Keep
@IgnoreExtraProperties
data class ExperienceItem(
    val company: String = "",
    val role: String = "",
    val period: String = "",
    val location: String = "",
    val bullets: List<String> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class EducationItem(
    val school: String = "",
    val degree: String = "",
    val period: String = "",
    val details: String = ""
)

@Keep
@IgnoreExtraProperties
data class ResumeDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val fullName: String = "",
    val headline: String = "",
    val email: String = "",
    val phone: String = "",
    val location: String = "",
    val links: String = "",
    val summary: String = "",
    val skills: List<String> = emptyList(),
    val experiences: List<ExperienceItem> = emptyList(),
    val education: List<EducationItem> = emptyList(),
    val certifications: List<String> = emptyList(),
    val templateId: String = ResumeTemplate.MODERN_SLATE.name,
    val tailored: Boolean = false,
    val sourceResumeId: String = "",
    val targetCompany: String = "",
    val targetRole: String = "",
    val lastAtsScore: Long = -1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun templateEnum(): ResumeTemplate = ResumeTemplate.fromRaw(templateId)
}

@Keep
@IgnoreExtraProperties
data class CoverLetterDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val resumeId: String = "",
    val company: String = "",
    val roleTitle: String = "",
    val tone: String = CoverLetterTone.MODERN.name,
    val recipientName: String = "",
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toneEnum(): CoverLetterTone = CoverLetterTone.fromRaw(tone)
}

@Keep
@IgnoreExtraProperties
data class AtsReportDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val resumeId: String = "",
    val resumeTitle: String = "",
    val targetRole: String = "",
    val jobDescriptionExcerpt: String = "",
    val overallScore: Long = 0L,
    val keywordMatchScore: Long = 0L,
    val impactScore: Long = 0L,
    val formattingScore: Long = 0L,
    val matchedKeywords: List<String> = emptyList(),
    val missingKeywords: List<String> = emptyList(),
    val strengths: List<String> = emptyList(),
    val improvements: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class RewriteOption(
    val label: String,
    val rewrittenText: String,
    val rationale: String
)

data class TailorOutcome(
    val tailoredResume: ResumeDoc,
    val changeHighlights: List<String>,
    val unmetJobRequirements: List<String>
)

data class AtsScanOutcome(
    val targetRole: String,
    val overallScore: Int,
    val keywordMatchScore: Int,
    val impactScore: Int,
    val formattingScore: Int,
    val matchedKeywords: List<String>,
    val missingKeywords: List<String>,
    val strengths: List<String>,
    val improvements: List<String>
)
