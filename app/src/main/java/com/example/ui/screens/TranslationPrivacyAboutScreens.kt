package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.prefs.KeyboardPreferences
import com.example.ui.SettingsViewModel
import com.example.ui.theme.IosGreen

@Composable
fun TranslationScreen(
    preferences: KeyboardPreferences,
    viewModel: SettingsViewModel
) {
    var sourceExpanded by remember { mutableStateOf(false) }
    var targetExpanded by remember { mutableStateOf(false) }
    var sampleText by remember { mutableStateOf("Xin chào, rất vui được gặp bạn!") }
    val previewState by viewModel.translationPreview.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            SettingsCard(title = "Cặp ngôn ngữ dịch trực tiếp (ML Kit)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Ngôn ngữ nguồn",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { sourceExpanded = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("translate_source_lang_button")
                        ) {
                            Text(viewModel.translationManager.displayNameFor(preferences.translationSourceLang))
                        }
                        DropdownMenu(expanded = sourceExpanded, onDismissRequest = { sourceExpanded = false }) {
                            viewModel.supportedSourceLanguages.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang.displayName) },
                                    onClick = {
                                        viewModel.setTranslationLanguages(lang.code, preferences.translationTargetLang)
                                        sourceExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = viewModel::swapTranslationLanguages,
                        modifier = Modifier.testTag("translate_swap_lang_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "Đảo cặp ngôn ngữ"
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Ngôn ngữ đích",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { targetExpanded = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("translate_target_lang_button")
                        ) {
                            Text(viewModel.translationManager.displayNameFor(preferences.translationTargetLang))
                        }
                        DropdownMenu(expanded = targetExpanded, onDismissRequest = { targetExpanded = false }) {
                            viewModel.supportedTargetLanguages.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang.displayName) },
                                    onClick = {
                                        viewModel.setTranslationLanguages(preferences.translationSourceLang, lang.code)
                                        targetExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsCard(title = "Dịch trực tiếp trên thiết bị (Ngoại tuyến)") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (previewState.isModelReady) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = if (previewState.isModelReady) IosGreen else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (previewState.isModelReady) {
                            "Gói ngôn ngữ ngoại tuyến đã sẵn sàng — thanh Dịch trên bàn phím hoạt động ngay không cần mạng."
                        } else {
                            "Gói ngôn ngữ sẽ tự động tải về (~30 MB) trong lần dịch đầu tiên, hoặc bạn có thể tải trước tại đây."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!previewState.isModelReady) {
                    OutlinedButton(
                        onClick = viewModel::downloadSelectedTranslationModel,
                        enabled = !previewState.isDownloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_translate_model_button")
                    ) {
                        if (previewState.isDownloading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang tải gói ngôn ngữ…")
                        } else {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Tải trước gói ngôn ngữ ngoại tuyến")
                        }
                    }
                }

                OutlinedTextField(
                    value = sampleText,
                    onValueChange = { sampleText = it },
                    label = { Text("Văn bản thử dịch trực tiếp") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("translate_preview_input"),
                    minLines = 2
                )

                Button(
                    onClick = { viewModel.runLiveTranslationPreview(sampleText) },
                    enabled = !previewState.isTranslating && sampleText.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_live_translate_button")
                ) {
                    if (previewState.isTranslating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang dịch…")
                    } else {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Thử dịch trên thiết bị")
                    }
                }

                previewState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (previewState.outputText.isNotBlank()) {
                    Text(
                        text = "Kết quả: ${previewState.outputText}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Quyền riêng tư khi dịch") {
                Text(
                    "Văn bản được dịch trực tiếp trên thiết bị thông qua Google ML Kit On-Device Translation và đồng bộ ngay vào ô nhập mà không chuyển hướng sang ứng dụng khác. Kết nối mạng chỉ dùng để tải gói mô hình ngôn ngữ ngoại tuyến lần đầu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PrivacyScreen(
    preferences: KeyboardPreferences,
    learnedWordCount: Int,
    viewModel: SettingsViewModel
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            SettingsCard(title = "Học từ cá nhân hóa") {
                SwitchRow(
                    title = "Học từ đã gõ cục bộ trên máy",
                    subtitle = "Lưu tần suất từ cục bộ trong Room để cải thiện gợi ý ($learnedWordCount từ đã lưu)",
                    checked = preferences.personalizedLearningEnabled,
                    testTag = "switch_personalized_learning",
                    onCheckedChange = viewModel::setPersonalizedLearningEnabled
                )
                OutlinedButton(
                    onClick = viewModel::resetLearnedWords,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("reset_learned_words_button")
                ) {
                    Text("Đặt lại từ điển đã học")
                }
            }
        }

        item {
            SettingsCard(title = "Quyền riêng tư bảng nhớ tạm") {
                Text(
                    "Nội dung bảng nhớ tạm chỉ được ghi nhận khi bạn mở bàn phím ở các ô nhập liệu thông thường (do giới hạn bảo mật của Android đối với ứng dụng nền), được lưu hoàn toàn trong Room trên thiết bị và tự động xóa theo thời hạn bạn chọn.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = viewModel::clearClipboardHistory,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("privacy_clear_clipboard_button")
                ) {
                    Text("Xóa toàn bộ bảng nhớ tạm")
                }
            }
        }

        item {
            SettingsCard(title = "Bảo vệ ô mật khẩu & trường nhạy cảm") {
                Text(
                    "Khi ứng dụng đánh dấu ô nhập là mật khẩu, mật khẩu web, mật khẩu số hoặc gắn cờ IME_FLAG_NO_PERSONALIZED_LEARNING:\n" +
                        "• Tạm dừng gợi ý từ, kiểm tra chính tả, kết quả toán học và tự động sửa lỗi.\n" +
                        "• Tắt vuốt chữ và tắt học từ cá nhân hóa.\n" +
                        "• Chặn ghi nhận và hiển thị bảng nhớ tạm.\n" +
                        "• Quyền Micro (RECORD_AUDIO) chỉ được dùng khi bạn nhấn nút Giọng nói và không ghi âm nền hoặc lưu tệp âm thanh.\n" +
                        "• Không bao giờ ghi log, sao lưu đám mây hay truyền nội dung gõ ra ngoài.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AboutScreen() {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            SettingsCard(title = "IOS Keyboard") {
                Text("Phiên bản ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleMedium)
                Text("Mã gói: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    "Phiên bản Android tối thiểu: Android 8.0 (API 26). Xây dựng bằng Kotlin, Canvas IME, Jetpack Compose Material 3, Room, DataStore và ML Kit On-Device Translation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SettingsCard(title = "Kiến trúc & Quyền riêng tư") {
                Text(
                    "• Bộ gõ Telex/VNI thuần Kotlin mô phỏng quy tắc âm tiết và chuẩn hóa NFC theo OpenKey.\n" +
                        "• Xử lý gõ phím và dịch trực tiếp trên thiết bị (ML Kit); quyền INTERNET chỉ dùng để tải gói mô hình ngôn ngữ ngoại tuyến theo yêu cầu, không analytics và không quảng cáo.\n" +
                        "• Đã tắt sao lưu đám mây (android:allowBackup=false) để bảo vệ bảng nhớ tạm và từ vựng cá nhân.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SettingsCard(title = "Giấy phép mã nguồn mở & Tham khảo") {
                val libs = listOf(
                    "AndroidX Core, Lifecycle, Activity & Navigation Compose — Giấy phép Apache 2.0",
                    "Jetpack Compose & Material Design 3 — Giấy phép Apache 2.0",
                    "AndroidX Room & DataStore Preferences — Giấy phép Apache 2.0",
                    "Kotlin Coroutines — Giấy phép Apache 2.0",
                    "OpenKey (tuyenvm/OpenKey) — Tham khảo quy tắc ghép âm & bỏ dấu tiếng Việt",
                    "Phông chữ Plus Jakarta Sans & JetBrains Mono — Giấy phép SIL OFL 1.1"
                )
                libs.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
