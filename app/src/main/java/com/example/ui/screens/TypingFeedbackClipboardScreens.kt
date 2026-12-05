package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.ClipboardEntry
import com.example.data.db.QuickTextSnippet
import com.example.data.prefs.ClipboardExpiration
import com.example.data.prefs.KeyboardPreferences
import com.example.data.prefs.VietnameseMethod
import com.example.ui.SettingsViewModel
import kotlin.math.roundToInt

@Composable
fun TypingScreen(
    preferences: KeyboardPreferences,
    viewModel: SettingsViewModel,
    hasMicPermission: Boolean = false,
    onRequestMicPermission: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            SettingsCard(title = "Kiểu gõ tiếng Việt") {
                val options = listOf(
                    Triple(VietnameseMethod.TELEX, "Telex (Khuyên dùng)", "aa → â, aw → ă, dd → đ, s/f/r/x/j bỏ dấu kể cả sau phụ âm cuối"),
                    Triple(VietnameseMethod.VNI, "VNI", "6 → â/ê/ô, 7 → ơ/ư, 8 → ă, 9 → đ, 1–5 bỏ dấu"),
                    Triple(VietnameseMethod.OFF, "Tắt (Tiếng Anh / Nguyên bản)", "Nhập ký tự ASCII trực tiếp, không biến đổi dấu tiếng Việt")
                )
                options.forEach { (method, title, desc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { viewModel.setVietnameseMethod(method) }
                            .padding(vertical = 4.dp)
                            .testTag("vietnamese_method_${method.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = preferences.vietnameseMethod == method,
                            onClick = { viewModel.setVietnameseMethod(method) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                SwitchRow(
                    title = "Đặt dấu kiểu mới",
                    subtitle = "Bật: hoà, thuỷ (kiểu mới) • Tắt: hòa, thủy (kiểu cũ)",
                    checked = preferences.modernTonePlacement,
                    testTag = "switch_modern_tone",
                    onCheckedChange = viewModel::setModernTonePlacement
                )
            }
        }

        item {
            SettingsCard(title = "Hỗ trợ gõ & Chính tả") {
                SwitchRow(
                    title = "Tự động viết hoa",
                    subtitle = "Viết hoa chữ cái đầu câu mới",
                    checked = preferences.autoCapitalization,
                    testTag = "switch_auto_cap",
                    onCheckedChange = viewModel::setAutoCapitalization
                )
                SwitchRow(
                    title = "Bật Caps Lock",
                    subtitle = "Nhấn đúp phím Shift để khóa chữ in hoa liên tục",
                    checked = preferences.enableCapsLock,
                    testTag = "switch_caps_lock",
                    onCheckedChange = viewModel::setEnableCapsLock
                )
                SwitchRow(
                    title = "Tự động sửa lỗi",
                    subtitle = "Sửa lỗi gõ phổ biến một cách thận trọng khi bấm Dấu cách",
                    checked = preferences.autoCorrection,
                    testTag = "switch_auto_correct",
                    onCheckedChange = viewModel::setAutoCorrection
                )
                SwitchRow(
                    title = "Kiểm tra chính tả",
                    subtitle = "Gợi ý sửa từ nghi sai chính tả ở đầu thanh gợi ý",
                    checked = preferences.spellCheckEnabled,
                    testTag = "switch_spell_check",
                    onCheckedChange = viewModel::setSpellCheckEnabled
                )
                SwitchRow(
                    title = "Gợi ý từ tiếp theo",
                    subtitle = "Hiển thị tối đa 3 từ gợi ý từ từ điển cục bộ",
                    checked = preferences.predictiveText,
                    testTag = "switch_predictive",
                    onCheckedChange = viewModel::setPredictiveText
                )
                SwitchRow(
                    title = "Hiển thị kết quả toán học",
                    subtitle = "Tự tính biểu thức (ví dụ 25*4) ngay trên thanh gợi ý",
                    checked = preferences.mathResultsEnabled,
                    testTag = "switch_math_results",
                    onCheckedChange = viewModel::setMathResultsEnabled
                )
                SwitchRow(
                    title = "Dấu câu thông minh",
                    subtitle = "Tự bỏ khoảng trắng dư trước dấu câu và đổi -- thành —",
                    checked = preferences.smartPunctuationEnabled,
                    testTag = "switch_smart_punctuation",
                    onCheckedChange = viewModel::setSmartPunctuationEnabled
                )
                SwitchRow(
                    title = "Phím tắt \".\" (Nhấn đúp phím cách)",
                    subtitle = "Chạm 2 lần phím cách để thêm dấu chấm và khoảng trắng",
                    checked = preferences.doubleSpacePeriod,
                    testTag = "switch_double_space",
                    onCheckedChange = viewModel::setDoubleSpacePeriod
                )
            }
        }

        item {
            SettingsCard(title = "Vuốt phím, Dịch & Giọng nói") {
                SwitchRow(
                    title = "Bật Vuốt phím",
                    subtitle = "Lướt qua các phím chữ để giải mã từ trong từ điển máy",
                    checked = preferences.swipeTyping,
                    testTag = "switch_swipe",
                    onCheckedChange = viewModel::setSwipeTyping
                )
                SwitchRow(
                    title = "Xóa cả từ khi trượt để nhập",
                    subtitle = "Nhấn Backspace ngay sau khi vuốt sẽ xóa trọn từ vừa chèn",
                    checked = preferences.deleteSwipeWordEnabled,
                    testTag = "switch_delete_swipe_word",
                    onCheckedChange = viewModel::setDeleteSwipeWordEnabled
                )
                SwitchRow(
                    title = "Dịch trực tiếp",
                    subtitle = "Hiển thị nút Dịch trong bảng Công cụ nhanh trên thanh trên",
                    checked = preferences.directTranslateEnabled,
                    testTag = "switch_direct_translate",
                    onCheckedChange = viewModel::setDirectTranslateEnabled
                )
                SwitchRow(
                    title = "Nhập liệu bằng giọng nói",
                    subtitle = "Hiển thị nút Micro trên thanh công cụ để đọc thành văn bản",
                    checked = preferences.voiceInputEnabled,
                    testTag = "switch_voice_input",
                    onCheckedChange = viewModel::setVoiceInputEnabled
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Quyền Micro hệ thống", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (hasMicPermission) {
                                "Đã cấp quyền Micro — sẵn sàng nhận giọng nói"
                            } else {
                                "Chưa cấp quyền Micro cho SpeechRecognizer"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (!hasMicPermission) {
                        Button(
                            onClick = onRequestMicPermission,
                            modifier = Modifier.testTag("request_mic_permission_button")
                        ) {
                            Text("Cấp quyền")
                        }
                    } else {
                        OutlinedButton(onClick = onRequestMicPermission) {
                            Text("Đã cấp")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SoundHapticsScreen(
    preferences: KeyboardPreferences,
    viewModel: SettingsViewModel
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            SettingsCard(title = "Phản hồi rung") {
                SwitchRow(
                    title = "Rung khi nhấn phím",
                    subtitle = "Rung nhẹ khi gõ phím và khi trượt bàn di con trỏ",
                    checked = preferences.hapticEnabled,
                    testTag = "switch_haptic",
                    onCheckedChange = viewModel::setHapticEnabled
                )
                if (preferences.hapticEnabled) {
                    SliderRow(
                        label = "Cường độ rung",
                        valueText = "${(preferences.hapticIntensity * 100).roundToInt()}%",
                        value = preferences.hapticIntensity,
                        range = 0.1f..1.0f,
                        onValueChange = viewModel::setHapticIntensity
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Âm thanh gõ phím") {
                SwitchRow(
                    title = "Phát âm thanh khi nhấn",
                    subtitle = "Phát tiếng bấm phím gọn nhẹ qua SoundPool",
                    checked = preferences.soundEnabled,
                    testTag = "switch_sound",
                    onCheckedChange = viewModel::setSoundEnabled
                )
                if (preferences.soundEnabled) {
                    SliderRow(
                        label = "Âm lượng gõ phím",
                        valueText = "${(preferences.soundVolume * 100).roundToInt()}%",
                        value = preferences.soundVolume,
                        range = 0.05f..1.0f,
                        onValueChange = viewModel::setSoundVolume
                    )
                }
                Button(
                    onClick = viewModel::testFeedback,
                    modifier = Modifier.testTag("test_feedback_button")
                ) {
                    Text("Thử rung & âm thanh")
                }
            }
        }
    }
}

@Composable
fun ClipboardAndQuickTextScreen(
    preferences: KeyboardPreferences,
    clipboardEntries: List<ClipboardEntry>,
    quickTexts: List<QuickTextSnippet>,
    viewModel: SettingsViewModel
) {
    var editingSnippet by remember { mutableStateOf<QuickTextSnippet?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            SettingsCard(title = "Lịch sử bảng nhớ tạm") {
                SwitchRow(
                    title = "Bật lịch sử bảng nhớ tạm",
                    subtitle = "Chỉ lưu khi mở bàn phím ở ô thường; tắt mục này sẽ xóa toàn bộ dữ liệu kể cả mục đã ghim",
                    checked = preferences.clipboardHistoryEnabled,
                    testTag = "switch_clipboard_enabled",
                    onCheckedChange = viewModel::setClipboardHistoryEnabled
                )
                Text("Tự động hết hạn mục chưa ghim", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClipboardExpiration.entries.take(3).forEach { exp ->
                        FilterChip(
                            selected = preferences.clipboardExpiration == exp,
                            onClick = { viewModel.setClipboardExpiration(exp) },
                            label = { Text(exp.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClipboardExpiration.entries.drop(3).forEach { exp ->
                        FilterChip(
                            selected = preferences.clipboardExpiration == exp,
                            onClick = { viewModel.setClipboardExpiration(exp) },
                            label = { Text(exp.label) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = viewModel::clearClipboardHistory,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("clear_clipboard_button")
                ) {
                    Text("Xóa toàn bộ bảng nhớ tạm")
                }
            }
        }

        if (clipboardEntries.isNotEmpty()) {
            item {
                Text(
                    "Mục đã lưu (${clipboardEntries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                )
            }
            items(clipboardEntries, key = { it.id }) { entry ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.text,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        IconButton(onClick = { viewModel.toggleClipboardPin(entry) }) {
                            Icon(
                                imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (entry.isPinned) "Bỏ ghim" else "Ghim mục",
                                tint = if (entry.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.deleteClipboardEntry(entry.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa mục")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mẫu câu nhập nhanh", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("add_quick_text_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Thêm")
                }
            }
        }

        items(quickTexts, key = { it.id }) { snippet ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${snippet.title} • ${snippet.category}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            snippet.content,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { editingSnippet = snippet }) {
                        Icon(Icons.Default.Edit, contentDescription = "Sửa mẫu câu")
                    }
                    IconButton(onClick = { viewModel.deleteQuickText(snippet.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa mẫu câu")
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingSnippet != null) {
        val current = editingSnippet
        var title by remember(current) { mutableStateOf(current?.title.orEmpty()) }
        var content by remember(current) { mutableStateOf(current?.content.orEmpty()) }
        var category by remember(current) { mutableStateOf(current?.category ?: "Chung") }

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingSnippet = null
            },
            title = { Text(if (current == null) "Thêm mẫu câu nhanh" else "Sửa mẫu câu nhanh") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Tiêu đề") },
                        singleLine = true,
                        modifier = Modifier.testTag("quick_text_title_input")
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Nhóm") },
                        singleLine = true,
                        modifier = Modifier.testTag("quick_text_category_input")
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Nội dung mẫu câu") },
                        minLines = 3,
                        modifier = Modifier.testTag("quick_text_content_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveQuickText(current?.id ?: 0L, title, content, category)
                        showCreateDialog = false
                        editingSnippet = null
                    },
                    enabled = content.isNotBlank(),
                    modifier = Modifier.testTag("save_quick_text_button")
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    editingSnippet = null
                }) {
                    Text("Hủy")
                }
            }
        )
    }
}
