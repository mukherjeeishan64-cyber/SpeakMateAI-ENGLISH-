package com.example.core

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.Teal500
import java.util.Locale

private const val LOCALE_PREFS_NAME = "speakmate_locale_prefs"
private const val KEY_APP_LANGUAGE = "app_language_code"

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String,
    val aiLanguageName: String,
    val speechLocaleTag: String
) {
    ENGLISH(
        code = "en",
        nativeLabel = "English",
        englishLabel = "English",
        aiLanguageName = "English",
        speechLocaleTag = "en-US"
    ),
    BENGALI(
        code = "bn",
        nativeLabel = "বাংলা",
        englishLabel = "Bengali",
        aiLanguageName = "Bengali",
        speechLocaleTag = "bn-IN"
    ),
    HINDI(
        code = "hi",
        nativeLabel = "हिन्दी",
        englishLabel = "Hindi",
        aiLanguageName = "Hindi",
        speechLocaleTag = "hi-IN"
    );

    companion object {
        fun fromCode(raw: String?): AppLanguage {
            val normalized = raw.orEmpty().trim().lowercase(Locale.ROOT)
            return when {
                normalized.startsWith("bn") || normalized == "bengali" || normalized == "bangla" -> BENGALI
                normalized.startsWith("hi") || normalized == "hindi" -> HINDI
                else -> ENGLISH
            }
        }

        fun detectSupportedOrDefault(locale: Locale = Locale.getDefault()): AppLanguage {
            return when (locale.language.lowercase(Locale.ROOT)) {
                "bn" -> BENGALI
                "hi" -> HINDI
                else -> ENGLISH
            }
        }
    }
}

object AppLocaleHelper {
    fun getSavedLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(LOCALE_PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_APP_LANGUAGE, null)
        return if (saved.isNullOrBlank()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val sysLocales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
                val tag = sysLocales?.takeIf { !it.isEmpty }?.get(0)?.language
                if (!tag.isNullOrBlank()) AppLanguage.fromCode(tag) else AppLanguage.ENGLISH
            } else {
                AppLanguage.ENGLISH
            }
        } else {
            AppLanguage.fromCode(saved)
        }
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        val prefs = context.getSharedPreferences(LOCALE_PREFS_NAME, Context.MODE_PRIVATE)
        val previousCode = prefs.getString(KEY_APP_LANGUAGE, null)
        if (previousCode != language.code) {
            prefs.edit()
                .putString(KEY_APP_LANGUAGE, language.code)
                .apply()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val localeManager = context.getSystemService(LocaleManager::class.java)
                val currentTag = localeManager?.applicationLocales
                    ?.takeIf { !it.isEmpty }
                    ?.get(0)
                    ?.language
                if (!language.code.equals(currentTag, ignoreCase = true)) {
                    localeManager?.applicationLocales = LocaleList.forLanguageTags(language.code)
                }
            }
        }
    }

    fun buildLocalizedConfiguration(baseConfig: Configuration, language: AppLanguage): Configuration {
        val locale = Locale.forLanguageTag(language.code)
        return Configuration(baseConfig).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
    }

    /**
     * Applies [language] directly to [context]'s own Resources configuration in-place while
     * keeping the Activity instance (and Compose `LocalContext.current`) intact.
     *
     * Returns the updated [Configuration] copy suitable for `LocalConfiguration`.
     */
    @Suppress("DEPRECATION")
    fun applyLocaleInPlace(context: Context, language: AppLanguage): Configuration {
        val locale = Locale.forLanguageTag(language.code)
        if (!Locale.getDefault().language.equals(locale.language, ignoreCase = true)) {
            Locale.setDefault(locale)
        }
        val resources = context.resources
        val updatedConfig = buildLocalizedConfiguration(resources.configuration, language)
        val currentLocaleTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            resources.configuration.locales.takeIf { !it.isEmpty }?.get(0)?.language
        } else {
            resources.configuration.locale?.language
        }
        if (!locale.language.equals(currentLocaleTag, ignoreCase = true)) {
            resources.updateConfiguration(updatedConfig, resources.displayMetrics)
        }
        return updatedConfig
    }

    /**
     * Creates a detached localized Context for non-Activity resource lookups
     * (e.g. notifications, unit tests). Do NOT provide this as Compose `LocalContext`,
     * because `createConfigurationContext` drops the Activity reference.
     */
    fun createLocalizedContext(base: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.code)
        if (!Locale.getDefault().language.equals(locale.language, ignoreCase = true)) {
            Locale.setDefault(locale)
        }
        val config = buildLocalizedConfiguration(base.resources.configuration, language)
        return base.createConfigurationContext(config)
    }

    fun applySavedLocaleOnAttach(base: Context): Context {
        val prefs = base.getSharedPreferences(LOCALE_PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_APP_LANGUAGE, null) ?: return base
        return createLocalizedContext(base, AppLanguage.fromCode(saved))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageSelectorCard(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    ClayCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        shadowElevation = 9.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Translate,
                    contentDescription = null,
                    tint = Teal500
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(R.string.language_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.language_section_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { lang ->
                    ClayChip(
                        label = lang.nativeLabel,
                        selected = selectedLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        modifier = Modifier.testTag("language_option_${lang.code}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactLanguageSwitcherRow(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppLanguage.entries.forEach { lang ->
            ClayChip(
                label = lang.nativeLabel,
                selected = selectedLanguage == lang,
                onClick = { onSelectLanguage(lang) },
                modifier = Modifier.testTag("compact_lang_${lang.code}")
            )
        }
    }
}

/**
 * Target language the user wants to LEARN. Strictly independent from [AppLanguage]
 * (the UI & explanation language). For example, a Bengali-speaking user can set
 * [AppLanguage.BENGALI] + [LearningLanguage.HINDI] to learn Hindi with Bengali explanations.
 */
enum class LearningLanguage(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String,
    val aiLanguageName: String,
    val speechLocaleTag: String,
    val flagEmoji: String
) {
    ENGLISH(
        code = "en",
        nativeLabel = "English",
        englishLabel = "English",
        aiLanguageName = "English",
        speechLocaleTag = "en-US",
        flagEmoji = "🇬🇧"
    ),
    HINDI(
        code = "hi",
        nativeLabel = "हिन्दी",
        englishLabel = "Hindi",
        aiLanguageName = "Hindi",
        speechLocaleTag = "hi-IN",
        flagEmoji = "🇮🇳"
    ),
    BENGALI(
        code = "bn",
        nativeLabel = "বাংলা",
        englishLabel = "Bengali",
        aiLanguageName = "Bengali",
        speechLocaleTag = "bn-IN",
        flagEmoji = "🇧🇩"
    );

    companion object {
        fun fromCode(raw: String?): LearningLanguage {
            val normalized = raw.orEmpty().trim().lowercase(Locale.ROOT)
            return when {
                normalized.startsWith("hi") || normalized == "hindi" -> HINDI
                normalized.startsWith("bn") || normalized == "bengali" || normalized == "bangla" -> BENGALI
                else -> ENGLISH
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearningLanguageSelectorCard(
    selectedLearningLanguage: LearningLanguage,
    onSelectLearningLanguage: (LearningLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    ClayCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        shadowElevation = 9.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Translate,
                    contentDescription = null,
                    tint = Teal500
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(R.string.learning_language_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.learning_language_section_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LearningLanguage.entries.forEach { lang ->
                    ClayChip(
                        label = "${lang.flagEmoji} ${lang.nativeLabel}",
                        selected = selectedLearningLanguage == lang,
                        onClick = { onSelectLearningLanguage(lang) },
                        modifier = Modifier.testTag("learning_lang_option_${lang.code}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactLearningLanguageRow(
    selectedLearningLanguage: LearningLanguage,
    onSelectLearningLanguage: (LearningLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LearningLanguage.entries.forEach { lang ->
            ClayChip(
                label = "${lang.flagEmoji} ${lang.nativeLabel}",
                selected = selectedLearningLanguage == lang,
                onClick = { onSelectLearningLanguage(lang) },
                modifier = Modifier.testTag("compact_learning_lang_${lang.code}")
            )
        }
    }
}

