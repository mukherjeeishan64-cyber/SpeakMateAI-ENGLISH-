package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable data object Dashboard : Route
    @Serializable data object Tutor : Route
    @Serializable data object AiVoiceCall : Route
    @Serializable data object AnimatedTutor : Route
    @Serializable data object FluencyXRay : Route
    @Serializable data object Course : Route
    @Serializable data class LessonDetail(val lessonId: String) : Route
    @Serializable data object GrammarMaster : Route
    @Serializable data object VocabularyBuilder : Route
    @Serializable data object ReadingLab : Route
    @Serializable data object AiLessonGenerator : Route
    @Serializable data object AiTeacher : Route
    @Serializable data object Assessments : Route
    @Serializable data object ProgressGamification : Route
    @Serializable data object SubscriptionPlans : Route
    @Serializable data object ProfileSettings : Route
    @Serializable data object AdminDashboard : Route
}
