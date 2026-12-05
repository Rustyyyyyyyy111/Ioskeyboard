package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.keyboardDataStore: DataStore<Preferences> by preferencesDataStore(name = "ios_keyboard_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    LIQUID
}

enum class OneHandedMode {
    OFF,
    RIGHT,
    LEFT
}

enum class VietnameseMethod {
    TELEX,
    VNI,
    OFF
}

enum class ClipboardExpiration(val label: String, val durationMs: Long?) {
    ONE_HOUR("1 giờ", 60L * 60L * 1000L),
    ONE_DAY("24 giờ", 24L * 60L * 60L * 1000L),
    SEVEN_DAYS("7 ngày", 7L * 24L * 60L * 60L * 1000L),
    THIRTY_DAYS("30 ngày", 30L * 24L * 60L * 60L * 1000L),
    NEVER("Không bao giờ", null)
}

enum class LivePreviewMode {
    AUTO_LANDSCAPE,
    ALWAYS,
    OFF
}

data class KeyboardPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val keyboardHeightScale: Float = 1.0f,
    val keySizeScale: Float = 1.0f,
    val keySpacingDp: Float = 4.5f,
    val keyCornerRadiusDp: Float = 11.0f,
    val showToolbar: Boolean = true,
    val showNumberRow: Boolean = true,
    val showKeyHints: Boolean = true,
    val enableKeyFlicks: Boolean = true,
    val oneHandedMode: OneHandedMode = OneHandedMode.OFF,
    val floatingMode: Boolean = false,
    val floatingOffsetX: Float = 0f,
    val floatingOffsetY: Float = 0f,
    val vietnameseMethod: VietnameseMethod = VietnameseMethod.TELEX,
    val autoCapitalization: Boolean = true,
    val autoCorrection: Boolean = true,
    val predictiveText: Boolean = true,
    val mathResultsEnabled: Boolean = true,
    val spellCheckEnabled: Boolean = true,
    val enableCapsLock: Boolean = true,
    val smartPunctuationEnabled: Boolean = true,
    val swipeTyping: Boolean = true,
    val deleteSwipeWordEnabled: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val modernTonePlacement: Boolean = true,
    val voiceInputEnabled: Boolean = true,
    val directTranslateEnabled: Boolean = true,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: Float = 0.55f,
    val soundEnabled: Boolean = false,
    val soundVolume: Float = 0.5f,
    val clipboardHistoryEnabled: Boolean = true,
    val clipboardExpiration: ClipboardExpiration = ClipboardExpiration.SEVEN_DAYS,
    val personalizedLearningEnabled: Boolean = true,
    val translationSourceLang: String = "vi",
    val translationTargetLang: String = "en",
    val livePreviewMode: LivePreviewMode = LivePreviewMode.AUTO_LANDSCAPE
)

class PreferencesRepository(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HEIGHT_SCALE = floatPreferencesKey("height_scale")
        val KEY_SIZE_SCALE = floatPreferencesKey("key_size_scale")
        val KEY_SPACING_DP = floatPreferencesKey("key_spacing_dp")
        val KEY_CORNER_RADIUS_DP = floatPreferencesKey("key_corner_radius_dp")
        val SHOW_TOOLBAR = booleanPreferencesKey("show_toolbar")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val SHOW_KEY_HINTS = booleanPreferencesKey("show_key_hints")
        val ENABLE_KEY_FLICKS = booleanPreferencesKey("enable_key_flicks")
        val ONE_HANDED_MODE = stringPreferencesKey("one_handed_mode")
        val FLOATING_MODE = booleanPreferencesKey("floating_mode")
        val FLOATING_OFFSET_X = floatPreferencesKey("floating_offset_x")
        val FLOATING_OFFSET_Y = floatPreferencesKey("floating_offset_y")
        val VIETNAMESE_METHOD = stringPreferencesKey("vietnamese_method")
        val AUTO_CAPITALIZATION = booleanPreferencesKey("auto_capitalization")
        val AUTO_CORRECTION = booleanPreferencesKey("auto_correction")
        val PREDICTIVE_TEXT = booleanPreferencesKey("predictive_text")
        val MATH_RESULTS = booleanPreferencesKey("math_results_enabled")
        val SPELL_CHECK = booleanPreferencesKey("spell_check_enabled")
        val ENABLE_CAPS_LOCK = booleanPreferencesKey("enable_caps_lock")
        val SMART_PUNCTUATION = booleanPreferencesKey("smart_punctuation_enabled")
        val SWIPE_TYPING = booleanPreferencesKey("swipe_typing")
        val DELETE_SWIPE_WORD = booleanPreferencesKey("delete_swipe_word_enabled")
        val DOUBLE_SPACE_PERIOD = booleanPreferencesKey("double_space_period")
        val MODERN_TONE_PLACEMENT = booleanPreferencesKey("modern_tone_placement")
        val VOICE_INPUT = booleanPreferencesKey("voice_input_enabled")
        val DIRECT_TRANSLATE = booleanPreferencesKey("direct_translate_enabled")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val HAPTIC_INTENSITY = floatPreferencesKey("haptic_intensity")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val CLIPBOARD_HISTORY = booleanPreferencesKey("clipboard_history")
        val CLIPBOARD_EXPIRATION = stringPreferencesKey("clipboard_expiration")
        val PERSONALIZED_LEARNING = booleanPreferencesKey("personalized_learning")
        val TRANSLATION_SOURCE = stringPreferencesKey("translation_source")
        val TRANSLATION_TARGET = stringPreferencesKey("translation_target")
        val LIVE_PREVIEW_MODE = stringPreferencesKey("live_preview_mode")
    }

    val preferencesFlow: Flow<KeyboardPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val rawTheme = prefs[Keys.THEME_MODE]
            val resolvedTheme = when (rawTheme) {
                "DARK" -> ThemeMode.DARK
                "LIGHT" -> ThemeMode.LIGHT
                "LIQUID" -> ThemeMode.LIQUID
                "SYSTEM" -> ThemeMode.SYSTEM
                else -> ThemeMode.SYSTEM
            }
            val oneHanded = prefs[Keys.ONE_HANDED_MODE]?.let {
                runCatching { OneHandedMode.valueOf(it) }.getOrNull()
            } ?: OneHandedMode.OFF

            KeyboardPreferences(
                themeMode = resolvedTheme,
                keyboardHeightScale = (prefs[Keys.HEIGHT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
                keySizeScale = (prefs[Keys.KEY_SIZE_SCALE] ?: 1.0f).coerceIn(0.90f, 1.12f),
                keySpacingDp = (prefs[Keys.KEY_SPACING_DP] ?: 4.5f).coerceIn(2.0f, 8.0f),
                keyCornerRadiusDp = (prefs[Keys.KEY_CORNER_RADIUS_DP] ?: 11.0f).coerceIn(4.0f, 14.0f),
                showToolbar = prefs[Keys.SHOW_TOOLBAR] ?: true,
                showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: true,
                showKeyHints = prefs[Keys.SHOW_KEY_HINTS] ?: true,
                enableKeyFlicks = prefs[Keys.ENABLE_KEY_FLICKS] ?: true,
                oneHandedMode = oneHanded,
                floatingMode = prefs[Keys.FLOATING_MODE] ?: false,
                floatingOffsetX = (prefs[Keys.FLOATING_OFFSET_X] ?: 0f).coerceIn(-120f, 120f),
                floatingOffsetY = (prefs[Keys.FLOATING_OFFSET_Y] ?: 0f).coerceIn(-160f, 160f),
                vietnameseMethod = prefs[Keys.VIETNAMESE_METHOD]?.let {
                    runCatching { VietnameseMethod.valueOf(it) }.getOrNull()
                } ?: VietnameseMethod.TELEX,
                autoCapitalization = prefs[Keys.AUTO_CAPITALIZATION] ?: true,
                autoCorrection = prefs[Keys.AUTO_CORRECTION] ?: true,
                predictiveText = prefs[Keys.PREDICTIVE_TEXT] ?: true,
                mathResultsEnabled = prefs[Keys.MATH_RESULTS] ?: true,
                spellCheckEnabled = prefs[Keys.SPELL_CHECK] ?: true,
                enableCapsLock = prefs[Keys.ENABLE_CAPS_LOCK] ?: true,
                smartPunctuationEnabled = prefs[Keys.SMART_PUNCTUATION] ?: true,
                swipeTyping = prefs[Keys.SWIPE_TYPING] ?: true,
                deleteSwipeWordEnabled = prefs[Keys.DELETE_SWIPE_WORD] ?: true,
                doubleSpacePeriod = prefs[Keys.DOUBLE_SPACE_PERIOD] ?: true,
                modernTonePlacement = prefs[Keys.MODERN_TONE_PLACEMENT] ?: true,
                voiceInputEnabled = prefs[Keys.VOICE_INPUT] ?: true,
                directTranslateEnabled = prefs[Keys.DIRECT_TRANSLATE] ?: true,
                hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                hapticIntensity = (prefs[Keys.HAPTIC_INTENSITY] ?: 0.55f).coerceIn(0.1f, 1.0f),
                soundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
                soundVolume = (prefs[Keys.SOUND_VOLUME] ?: 0.5f).coerceIn(0.05f, 1.0f),
                clipboardHistoryEnabled = prefs[Keys.CLIPBOARD_HISTORY] ?: true,
                clipboardExpiration = prefs[Keys.CLIPBOARD_EXPIRATION]?.let {
                    runCatching { ClipboardExpiration.valueOf(it) }.getOrNull()
                } ?: ClipboardExpiration.SEVEN_DAYS,
                personalizedLearningEnabled = prefs[Keys.PERSONALIZED_LEARNING] ?: true,
                translationSourceLang = prefs[Keys.TRANSLATION_SOURCE] ?: "vi",
                translationTargetLang = prefs[Keys.TRANSLATION_TARGET] ?: "en",
                livePreviewMode = prefs[Keys.LIVE_PREVIEW_MODE]?.let {
                    runCatching { LivePreviewMode.valueOf(it) }.getOrNull()
                } ?: LivePreviewMode.AUTO_LANDSCAPE
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setKeyboardHeightScale(scale: Float) {
        dataStore.edit { it[Keys.HEIGHT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    }

    suspend fun setKeySizeScale(scale: Float) {
        dataStore.edit { it[Keys.KEY_SIZE_SCALE] = scale.coerceIn(0.90f, 1.12f) }
    }

    suspend fun setKeySpacingDp(dp: Float) {
        dataStore.edit { it[Keys.KEY_SPACING_DP] = dp.coerceIn(2.0f, 8.0f) }
    }

    suspend fun setKeyCornerRadiusDp(dp: Float) {
        dataStore.edit { it[Keys.KEY_CORNER_RADIUS_DP] = dp.coerceIn(4.0f, 14.0f) }
    }

    suspend fun setShowToolbar(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_TOOLBAR] = show }
    }

    suspend fun setShowNumberRow(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_NUMBER_ROW] = show }
    }

    suspend fun setShowKeyHints(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_KEY_HINTS] = show }
    }

    suspend fun setEnableKeyFlicks(enabled: Boolean) {
        dataStore.edit { it[Keys.ENABLE_KEY_FLICKS] = enabled }
    }

    suspend fun setOneHandedMode(mode: OneHandedMode) {
        dataStore.edit {
            it[Keys.ONE_HANDED_MODE] = mode.name
            if (mode != OneHandedMode.OFF) {
                it[Keys.FLOATING_MODE] = false
            }
        }
    }

    suspend fun setFloatingMode(enabled: Boolean) {
        dataStore.edit {
            it[Keys.FLOATING_MODE] = enabled
            if (enabled) {
                it[Keys.ONE_HANDED_MODE] = OneHandedMode.OFF.name
            }
        }
    }

    suspend fun setFloatingOffsets(dxDp: Float, dyDp: Float) {
        dataStore.edit {
            it[Keys.FLOATING_OFFSET_X] = dxDp.coerceIn(-120f, 120f)
            it[Keys.FLOATING_OFFSET_Y] = dyDp.coerceIn(-160f, 160f)
        }
    }

    suspend fun setVietnameseMethod(method: VietnameseMethod) {
        dataStore.edit { it[Keys.VIETNAMESE_METHOD] = method.name }
    }

    suspend fun setAutoCapitalization(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CAPITALIZATION] = enabled }
    }

    suspend fun setAutoCorrection(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CORRECTION] = enabled }
    }

    suspend fun setPredictiveText(enabled: Boolean) {
        dataStore.edit { it[Keys.PREDICTIVE_TEXT] = enabled }
    }

    suspend fun setMathResultsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.MATH_RESULTS] = enabled }
    }

    suspend fun setSpellCheckEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SPELL_CHECK] = enabled }
    }

    suspend fun setEnableCapsLock(enabled: Boolean) {
        dataStore.edit { it[Keys.ENABLE_CAPS_LOCK] = enabled }
    }

    suspend fun setSmartPunctuationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SMART_PUNCTUATION] = enabled }
    }

    suspend fun setSwipeTyping(enabled: Boolean) {
        dataStore.edit { it[Keys.SWIPE_TYPING] = enabled }
    }

    suspend fun setDeleteSwipeWordEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DELETE_SWIPE_WORD] = enabled }
    }

    suspend fun setDoubleSpacePeriod(enabled: Boolean) {
        dataStore.edit { it[Keys.DOUBLE_SPACE_PERIOD] = enabled }
    }

    suspend fun setModernTonePlacement(modern: Boolean) {
        dataStore.edit { it[Keys.MODERN_TONE_PLACEMENT] = modern }
    }

    suspend fun setVoiceInputEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.VOICE_INPUT] = enabled }
    }

    suspend fun setDirectTranslateEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DIRECT_TRANSLATE] = enabled }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setHapticIntensity(intensity: Float) {
        dataStore.edit { it[Keys.HAPTIC_INTENSITY] = intensity.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setSoundVolume(volume: Float) {
        dataStore.edit { it[Keys.SOUND_VOLUME] = volume.coerceIn(0.05f, 1.0f) }
    }

    suspend fun setClipboardHistoryEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.CLIPBOARD_HISTORY] = enabled }
    }

    suspend fun setClipboardExpiration(expiration: ClipboardExpiration) {
        dataStore.edit { it[Keys.CLIPBOARD_EXPIRATION] = expiration.name }
    }

    suspend fun setPersonalizedLearningEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PERSONALIZED_LEARNING] = enabled }
    }

    suspend fun setTranslationLanguages(source: String, target: String) {
        dataStore.edit {
            it[Keys.TRANSLATION_SOURCE] = source
            it[Keys.TRANSLATION_TARGET] = target
        }
    }

    suspend fun setLivePreviewMode(mode: LivePreviewMode) {
        dataStore.edit { it[Keys.LIVE_PREVIEW_MODE] = mode.name }
    }
}
