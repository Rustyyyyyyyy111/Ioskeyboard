package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.prefs.KeyboardPreferences
import com.example.data.prefs.LivePreviewMode
import com.example.data.prefs.OneHandedMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.VietnameseMethod
import com.example.ui.ImeRegistrationStatus
import com.example.ui.SettingsViewModel
import com.example.ui.theme.IosGreen
import kotlin.math.roundToInt

object AppRoutes {
    const val HOME = "home"
    const val APPEARANCE = "appearance"
    const val TYPING = "typing"
    const val SOUND_HAPTICS = "sound_haptics"
    const val CLIPBOARD = "clipboard"
    const val TRANSLATION = "translation"
    const val PRIVACY = "privacy"
    const val ABOUT = "about"
}

@Composable
fun HomeScreen(
    imeStatus: ImeRegistrationStatus,
    preferences: KeyboardPreferences,
    onRefreshStatus: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    var scratchpad by remember { mutableStateOf("") }
    var passwordScratchpad by remember { mutableStateOf("") }

    val methodLabel = when (preferences.vietnameseMethod) {
        VietnameseMethod.TELEX -> "Telex"
        VietnameseMethod.VNI -> "VNI"
        VietnameseMethod.OFF -> "Tiếng Anh"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner),
                        contentDescription = "Hình xem trước IOS Keyboard",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "IOS Keyboard",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Bàn phím tiếng Việt ($methodLabel) & tiếng Anh chuẩn iOS, hoạt động hoàn toàn ngoại tuyến.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Thiết lập bàn phím",
                            style = MaterialTheme.typography.titleLarge
                        )
                        FilledTonalButton(
                            onClick = onRefreshStatus,
                            modifier = Modifier.testTag("refresh_ime_status_button")
                        ) {
                            Text("Làm mới")
                        }
                    }

                    SetupStepRow(
                        done = imeStatus.isEnabled,
                        title = "1. Bật trong Cài đặt hệ thống",
                        subtitle = "Bật IOS Keyboard trong Ngôn ngữ & Nhập liệu > Bàn phím trên màn hình.",
                        actionLabel = "Mở Cài đặt",
                        testTag = "enable_keyboard_button",
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    SetupStepRow(
                        done = imeStatus.isDefault,
                        title = "2. Chọn làm bàn phím mặc định",
                        subtitle = "Chọn IOS Keyboard từ trình chọn phương thức nhập của hệ thống.",
                        actionLabel = "Chọn bàn phím",
                        testTag = "select_keyboard_button",
                        onClick = {
                            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                            imm?.showInputMethodPicker()
                        }
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("3. Gõ thử trực tiếp", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = scratchpad,
                        onValueChange = { scratchpad = it },
                        label = { Text("Thử gõ Telex/VNI, biểu tượng cảm xúc hoặc giữ phím cách") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_scratchpad_input"),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = passwordScratchpad,
                        onValueChange = { passwordScratchpad = it },
                        label = { Text("Ô kiểm tra bảo mật mật khẩu") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_password_input"),
                        singleLine = true
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    SettingsNavRow(Icons.Default.Palette, "Giao diện & Bố cục", "Hệ thống/Sáng/Tối/Liquid, hàng số, một tay, nổi", "nav_appearance") {
                        onNavigate(AppRoutes.APPEARANCE)
                    }
                    NavDivider()
                    SettingsNavRow(Icons.Default.Keyboard, "Kiểu gõ & Tiếng Việt", "Telex, VNI, toán học, chính tả, vuốt & giọng nói", "nav_typing") {
                        onNavigate(AppRoutes.TYPING)
                    }
                    NavDivider()
                    SettingsNavRow(Icons.Default.Vibration, "Âm thanh & Rung phản hồi", "Âm lượng tiếng bấm phím và độ rung", "nav_sound_haptics") {
                        onNavigate(AppRoutes.SOUND_HAPTICS)
                    }
                    NavDivider()
                    SettingsNavRow(Icons.Default.ContentPaste, "Bảng nhớ tạm & Nhập nhanh", "Thời hạn lưu, mục đã ghim, mẫu câu", "nav_clipboard") {
                        onNavigate(AppRoutes.CLIPBOARD)
                    }
                    NavDivider()
                    SettingsNavRow(Icons.Default.Translate, "Google Dịch", "Ngôn ngữ mặc định & chuyển nhanh Google Dịch", "nav_translation") {
                        onNavigate(AppRoutes.TRANSLATION)
                    }
                    NavDivider()
                    SettingsNavRow(Icons.Default.PrivacyTip, "Quyền riêng tư & Bảo mật", "Xóa từ đã học & cam kết không thu thập dữ liệu", "nav_privacy") {
                        onNavigate(AppRoutes.PRIVACY)
                    }
                    NavDivider()
                    SettingsNavRow(Icons.Default.Info, "Thông tin & Mã nguồn mở", "Phiên bản, giấy phép và kiến trúc", "nav_about") {
                        onNavigate(AppRoutes.ABOUT)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupStepRow(
    done: Boolean,
    title: String,
    subtitle: String,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (done) "Đã hoàn thành" else "Chưa hoàn thành",
            tint = if (done) IosGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(26.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(
            onClick = onClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        ) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Mở $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NavDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    )
}

@Composable
fun AppearanceScreen(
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
            KeyboardLivePreviewCard(preferences = preferences)
        }

        item {
            SettingsCard(title = "Chế độ giao diện") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = preferences.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = when (mode) {
                                    ThemeMode.SYSTEM -> "Hệ thống"
                                    ThemeMode.LIGHT -> "Sáng"
                                    ThemeMode.DARK -> "Tối"
                                    ThemeMode.LIQUID -> "Liquid"
                                },
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsCard(title = "Kích thước & Hình khối") {
                SliderRow(
                    label = "Chiều cao bàn phím",
                    valueText = "${(preferences.keyboardHeightScale * 100).roundToInt()}%",
                    value = preferences.keyboardHeightScale,
                    range = 0.85f..1.25f,
                    onValueChange = viewModel::setKeyboardHeightScale
                )
                SliderRow(
                    label = "Tỷ lệ chữ trên phím",
                    valueText = "${(preferences.keySizeScale * 100).roundToInt()}%",
                    value = preferences.keySizeScale,
                    range = 0.90f..1.12f,
                    onValueChange = viewModel::setKeySizeScale
                )
                SliderRow(
                    label = "Khoảng cách giữa các phím",
                    valueText = "${String.format("%.1f", preferences.keySpacingDp)} dp",
                    value = preferences.keySpacingDp,
                    range = 2f..8f,
                    onValueChange = viewModel::setKeySpacingDp
                )
                SliderRow(
                    label = "Độ bo góc phím",
                    valueText = "${preferences.keyCornerRadiusDp.roundToInt()} dp",
                    value = preferences.keyCornerRadiusDp,
                    range = 4f..14f,
                    onValueChange = viewModel::setKeyCornerRadiusDp
                )
            }
        }

        item {
            SettingsCard(title = "Tùy chọn bố cục & Gboard") {
                SwitchRow(
                    title = "Hiển thị thanh công cụ trên",
                    subtitle = "Thanh gọn chứa Công cụ nhanh, Gợi ý & Giọng nói",
                    checked = preferences.showToolbar,
                    testTag = "switch_show_toolbar",
                    onCheckedChange = viewModel::setShowToolbar
                )
                SwitchRow(
                    title = "Hiển thị hàng số",
                    subtitle = "Hiển thị dãy số 1–0 phía trên hàng QWERTY",
                    checked = preferences.showNumberRow,
                    testTag = "switch_number_row",
                    onCheckedChange = viewModel::setShowNumberRow
                )
                SwitchRow(
                    title = "Hiển thị gợi ý ký tự phụ trên phím",
                    subtitle = "Hiển thị số và ký hiệu nhỏ ở góc trên bên phải phím chữ",
                    checked = preferences.showKeyHints,
                    testTag = "switch_key_hints",
                    onCheckedChange = viewModel::setShowKeyHints
                )
                SwitchRow(
                    title = "Vuốt xuống phím để nhập ký tự phụ",
                    subtitle = "Vuốt nhẹ xuống trên phím để nhập nhanh số hoặc ký hiệu (giữ phím cách kéo nhiều phím để lướt từ)",
                    checked = preferences.enableKeyFlicks,
                    testTag = "switch_key_flicks",
                    onCheckedChange = viewModel::setEnableKeyFlicks
                )
                SwitchRow(
                    title = "Chế độ một tay",
                    subtitle = "Thu gọn bàn phím về một phía (mặc định bên phải)",
                    checked = preferences.oneHandedMode != OneHandedMode.OFF,
                    testTag = "switch_one_handed",
                    onCheckedChange = { enabled ->
                        viewModel.setOneHandedMode(if (enabled) OneHandedMode.RIGHT else OneHandedMode.OFF)
                    }
                )
                if (preferences.oneHandedMode != OneHandedMode.OFF) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = preferences.oneHandedMode == OneHandedMode.RIGHT,
                            onClick = { viewModel.setOneHandedMode(OneHandedMode.RIGHT) },
                            label = { Text("Cạnh phải") }
                        )
                        FilterChip(
                            selected = preferences.oneHandedMode == OneHandedMode.LEFT,
                            onClick = { viewModel.setOneHandedMode(OneHandedMode.LEFT) },
                            label = { Text("Cạnh trái") }
                        )
                    }
                }
                SwitchRow(
                    title = "Bàn phím nổi",
                    subtitle = "Cho phép kéo di chuyển vị trí bàn phím linh hoạt",
                    checked = preferences.floatingMode,
                    testTag = "switch_floating_mode",
                    onCheckedChange = viewModel::setFloatingMode
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Khung xem trước gõ trực tiếp", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Thanh gọn hiển thị chữ đang gõ ngay trên bàn phím kèm nút Xóa, Chép và Ẩn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        LivePreviewMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = preferences.livePreviewMode == mode,
                                onClick = { viewModel.setLivePreviewMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, LivePreviewMode.entries.size),
                                modifier = Modifier.testTag("live_preview_mode_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = when (mode) {
                                        LivePreviewMode.AUTO_LANDSCAPE -> "Tự động ngang"
                                        LivePreviewMode.ALWAYS -> "Luôn bật"
                                        LivePreviewMode.OFF -> "Tắt"
                                    },
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardLivePreviewCard(preferences: KeyboardPreferences) {
    val systemDark = isSystemInDarkTheme()
    val isDark = preferences.themeMode == ThemeMode.DARK ||
        ((preferences.themeMode == ThemeMode.SYSTEM || preferences.themeMode == ThemeMode.LIQUID) && systemDark)
    val isLiquid = preferences.themeMode == ThemeMode.LIQUID
    val bg = when (preferences.themeMode) {
        ThemeMode.DARK -> Color(0xFF1C1C1E)
        ThemeMode.LIGHT -> Color(0xFFD4D6DC)
        ThemeMode.SYSTEM -> if (systemDark) Color(0xFF1C1C1E) else Color(0xFFD4D6DC)
        ThemeMode.LIQUID -> if (systemDark) Color(0xCC1A1D24) else Color(0xCCDAE5F2)
    }
    val keyBg = when {
        isLiquid && isDark -> Color(0x9A3F424A)
        isLiquid -> Color(0xCCFFFFFF)
        isDark -> Color(0xFF3A3A3C)
        else -> Color(0xFFFFFFFF)
    }
    val specialBg = when {
        isLiquid && isDark -> Color(0x8C2C2F36)
        isLiquid -> Color(0xB3A8B6C8)
        isDark -> Color(0xFF2C2C2E)
        else -> Color(0xFFB4B8C2)
    }
    val textColor = if (isDark) Color.White else Color(0xFF111111)
    val blueAction = if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val spaceBadge = if (preferences.vietnameseMethod == VietnameseMethod.OFF) "A" else "Việt"
    val previewModifier = if (preferences.oneHandedMode != OneHandedMode.OFF) {
        Modifier.fillMaxWidth(0.84f)
    } else if (preferences.floatingMode) {
        Modifier.fillMaxWidth(0.90f)
    } else {
        Modifier.fillMaxWidth()
    }
    val previewShape = if (preferences.floatingMode) {
        RoundedCornerShape(24.dp)
    } else {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    }

    Surface(
        modifier = previewModifier
            .widthIn(max = 600.dp)
            .then(
                if (isLiquid || preferences.floatingMode) {
                    Modifier.border(
                        width = 1.dp,
                        brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.25f))),
                        shape = previewShape
                    )
                } else Modifier
            ),
        shape = previewShape,
        color = bg,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (preferences.livePreviewMode == LivePreviewMode.ALWAYS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(keyBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Xin chào bạn",
                        fontSize = 11.sp,
                        color = textColor.copy(alpha = 0.85f)
                    )
                    Text(
                        text = "Xóa · Chép · Ẩn",
                        fontSize = 9.5.sp,
                        color = blueAction,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            if (preferences.showToolbar) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⊞", fontSize = 13.sp, color = textColor.copy(alpha = 0.85f))
                    listOf("xin", "chào", "bạn").forEach {
                        Text(it, fontSize = 11.sp, color = textColor.copy(alpha = 0.78f))
                    }
                    Text(if (preferences.voiceInputEnabled) "🎤" else "", fontSize = 12.sp, color = textColor.copy(alpha = 0.85f))
                }
            }
            if (preferences.showNumberRow) {
                PreviewKeyRow("1234567890".map { it.toString() to null }, keyBg, textColor, isLiquid, preferences)
            }
            val topHints = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            PreviewKeyRow(
                "QWERTYUIOP".mapIndexed { idx, c -> c.toString() to if (preferences.showKeyHints) topHints[idx] else null },
                keyBg,
                textColor,
                isLiquid,
                preferences
            )
            val midHints = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(preferences.keySpacingDp.dp)
            ) {
                "ASDFGHJKL".forEachIndexed { idx, ch ->
                    PreviewKey(
                        label = ch.toString(),
                        cornerHint = if (preferences.showKeyHints) midHints[idx] else null,
                        bg = keyBg,
                        fg = textColor,
                        isLiquid = isLiquid,
                        prefs = preferences,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(preferences.keySpacingDp.dp)
            ) {
                PreviewKey("123", null, specialBg, textColor, isLiquid, preferences, Modifier.weight(1.35f))
                Box(
                    modifier = Modifier
                        .weight(4.3f)
                        .height((34 * preferences.keyboardHeightScale).dp)
                        .clip(RoundedCornerShape(preferences.keyCornerRadiusDp.dp))
                        .background(keyBg)
                        .then(
                            if (isLiquid) {
                                Modifier.border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.7f),
                                    RoundedCornerShape(preferences.keyCornerRadiusDp.dp)
                                )
                            } else Modifier
                        )
                        .padding(end = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Text(
                        text = spaceBadge,
                        color = textColor.copy(alpha = 0.65f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                PreviewKey(">", null, blueAction, Color.White, isLiquid, preferences, Modifier.weight(1.5f))
            }
        }
    }
}

@Composable
private fun PreviewKeyRow(
    labels: List<Pair<String, String?>>,
    bg: Color,
    fg: Color,
    isLiquid: Boolean,
    prefs: KeyboardPreferences
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(prefs.keySpacingDp.dp)
    ) {
        labels.forEach { (label, hint) ->
            PreviewKey(label, hint, bg, fg, isLiquid, prefs, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewKey(
    label: String,
    cornerHint: String?,
    bg: Color,
    fg: Color,
    isLiquid: Boolean,
    prefs: KeyboardPreferences,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(prefs.keyCornerRadiusDp.dp)
    Box(
        modifier = modifier
            .height((34 * prefs.keyboardHeightScale).dp)
            .clip(shape)
            .background(bg)
            .then(
                if (isLiquid) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.75f), shape)
                } else Modifier
            )
    ) {
        if (cornerHint != null) {
            Text(
                text = cornerHint,
                color = fg.copy(alpha = 0.55f),
                fontSize = 7.5.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp, end = 2.dp)
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = (13.5 * prefs.keySizeScale).sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
