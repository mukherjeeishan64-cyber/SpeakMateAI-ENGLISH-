package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class AccessRole {
    USER,
    STAFF,
    ADMIN;

    val canAccessPanel: Boolean
        get() = this == STAFF || this == ADMIN

    val isPrimaryAdmin: Boolean
        get() = this == ADMIN
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "Learner",
    val nativeLanguage: String = "Bengali",
    val learningGoals: List<String> = listOf("Fluent Speaking", "Daily Conversation"),
    val dailyGoalMinutes: Long = 15L,
    val cefrLevel: String = "A1",
    val photoUri: String = "",
    val xp: Long = 0L,
    val streakDays: Long = 1L,
    val lastActiveDate: String = "",
    val lessonsCompletedCount: Long = 0L,
    val speakingMinutes: Long = 0L,
    val placementCompleted: Boolean = false,
    val leaderboardOptIn: Boolean = false,
    val premiumActive: Boolean = false,
    val subscriptionTier: String = "NONE",
    val subscriptionExpiresAt: Timestamp? = null,
    val activePlanId: String = "",
    val lastVerifiedOrderId: String = "",
    val preferredVoiceName: String = "",
    val speechSpeed: Double = 1.0,
    val reminderEnabled: Boolean = false,
    val reminderHour: Long = 20L,
    val reminderMinute: Long = 0L,
    val onboardingDone: Boolean = false,
    val accountSuspended: Boolean = false,
    val suspensionReason: String = "",
    val role: String = "USER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val cefrLevel: String = "A1",
    val xp: Long = 0L,
    val streakDays: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LessonProgress(
    @DocumentId val id: String = "",
    val lessonId: String = "",
    val category: String = "",
    val cefrLevel: String = "A1",
    val completed: Boolean = false,
    val score: Long = 0L,
    val feedback: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedWord(
    @DocumentId val id: String = "",
    val word: String = "",
    val bengaliMeaning: String = "",
    val englishDefinition: String = "",
    val exampleSentence: String = "",
    val category: String = "General",
    val cefrLevel: String = "A1",
    val favorite: Boolean = false,
    val masteryLevel: Long = 0L,
    val repetitions: Long = 0L,
    val nextReviewEpochDay: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TutorSession(
    @DocumentId val id: String = "",
    val mode: String = "TUTOR",
    val scenario: String = "Daily life",
    val difficulty: String = "BEGINNER",
    val title: String = "",
    val transcriptSummary: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FluencyReport(
    @DocumentId val id: String = "",
    val topic: String = "",
    val transcript: String = "",
    val durationSeconds: Long = 60L,
    val wordsPerMinute: Long = 0L,
    val fillerWordCount: Long = 0L,
    val overallScore: Long = 0L,
    val fluencyScore: Long = 0L,
    val grammarScore: Long = 0L,
    val vocabularyScore: Long = 0L,
    val confidenceScore: Long = 0L,
    val strengths: List<String> = emptyList(),
    val weaknesses: List<String> = emptyList(),
    val correctedSentences: List<String> = emptyList(),
    val recommendations: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeneratedLesson(
    @DocumentId val id: String = "",
    val title: String = "",
    val cefrLevel: String = "B1",
    val goal: String = "",
    val topic: String = "",
    val durationMinutes: Long = 10L,
    val introduction: String = "",
    val grammarSummary: String = "",
    val vocabulary: List<String> = emptyList(),
    val dialogueLines: List<String> = emptyList(),
    val exercises: List<String> = emptyList(),
    val speakingTask: String = "",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TestResult(
    @DocumentId val id: String = "",
    val testType: String = "GRAMMAR",
    val title: String = "",
    val score: Long = 0L,
    val correctCount: Long = 0L,
    val totalCount: Long = 1L,
    val timeTakenSeconds: Long = 0L,
    val recommendedLevel: String = "A1",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val priority: String = "INFO",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomLesson(
    @DocumentId val id: String = "",
    val title: String = "",
    val category: String = "",
    val cefrLevel: String = "A1",
    val introduction: String = "",
    val explanation: String = "",
    val examples: List<String> = emptyList(),
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomVocabulary(
    @DocumentId val id: String = "",
    val word: String = "",
    val bengaliMeaning: String = "",
    val englishDefinition: String = "",
    val exampleSentence: String = "",
    val category: String = "General",
    val cefrLevel: String = "A1",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomGrammar(
    @DocumentId val id: String = "",
    val title: String = "",
    val explanation: String = "",
    val bengaliExplanation: String = "",
    val examples: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReportedProblem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "General",
    val description: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "SpeakMate AI is undergoing scheduled improvements. Please check back shortly.",
    val tutorEnabled: Boolean = true,
    val fluencyXRayEnabled: Boolean = true,
    val lessonGeneratorEnabled: Boolean = true,
    val aiTeacherEnabled: Boolean = true,
    val aiVoiceEnabled: Boolean = true,
    val leaderboardEnabled: Boolean = true,
    val courseEnabled: Boolean = true,
    val grammarEnabled: Boolean = true,
    val vocabularyEnabled: Boolean = true,
    val readingLabEnabled: Boolean = true,
    val assessmentsEnabled: Boolean = true,
    val subscriptionsEnabled: Boolean = true,
    val defaultCoachStyle: String = "FRIENDLY",
    val forceFastAiMode: Boolean = false,
    val globalBannerText: String = "",
    val defaultReminderHour: Long = 20L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val role: String = "STAFF",
    val aiAccessAuthorized: Boolean = false,
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPlan(
    @DocumentId val id: String = "",
    val planId: String = "",
    val name: String = "",
    val tier: String = "PREMIUM_MONTHLY",
    val priceInr: Double = 99.0,
    val durationDays: Long = 30L,
    val badge: String = "",
    val description: String = "",
    val features: List<String> = emptyList(),
    val benefits: List<String> = emptyList(),
    val fairUseDailyAiLimit: Long = 200L,
    val sortOrder: Long = 0L,
    @get:PropertyName("isTrial")
    @field:PropertyName("isTrial")
    val isTrial: Boolean = false,
    val published: Boolean? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:PropertyName("isPublished")
    @field:PropertyName("isPublished")
    val isPublishedFlag: Boolean? = null
) {
    /**
     * Effective publication state. Fails closed if any of Firestore `isPublished`,
     * `published`, or legacy `active` (when `published` is absent) is explicitly false.
     * Excluded from Firestore bean mapping to avoid colliding with `getPublished()`.
     */
    @get:Exclude
    val isPublished: Boolean
        get() = (isPublishedFlag ?: true) && (published ?: active)

    @get:Exclude
    val effectiveFeatures: List<String>
        get() = features.ifEmpty { benefits }

    @get:Exclude
    val isTrialPlan: Boolean
        get() = isTrial || tier.equals("TRIAL_1DAY", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class UserSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planId: String = "",
    val planName: String = "No Active Plan",
    val tier: String = "NONE",
    val status: String = "inactive",
    val active: Boolean = false,
    val startDate: Timestamp? = null,
    val endDate: Timestamp? = null,
    val startedAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val trialUsed: Boolean = false,
    val lastOrderId: String = "",
    val lastAmountInr: Double = 0.0,
    val lastPaidAmountInr: Double? = null,
    val lastUtr: String = "",
    val fairUseDailyAiLimit: Long = 200L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectiveStartDate: Timestamp?
        get() = startDate ?: startedAt

    val effectiveEndDate: Timestamp?
        get() = endDate ?: expiresAt

    val isEffectivelyActive: Boolean
        get() = (status.equals("active", ignoreCase = true) || active)

    val effectiveLastPaidAmountInr: Double
        get() = lastPaidAmountInr?.takeIf { it > 0.0 } ?: lastAmountInr
}

@Keep
@IgnoreExtraProperties
data class PaymentOrder(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val uid: String = "",
    val planId: String = "",
    val planName: String = "",
    val tier: String = "PREMIUM_MONTHLY",
    val amountInr: Double = 0.0,
    val payableAmountInr: Double? = null,
    val paidAmountInr: Double? = null,
    val durationDays: Long = 30L,
    val status: String = "PENDING",
    val qrUrl: String = "",
    val checkoutUrl: String = "",
    val upiId: String = "",
    val upiIntent: String = "",
    val createdAtIst: String = "",
    val expiresAtIst: String = "",
    val expiresAt: Timestamp? = null,
    val utr: String = "",
    val senderName: String = "",
    val paymentTime: String = "",
    val grantedExpiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectivePayableAmountInr: Double
        get() = payableAmountInr?.takeIf { it > 0.0 } ?: amountInr

    val effectivePaidAmountInr: Double?
        get() = paidAmountInr?.takeIf { it > 0.0 }
            ?: if (status == "PAID" && effectivePayableAmountInr > 0.0) effectivePayableAmountInr else null
}

@Keep
@IgnoreExtraProperties
data class PaymentTransaction(
    @DocumentId val id: String = "",
    val transactionId: String = "",
    val orderId: String = "",
    val uid: String = "",
    val planId: String = "",
    val planName: String = "",
    val tier: String = "PREMIUM_MONTHLY",
    val amountInr: Double = 0.0,
    val payableAmountInr: Double? = null,
    val paidAmountInr: Double? = null,
    val durationDays: Long = 30L,
    val status: String = "PAID",
    val refundStatus: String = "NONE",
    val refundNote: String = "",
    val utr: String = "",
    val senderName: String = "",
    val paymentTime: String = "",
    val verifiedSource: String = "",
    val receiptUrl: String = "",
    val expiresAtAfterGrant: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectivePayableAmountInr: Double
        get() = payableAmountInr?.takeIf { it > 0.0 } ?: amountInr

    val effectivePaidAmountInr: Double
        get() = paidAmountInr?.takeIf { it > 0.0 } ?: effectivePayableAmountInr
}
