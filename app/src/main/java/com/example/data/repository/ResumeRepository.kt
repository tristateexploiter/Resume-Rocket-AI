package com.example.data.repository

import com.example.data.model.AtsReportDoc
import com.example.data.model.CoverLetterDoc
import com.example.data.model.CoverLetterTone
import com.example.data.model.EducationItem
import com.example.data.model.ExperienceItem
import com.example.data.model.ResumeDoc
import com.example.data.model.ResumeTemplate
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ResumeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun resumesCollection(uid: String) =
        db.collection("users").document(uid).collection("resumes")

    private fun coverLettersCollection(uid: String) =
        db.collection("users").document(uid).collection("coverLetters")

    private fun atsReportsCollection(uid: String) =
        db.collection("users").document(uid).collection("atsReports")

    fun observeResumes(userId: String): Flow<List<ResumeDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/resumes"
        emitAll(
            resumesCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ResumeDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCoverLetters(userId: String): Flow<List<CoverLetterDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/coverLetters"
        emitAll(
            coverLettersCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CoverLetterDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAtsReports(userId: String): Flow<List<AtsReportDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/atsReports"
        emitAll(
            atsReportsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AtsReportDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: it.updatedAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveResume(resume: ResumeDoc): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/resumes"
        return try {
            val uid = requireUserId()
            val sanitized = sanitizeResume(resume, uid)
            val isCreate = sanitized.id.isBlank()
            val docRef = if (isCreate) {
                resumesCollection(uid).document()
            } else {
                resumesCollection(uid).document(sanitized.id)
            }
            docPath = docRef.path

            if (isCreate) {
                val payload = mapOf(
                    "userId" to uid,
                    "title" to sanitized.title,
                    "fullName" to sanitized.fullName,
                    "headline" to sanitized.headline,
                    "email" to sanitized.email,
                    "phone" to sanitized.phone,
                    "location" to sanitized.location,
                    "links" to sanitized.links,
                    "summary" to sanitized.summary,
                    "skills" to sanitized.skills,
                    "experiences" to sanitized.experiences.map(::experienceToMap),
                    "education" to sanitized.education.map(::educationToMap),
                    "certifications" to sanitized.certifications,
                    "templateId" to sanitized.templateId,
                    "tailored" to sanitized.tailored,
                    "sourceResumeId" to sanitized.sourceResumeId,
                    "targetCompany" to sanitized.targetCompany,
                    "targetRole" to sanitized.targetRole,
                    "lastAtsScore" to sanitized.lastAtsScore,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "title" to sanitized.title,
                    "fullName" to sanitized.fullName,
                    "headline" to sanitized.headline,
                    "email" to sanitized.email,
                    "phone" to sanitized.phone,
                    "location" to sanitized.location,
                    "links" to sanitized.links,
                    "summary" to sanitized.summary,
                    "skills" to sanitized.skills,
                    "experiences" to sanitized.experiences.map(::experienceToMap),
                    "education" to sanitized.education.map(::educationToMap),
                    "certifications" to sanitized.certifications,
                    "templateId" to sanitized.templateId,
                    "tailored" to sanitized.tailored,
                    "sourceResumeId" to sanitized.sourceResumeId,
                    "targetCompany" to sanitized.targetCompany,
                    "targetRole" to sanitized.targetRole,
                    "lastAtsScore" to sanitized.lastAtsScore,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (resume.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateResumeAtsScore(resumeId: String, score: Int): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/resumes/$resumeId"
        return try {
            val uid = requireUserId()
            require(resumeId.isNotBlank()) { "Resume ID must not be blank." }
            val boundedScore = score.coerceIn(0, 100).toLong()
            val docRef = resumesCollection(uid).document(resumeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "lastAtsScore" to boundedScore,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteResume(resumeId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/resumes/$resumeId"
        return try {
            val uid = requireUserId()
            require(resumeId.isNotBlank()) { "Resume ID must not be blank." }
            val docRef = resumesCollection(uid).document(resumeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCoverLetter(letter: CoverLetterDoc): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/coverLetters"
        return try {
            val uid = requireUserId()
            val title = letter.title.trim().ifBlank {
                listOf(letter.company, letter.roleTitle).filter { it.isNotBlank() }.joinToString(" — ")
                    .ifBlank { "Untitled Cover Letter" }
            }.take(140)
            val body = letter.body.trim().ifBlank { "Cover letter draft" }.take(12000)
            val validTone = CoverLetterTone.fromRaw(letter.tone).name
            val isCreate = letter.id.isBlank()
            val docRef = if (isCreate) {
                coverLettersCollection(uid).document()
            } else {
                coverLettersCollection(uid).document(letter.id)
            }
            docPath = docRef.path

            if (isCreate) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "resumeId" to letter.resumeId.take(128),
                        "company" to letter.company.trim().take(120),
                        "roleTitle" to letter.roleTitle.trim().take(120),
                        "tone" to validTone,
                        "recipientName" to letter.recipientName.trim().take(120),
                        "body" to body,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to title,
                        "resumeId" to letter.resumeId.take(128),
                        "company" to letter.company.trim().take(120),
                        "roleTitle" to letter.roleTitle.trim().take(120),
                        "tone" to validTone,
                        "recipientName" to letter.recipientName.trim().take(120),
                        "body" to body,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (letter.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCoverLetter(letterId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/coverLetters/$letterId"
        return try {
            val uid = requireUserId()
            require(letterId.isNotBlank()) { "Cover letter ID must not be blank." }
            val docRef = coverLettersCollection(uid).document(letterId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAtsReport(report: AtsReportDoc): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/atsReports"
        return try {
            val uid = requireUserId()
            val docRef = atsReportsCollection(uid).document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "resumeId" to report.resumeId.take(128),
                    "resumeTitle" to report.resumeTitle.trim().ifBlank { "Resume" }.take(140),
                    "targetRole" to report.targetRole.trim().ifBlank { "Target Role" }.take(140),
                    "jobDescriptionExcerpt" to report.jobDescriptionExcerpt.trim().take(500),
                    "overallScore" to report.overallScore.coerceIn(0L, 100L),
                    "keywordMatchScore" to report.keywordMatchScore.coerceIn(0L, 100L),
                    "impactScore" to report.impactScore.coerceIn(0L, 100L),
                    "formattingScore" to report.formattingScore.coerceIn(0L, 100L),
                    "matchedKeywords" to report.matchedKeywords.map { it.trim() }.filter { it.isNotEmpty() }.take(50),
                    "missingKeywords" to report.missingKeywords.map { it.trim() }.filter { it.isNotEmpty() }.take(50),
                    "strengths" to report.strengths.map { it.trim() }.filter { it.isNotEmpty() }.take(20),
                    "improvements" to report.improvements.map { it.trim() }.filter { it.isNotEmpty() }.take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAtsReport(reportId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/atsReports/$reportId"
        return try {
            val uid = requireUserId()
            require(reportId.isNotBlank()) { "Report ID must not be blank." }
            val docRef = atsReportsCollection(uid).document(reportId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun sanitizeResume(resume: ResumeDoc, uid: String): ResumeDoc {
        val validTemplate = ResumeTemplate.fromRaw(resume.templateId).name
        return resume.copy(
            userId = uid,
            title = resume.title.trim().ifBlank { "Untitled Resume" }.take(140),
            fullName = resume.fullName.trim().take(120),
            headline = resume.headline.trim().take(160),
            email = resume.email.trim().take(160),
            phone = resume.phone.trim().take(40),
            location = resume.location.trim().take(120),
            links = resume.links.trim().take(300),
            summary = resume.summary.trim().take(2500),
            skills = resume.skills.map { it.trim() }.filter { it.isNotEmpty() }.take(50),
            experiences = resume.experiences.take(20).map { exp ->
                exp.copy(
                    company = exp.company.trim().take(120),
                    role = exp.role.trim().take(120),
                    period = exp.period.trim().take(80),
                    location = exp.location.trim().take(120),
                    bullets = exp.bullets.map { it.trim() }.filter { it.isNotEmpty() }.take(15)
                )
            },
            education = resume.education.take(12).map { edu ->
                edu.copy(
                    school = edu.school.trim().take(140),
                    degree = edu.degree.trim().take(140),
                    period = edu.period.trim().take(80),
                    details = edu.details.trim().take(300)
                )
            },
            certifications = resume.certifications.map { it.trim() }.filter { it.isNotEmpty() }.take(25),
            templateId = validTemplate,
            sourceResumeId = resume.sourceResumeId.trim().take(128),
            targetCompany = resume.targetCompany.trim().take(120),
            targetRole = resume.targetRole.trim().take(120),
            lastAtsScore = resume.lastAtsScore.coerceIn(-1L, 100L)
        )
    }

    private fun experienceToMap(exp: ExperienceItem): Map<String, Any> = mapOf(
        "company" to exp.company,
        "role" to exp.role,
        "period" to exp.period,
        "location" to exp.location,
        "bullets" to exp.bullets
    )

    private fun educationToMap(edu: EducationItem): Map<String, Any> = mapOf(
        "school" to edu.school,
        "degree" to edu.degree,
        "period" to edu.period,
        "details" to edu.details
    )
}
