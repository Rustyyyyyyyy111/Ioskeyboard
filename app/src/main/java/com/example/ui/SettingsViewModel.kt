package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KeyboardApplication
import com.example.data.db.ClipboardEntry
import com.example.data.db.QuickTextSnippet
import com.example.data.prefs.ClipboardExpiration
import com.example.data.prefs.KeyboardPreferences
import com.example.data.prefs.LivePreviewMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ToolbarTool
import com.example.data.prefs.VietnameseMethod
import com.example.ime.IosInputMethodService
import com.example.ime.feedback.FeedbackController
import com.example.translation.LiveTranslationResult
import com.example.translation.TranslationLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ImeRegistrationStatus(
    val isEnabled: Boolean = false,
    val isDefault: Boolean = false
)

data class TranslationPreviewState(
    val isModelReady: Boolean = false,
    val isDownloading: Boolean = false,
    val isTranslating: Boolean = false,
    val outputText: String = "",
    val errorMessage: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KeyboardApplication
    private val prefsRepo = app.preferencesRepository
    private val dataRepo = app.dataRepository
    val translationManager = app.translationManager
    private val feedbackController = FeedbackController(application)

    val preferences: StateFlow<KeyboardPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), KeyboardPreferences())

    val clipboardEntries: StateFlow<List<ClipboardEntry>> = dataRepo.clipboardEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val quickTextSnippets: StateFlow<List<QuickTextSnippet>> = dataRepo.quickTextSnippets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val learnedWordCount: StateFlow<Int> = MutableStateFlow(0).also { flow ->
        viewModelScope.launch {
            dataRepo.learnedWords.collect { flow.value = it.size }
        }
    }

    private val _imeStatus = MutableStateFlow(ImeRegistrationStatus())
    val imeStatus: StateFlow<ImeRegistrationStatus> = _imeStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _translationPreview = MutableStateFlow(TranslationPreviewState())
    val translationPreview: StateFlow<TranslationPreviewState> = _translationPreview.asStateFlow()

    val supportedSourceLanguages: List<TranslationLanguage> = translationManager.supportedSourceLanguages
    val supportedTargetLanguages: List<TranslationLanguage> = translationManager.supportedTargetLanguages

    init {
        refreshImeStatus()
        viewModelScope.launch {
            preferences.collectLatest { prefs ->
                val ready = translationManager.isLanguagePairReady(
                    prefs.translationSourceLang,
                    prefs.translationTargetLang
                )
                _translationPreview.value = _translationPreview.value.copy(isModelReady = ready)
            }
        }
    }

    fun refreshImeStatus() {
        val ctx = getApplication<Application>()
        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val targetComponent = ComponentName(ctx, IosInputMethodService::class.java)
        val enabled = imm?.enabledInputMethodList.orEmpty().any {
            it.component == targetComponent || it.packageName == ctx.packageName
        }
        val defaultIme = runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull().orEmpty()
        val isDefault = defaultIme == targetComponent.flattenToShortString() ||
            defaultIme == targetComponent.flattenToString() ||
            defaultIme.startsWith("${ctx.packageName}/")
        _imeStatus.value = ImeRegistrationStatus(isEnabled = enabled, isDefault = isDefault)
    }

    fun downloadSelectedTranslationModel() {
        val prefs = preferences.value
        viewModelScope.launch {
            _translationPreview.value = _translationPreview.value.copy(
                isDownloading = true,
                errorMessage = null
            )
            val result = translationManager.downloadLanguagePairIfNeeded(
                prefs.translationSourceLang,
                prefs.translationTargetLang
            )
            val ready = translationManager.isLanguagePairReady(
                prefs.translationSourceLang,
                prefs.translationTargetLang
            )
            _translationPreview.value = _translationPreview.value.copy(
                isDownloading = false,
                isModelReady = ready,
                errorMessage = if (result.isFailure) {
                    "Chưa tải được gói ngôn ngữ ngoại tuyến. Kiểm tra mạng và thử lại."
                } else {
                    null
                }
            )
            if (result.isSuccess) {
                _statusMessage.value = "Gói ngôn ngữ ngoại tuyến đã sẵn sàng"
            }
        }
    }

    fun runLiveTranslationPreview(sampleText: String) {
        val prefs = preferences.value
        viewModelScope.launch {
            _translationPreview.value = _translationPreview.value.copy(
                isTranslating = true,
                errorMessage = null
            )
            when (val res = translationManager.translate(
                text = sampleText,
                sourceCode = prefs.translationSourceLang,
                targetCode = prefs.translationTargetLang
            )) {
                is LiveTranslationResult.Success -> {
                    val ready = translationManager.isLanguagePairReady(
                        prefs.translationSourceLang,
                        prefs.translationTargetLang
                    )
                    _translationPreview.value = _translationPreview.value.copy(
                        isTranslating = false,
                        isModelReady = ready,
                        outputText = res.translatedText,
                        errorMessage = null
                    )
                }
                is LiveTranslationResult.Error -> {
                    _translationPreview.value = _translationPreview.value.copy(
                        isTranslating = false,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun swapTranslationLanguages() {
        val prefs = preferences.value
        val (nextSource, nextTarget) = translationManager.swapPair(
            prefs.translationSourceLang,
            prefs.translationTargetLang
        )
        setTranslationLanguages(nextSource, nextTarget)
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setKeyboardHeightScale(scale: Float) = viewModelScope.launch { prefsRepo.setKeyboardHeightScale(scale) }
    fun setKeySizeScale(scale: Float) = viewModelScope.launch { prefsRepo.setKeySizeScale(scale) }
    fun setKeySpacingDp(dp: Float) = viewModelScope.launch { prefsRepo.setKeySpacingDp(dp) }
    fun setKeyCornerRadiusDp(dp: Float) = viewModelScope.launch { prefsRepo.setKeyCornerRadiusDp(dp) }
    fun setShowToolbar(show: Boolean) = viewModelScope.launch { prefsRepo.setShowToolbar(show) }
    fun setShowNumberRow(show: Boolean) = viewModelScope.launch { prefsRepo.setShowNumberRow(show) }
    fun setShowKeyHints(show: Boolean) = viewModelScope.launch { prefsRepo.setShowKeyHints(show) }
    fun setEnableKeyFlicks(enabled: Boolean) = viewModelScope.launch { prefsRepo.setEnableKeyFlicks(enabled) }
    fun setFloatingMode(enabled: Boolean) = viewModelScope.launch { prefsRepo.setFloatingMode(enabled) }

    fun attachToolbarTool(tool: ToolbarTool) = viewModelScope.launch {
        prefsRepo.attachToolbarTool(tool)
    }

    fun removeToolbarTool(tool: ToolbarTool) = viewModelScope.launch {
        prefsRepo.removeToolbarTool(tool)
    }

    fun moveToolbarTool(tool: ToolbarTool, delta: Int) = viewModelScope.launch {
        prefsRepo.moveToolbarTool(tool, delta)
    }

    fun resetToolbarTools() = viewModelScope.launch {
        prefsRepo.resetToolbarTools()
        _statusMessage.value = "Đã đặt lại thanh công cụ mặc định"
    }

    fun setVietnameseMethod(method: VietnameseMethod) = viewModelScope.launch { prefsRepo.setVietnameseMethod(method) }
    fun setModernTonePlacement(modern: Boolean) = viewModelScope.launch { prefsRepo.setModernTonePlacement(modern) }
    fun setAutoCapitalization(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoCapitalization(enabled) }
    fun setEnableCapsLock(enabled: Boolean) = viewModelScope.launch { prefsRepo.setEnableCapsLock(enabled) }
    fun setAutoCorrection(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoCorrection(enabled) }
    fun setSpellCheckEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSpellCheckEnabled(enabled) }
    fun setPredictiveText(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPredictiveText(enabled) }
    fun setMathResultsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setMathResultsEnabled(enabled) }
    fun setSmartPunctuationEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSmartPunctuationEnabled(enabled) }
    fun setSwipeTyping(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSwipeTyping(enabled) }
    fun setDeleteSwipeWordEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDeleteSwipeWordEnabled(enabled) }
    fun setDoubleSpacePeriod(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDoubleSpacePeriod(enabled) }
    fun setVoiceInputEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setVoiceInputEnabled(enabled) }
    fun setDirectTranslateEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDirectTranslateEnabled(enabled) }

    fun setHapticEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHapticEnabled(enabled) }
    fun setHapticIntensity(value: Float) = viewModelScope.launch { prefsRepo.setHapticIntensity(value) }
    fun setSoundEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSoundEnabled(enabled) }
    fun setSoundVolume(value: Float) = viewModelScope.launch { prefsRepo.setSoundVolume(value) }
    fun testFeedback() {
        feedbackController.performKeyFeedback(preferences.value, isSpecialKey = false)
    }

    fun setClipboardHistoryEnabled(enabled: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        prefsRepo.setClipboardHistoryEnabled(enabled)
        if (!enabled) {
            dataRepo.clearAllClipboard()
            _statusMessage.value = "Đã tắt và xóa toàn bộ lịch sử bảng nhớ tạm"
        }
    }

    fun setClipboardExpiration(expiration: ClipboardExpiration) = viewModelScope.launch {
        prefsRepo.setClipboardExpiration(expiration)
    }

    fun toggleClipboardPin(entry: ClipboardEntry) = viewModelScope.launch(Dispatchers.IO) {
        dataRepo.togglePin(entry, preferences.value.clipboardExpiration)
    }

    fun deleteClipboardEntry(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        dataRepo.deleteClipboardEntry(id)
    }

    fun clearClipboardHistory() = viewModelScope.launch(Dispatchers.IO) {
        dataRepo.clearAllClipboard()
        _statusMessage.value = "Đã xóa toàn bộ lịch sử bảng nhớ tạm"
    }

    fun saveQuickText(id: Long, title: String, content: String, category: String) =
        viewModelScope.launch(Dispatchers.IO) {
            dataRepo.addOrUpdateQuickText(
                QuickTextSnippet(
                    id = id,
                    title = title,
                    content = content,
                    category = category
                )
            )
            _statusMessage.value = "Đã lưu mẫu nhập nhanh"
        }

    fun deleteQuickText(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        dataRepo.deleteQuickText(id)
    }

    fun setPersonalizedLearningEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setPersonalizedLearningEnabled(enabled)
    }

    fun resetLearnedWords() = viewModelScope.launch(Dispatchers.IO) {
        dataRepo.clearLearnedWords()
        _statusMessage.value = "Đã đặt lại từ điển cá nhân"
    }

    fun setTranslationLanguages(source: String, target: String) = viewModelScope.launch {
        prefsRepo.setTranslationLanguages(source, target)
    }

    fun setLivePreviewMode(mode: LivePreviewMode) = viewModelScope.launch {
        prefsRepo.setLivePreviewMode(mode)
    }

    override fun onCleared() {
        feedbackController.release()
        super.onCleared()
    }
}
