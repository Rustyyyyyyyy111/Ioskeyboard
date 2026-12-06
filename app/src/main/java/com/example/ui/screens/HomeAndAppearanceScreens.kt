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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.prefs.KeyboardPreferences
import com.example.data.prefs.LivePreviewMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ToolbarTool
import com.example.data.prefs.VietnameseMethod
import com.example.ime.view.iconResForTool
import com.example.ui.ImeRegistrationStatus
import com.example.ui.SettingsViewModel
import com.example.ui.theme.IosGreen
import com.example.ui.theme.IosKeyboardTheme
import java.util.Locale
import kotlin.math.roundToInt

object AppRoutes {
    const val HOME = "home"
    const val APPEARANCE = "appearance"
    const val TOOLBAR = "toolbar"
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var scratchpad by rememberSaveable { mutableStateOf("") }
    var passwordScratchpad by rememberSaveable { mutableStateOf("") }

    val methodLabel = when (preferences.vietnameseMethod) {
        VietnameseMethod.TELEX -> "Telex"
        VietnameseMethod.VNI -> "VNI"
        VietnameseMethod.OFF -> "Tiếng Anh"
    }

    val openImeSettings: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
    val openImePicker: () -> Unit = {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }
    val navigateWithCleanup: (String) -> Unit = { route ->
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onNavigate(route)
    }

    val scratchpadSlot = remember {
        movableContentOf<Modifier> { cardModifier ->
            HomeScratchpadCard(
                scratchpad = scratchpad,
                onScratchpadChange = { scratchpad = it },
                passwordScratchpad = passwordScratchpad,
                onPasswordScratchpadChange = { passwordScratchpad = it },
                modifier = cardModifier
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 680.dp
        val isCompactHeight = maxHeight < 480.dp

        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        HomeHeroCard(
                            methodLabel = methodLabel,
                            bannerHeightDp = if (isCompactHeight) 108 else 140,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        HomeSetupCard(
                            imeStatus = imeStatus,
                            onRefreshStatus = onRefreshStatus,
                            onOpenImeSettings = openImeSettings,
                            onSelectKeyboard = openImePicker,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        scratchpadSlot(Modifier.fillMaxWidth())
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        HomeNavigationCard(
                            onNavigate = navigateWithCleanup,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    HomeHeroCard(
                        methodLabel = methodLabel,
                        bannerHeightDp = 150,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    )
                }

                item {
                    HomeSetupCard(
                        imeStatus = imeStatus,
                        onRefreshStatus = onRefreshStatus,
                        onOpenImeSettings = openImeSettings,
                        onSelectKeyboard = openImePicker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    )
                }

                item {
                    scratchpadSlot(
                        Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    )
                }

                item {
                    HomeNavigationCard(
                        onNavigate = navigateWithCleanup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeroCard(
    methodLabel: String,
    bannerHeightDp: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            Image(
                painter = painterResource(id = R.drawable.img_hero_banner),
                contentDescription = "Hình xem trước IOS Keyboard",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeightDp.dp),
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

@Composable
private fun HomeSetupCard(
    imeStatus: ImeRegistrationStatus,
    onRefreshStatus: () -> Unit,
    onOpenImeSettings: () -> Unit,
    onSelectKeyboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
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
                onClick = onOpenImeSettings
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            SetupStepRow(
                done = imeStatus.isDefault,
                title = "2. Chọn làm bàn phím mặc định",
                subtitle = "Chọn IOS Keyboard từ trình chọn phương thức nhập của hệ thống.",
                actionLabel = "Chọn bàn phím",
                testTag = "select_keyboard_button",
                onClick = onSelectKeyboard
            )
        }
    }
}

@Composable
private fun HomeScratchpadCard(
    scratchpad: String,
    onScratchpadChange: (String) -> Unit,
    passwordScratchpad: String,
    onPasswordScratchpadChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("3. Gõ thử trực tiếp", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = scratchpad,
                onValueChange = onScratchpadChange,
                label = { Text("Thử gõ Telex/VNI, biểu tượng cảm xúc hoặc giữ phím cách") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("test_scratchpad_input"),
                minLines = 2
            )
            OutlinedTextField(
                value = passwordScratchpad,
                onValueChange = onPasswordScratchpadChange,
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

@Composable
private fun HomeNavigationCard(
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            SettingsNavRow(Icons.Default.Palette, "Giao diện & Bố cục", "Hệ thống/Sáng/Tối, hàng số, bàn phím nổi", "nav_appearance") {
                onNavigate(AppRoutes.APPEARANCE)
            }
            NavDivider()
            SettingsNavRow(Icons.Default.Tune, "Thanh công cụ & Tùy chỉnh icon", "Gắn, xóa và đổi vị trí tối đa 4 icon kiểu Gboard", "nav_toolbar_customizer") {
                onNavigate(AppRoutes.TOOLBAR)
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
            SettingsNavRow(Icons.Default.Translate, "Dịch trực tiếp", "Cặp ngôn ngữ mặc định & gói dịch ML Kit ngoại tuyến", "nav_translation") {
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
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 680.dp
        val isCompactLandscape = maxHeight < 480.dp

        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    KeyboardLivePreviewCard(
                        preferences = preferences,
                        compactLandscape = isCompactLandscape,
                        fillPane = true
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        AppearanceThemeModeCard(
                            preferences = preferences,
                            onThemeSelected = viewModel::setThemeMode,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        AppearanceSizingCard(
                            preferences = preferences,
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        AppearanceLayoutOptionsCard(
                            preferences = preferences,
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        ToolbarCustomizerSection(
                            preferences = preferences,
                            onAttach = viewModel::attachToolbarTool,
                            onRemove = viewModel::removeToolbarTool,
                            onMove = viewModel::moveToolbarTool,
                            onReset = viewModel::resetToolbarTools,
                            fillPane = true
                        )
                    }
                }
            }
        } else {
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
                    AppearanceThemeModeCard(
                        preferences = preferences,
                        onThemeSelected = viewModel::setThemeMode
                    )
                }
                item {
                    AppearanceSizingCard(
                        preferences = preferences,
                        viewModel = viewModel
                    )
                }
                item {
                    AppearanceLayoutOptionsCard(
                        preferences = preferences,
                        viewModel = viewModel
                    )
                }
                item {
                    ToolbarCustomizerSection(
                        preferences = preferences,
                        onAttach = viewModel::attachToolbarTool,
                        onRemove = viewModel::removeToolbarTool,
                        onMove = viewModel::moveToolbarTool,
                        onReset = viewModel::resetToolbarTools
                    )
                }
            }
        }
    }
}

@Composable
private fun AppearanceThemeModeCard(
    preferences: KeyboardPreferences,
    onThemeSelected: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsCard(title = "Chế độ giao diện", modifier = modifier) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ThemeMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = preferences.themeMode == mode,
                    onClick = { onThemeSelected(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    modifier = Modifier.testTag("theme_mode_${mode.name.lowercase(Locale.ROOT)}")
                ) {
                    Text(
                        text = when (mode) {
                            ThemeMode.SYSTEM -> "Hệ thống"
                            ThemeMode.LIGHT -> "Sáng"
                            ThemeMode.DARK -> "Tối"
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

@Composable
private fun AppearanceSizingCard(
    preferences: KeyboardPreferences,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    SettingsCard(title = "Kích thước & Hình khối", modifier = modifier) {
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
            valueText = "${String.format(Locale.getDefault(), "%.1f", preferences.keySpacingDp)} dp",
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

@Composable
private fun AppearanceLayoutOptionsCard(
    preferences: KeyboardPreferences,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    SettingsCard(title = "Tùy chọn bố cục & Gboard", modifier = modifier) {
        SwitchRow(
            title = "Hiển thị thanh công cụ trên",
            subtitle = "Thanh gọn kiểu Gboard chứa icon công cụ, gợi ý & giọng nói",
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
            title = "Bàn phím nổi",
            subtitle = "Cho phép kéo di chuyển vị trí bàn phím linh hoạt",
            checked = preferences.floatingMode,
            testTag = "switch_floating_mode",
            onCheckedChange = viewModel::setFloatingMode
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Khung xem trước gõ khi xoay ngang", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tự động hiện thanh xem trước chữ đang gõ khi xoay ngang màn hình kèm nút Xóa, Chép và Ẩn (luôn ẩn ở chế độ dọc).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                LivePreviewMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = preferences.livePreviewMode == mode,
                        onClick = { viewModel.setLivePreviewMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, LivePreviewMode.entries.size),
                        modifier = Modifier.testTag("live_preview_mode_${mode.name.lowercase(Locale.ROOT)}")
                    ) {
                        Text(
                            text = when (mode) {
                                LivePreviewMode.AUTO_LANDSCAPE -> "Tự động khi ngang"
                                LivePreviewMode.OFF -> "Tắt"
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
}

@Composable
fun ToolbarCustomizerScreen(
    preferences: KeyboardPreferences,
    viewModel: SettingsViewModel
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 680.dp
        val isCompactLandscape = maxHeight < 480.dp

        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    KeyboardLivePreviewCard(
                        preferences = preferences,
                        compactLandscape = isCompactLandscape,
                        fillPane = true
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        ToolbarCustomizerSection(
                            preferences = preferences,
                            onAttach = viewModel::attachToolbarTool,
                            onRemove = viewModel::removeToolbarTool,
                            onMove = viewModel::moveToolbarTool,
                            onReset = viewModel::resetToolbarTools,
                            fillPane = true
                        )
                    }
                }
            }
        } else {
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
                    ToolbarCustomizerSection(
                        preferences = preferences,
                        onAttach = viewModel::attachToolbarTool,
                        onRemove = viewModel::removeToolbarTool,
                        onMove = viewModel::moveToolbarTool,
                        onReset = viewModel::resetToolbarTools
                    )
                }
            }
        }
    }
}

@Composable
fun ToolbarCustomizerSection(
    preferences: KeyboardPreferences,
    onAttach: (ToolbarTool) -> Unit,
    onRemove: (ToolbarTool) -> Unit,
    onMove: (ToolbarTool, Int) -> Unit,
    onReset: () -> Unit,
    fillPane: Boolean = false
) {
    val pinned = preferences.pinnedToolbarTools
    val available = ToolbarTool.entries.filter { it !in pinned }
    val isFull = pinned.size >= ToolbarTool.MAX_PINNED_COUNT

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (fillPane) Modifier else Modifier.widthIn(max = 600.dp)),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SettingsCard(
            title = "Đang gắn trên thanh công cụ (${pinned.size}/${ToolbarTool.MAX_PINNED_COUNT})"
        ) {
            Text(
                text = "Thanh công cụ hiển thị tối đa ${ToolbarTool.MAX_PINNED_COUNT} icon bên cạnh nút lưới và micro khi chưa gõ. Khi đang gõ chữ, hệ thống tự chuyển sang dải gợi ý từ.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (pinned.isEmpty()) {
                Text(
                    text = "Chưa có icon nào được gắn. Hãy chọn nút Gắn ở danh sách bên dưới.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                pinned.forEachIndexed { index, tool ->
                    val translateDisabled = tool == ToolbarTool.TRANSLATE && !preferences.directTranslateEnabled
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("pinned_tool_row_${tool.name}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = iconResForTool(tool)),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${index + 1}. ${tool.label}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (translateDisabled) {
                                    "Đang tắt trong Cài đặt Kiểu gõ (Dịch trực tiếp)"
                                } else {
                                    tool.description
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (translateDisabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onMove(tool, -1) },
                            enabled = index > 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toolbar_move_up_${tool.name}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Đưa ${tool.label} lên"
                            )
                        }
                        IconButton(
                            onClick = { onMove(tool, 1) },
                            enabled = index < pinned.lastIndex,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toolbar_move_down_${tool.name}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Đưa ${tool.label} xuống"
                            )
                        }
                        IconButton(
                            onClick = { onRemove(tool) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toolbar_remove_${tool.name}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Xóa ${tool.label}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onReset,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("toolbar_reset_default_button")
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đặt lại mặc định (4 icon)")
            }
        }

        SettingsCard(title = "Icon có sẵn (${available.size})") {
            if (isFull) {
                Text(
                    text = "Đã gắn đủ ${ToolbarTool.MAX_PINNED_COUNT}/${ToolbarTool.MAX_PINNED_COUNT} icon. Hãy xóa bớt icon phía trên để gắn icon khác.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            available.forEach { tool ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("available_tool_row_${tool.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = iconResForTool(tool)),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tool.label,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tool.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = { onAttach(tool) },
                        enabled = !isFull,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toolbar_attach_${tool.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Gắn")
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardLivePreviewCard(
    preferences: KeyboardPreferences,
    compactLandscape: Boolean = false,
    fillPane: Boolean = false
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = preferences.themeMode == ThemeMode.DARK ||
        (preferences.themeMode == ThemeMode.SYSTEM && systemDark)
    val bg = when (preferences.themeMode) {
        ThemeMode.DARK -> Color(0xFF1C1C1E)
        ThemeMode.LIGHT -> Color(0xFFD1D3D9)
        ThemeMode.SYSTEM -> if (systemDark) Color(0xFF1C1C1E) else Color(0xFFD1D3D9)
    }
    val keyBg = if (isDark) Color(0xFF3A3A3C) else Color(0xFFFFFFFF)
    val specialBg = if (isDark) Color(0xFF2C2C2E) else Color(0xFFAEB3BE)
    val keyShadow = if (isDark) Color(0xFF0C0C0E) else Color(0xFF898D96)
    val textColor = if (isDark) Color.White else Color(0xFF111111)
    val blueAction = if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val spaceBadge = if (preferences.vietnameseMethod == VietnameseMethod.OFF) "English" else "Tiếng Việt"
    val previewModifier = if (preferences.floatingMode) {
        Modifier.fillMaxWidth(0.90f)
    } else {
        Modifier.fillMaxWidth()
    }
    val previewShape = if (preferences.floatingMode) {
        RoundedCornerShape(24.dp)
    } else {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    }
    val previewKeyBaseDp = if (compactLandscape) 25f else 34f
    val previewKeyHeightDp = previewKeyBaseDp * preferences.keyboardHeightScale
    val previewCornerDp = if (compactLandscape) {
        minOf(preferences.keyCornerRadiusDp, previewKeyHeightDp * 0.26f)
    } else {
        preferences.keyCornerRadiusDp
    }
    val toolbarBoxDp = if (compactLandscape) 22.dp else 26.dp
    val toolbarIconDp = if (compactLandscape) 13.dp else 15.dp

    val activeToolbarIcons = preferences.pinnedToolbarTools
        .filter { it != ToolbarTool.TRANSLATE || preferences.directTranslateEnabled }
        .take(ToolbarTool.MAX_PINNED_COUNT)

    Surface(
        modifier = previewModifier
            .then(if (fillPane) Modifier else Modifier.widthIn(max = 600.dp))
            .then(
                if (preferences.floatingMode) {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        shape = previewShape
                    )
                } else {
                    Modifier
                }
            ),
        shape = previewShape,
        color = bg,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 8.dp,
                vertical = if (compactLandscape) 7.dp else 10.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (compactLandscape) 5.dp else 8.dp)
        ) {
            if (preferences.showToolbar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(toolbarBoxDp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(specialBg.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_toolbar_grid),
                            contentDescription = "Công cụ nhanh",
                            tint = textColor,
                            modifier = Modifier.size(toolbarIconDp)
                        )
                    }

                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeToolbarIcons.isEmpty()) {
                            Text(
                                text = "Chưa gắn icon",
                                fontSize = 10.5.sp,
                                color = textColor.copy(alpha = 0.55f)
                            )
                        } else {
                            activeToolbarIcons.forEach { tool ->
                                Box(
                                    modifier = Modifier
                                        .size(toolbarBoxDp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(specialBg.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(id = iconResForTool(tool)),
                                        contentDescription = tool.label,
                                        tint = textColor.copy(alpha = 0.9f),
                                        modifier = Modifier.size(toolbarIconDp)
                                    )
                                }
                            }
                        }
                    }

                    if (preferences.voiceInputEnabled) {
                        Box(
                            modifier = Modifier
                                .size(toolbarBoxDp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(specialBg.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_toolbar_mic),
                                contentDescription = "Giọng nói",
                                tint = textColor,
                                modifier = Modifier.size(toolbarIconDp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(toolbarBoxDp))
                    }
                }
            }
            if (preferences.showNumberRow) {
                PreviewKeyRow(
                    "1234567890".map { it.toString() to null },
                    keyBg,
                    textColor,
                    keyShadow,
                    preferences,
                    previewKeyHeightDp,
                    previewCornerDp
                )
            }
            val topHints = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            PreviewKeyRow(
                "QWERTYUIOP".mapIndexed { idx, c -> c.toString() to if (preferences.showKeyHints) topHints[idx] else null },
                keyBg,
                textColor,
                keyShadow,
                preferences,
                previewKeyHeightDp,
                previewCornerDp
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
                        shadowColor = keyShadow,
                        prefs = preferences,
                        keyHeightDp = previewKeyHeightDp,
                        cornerRadiusDp = previewCornerDp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(preferences.keySpacingDp.dp)
            ) {
                PreviewKey("?123", null, specialBg, textColor, keyShadow, preferences, previewKeyHeightDp, previewCornerDp, Modifier.weight(1.3f))
                PreviewKey(",", null, keyBg, textColor, keyShadow, preferences, previewKeyHeightDp, previewCornerDp, Modifier.weight(0.85f))
                PreviewKey("☺", null, specialBg, textColor, keyShadow, preferences, previewKeyHeightDp, previewCornerDp, Modifier.weight(0.9f))
                PreviewKey("🌐", null, specialBg, textColor, keyShadow, preferences, previewKeyHeightDp, previewCornerDp, Modifier.weight(0.9f))
                Box(
                    modifier = Modifier
                        .weight(3.5f)
                        .height(previewKeyHeightDp.dp)
                        .background(keyShadow, RoundedCornerShape(previewCornerDp.dp))
                        .padding(bottom = 1.dp)
                        .clip(RoundedCornerShape(previewCornerDp.dp))
                        .background(keyBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = spaceBadge,
                        color = textColor.copy(alpha = 0.68f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PreviewKey(".", null, keyBg, textColor, keyShadow, preferences, previewKeyHeightDp, previewCornerDp, Modifier.weight(0.85f))
                PreviewKey(">", null, blueAction, Color.White, keyShadow, preferences, previewKeyHeightDp, previewCornerDp, Modifier.weight(1.4f))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun KeyboardLivePreviewCardPreview() {
    IosKeyboardTheme(themeMode = ThemeMode.LIGHT) {
        Box(modifier = Modifier.padding(12.dp)) {
            KeyboardLivePreviewCard(preferences = KeyboardPreferences())
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ToolbarCustomizerSectionPreview() {
    IosKeyboardTheme(themeMode = ThemeMode.LIGHT) {
        Box(modifier = Modifier.padding(12.dp)) {
            ToolbarCustomizerSection(
                preferences = KeyboardPreferences(),
                onAttach = {},
                onRemove = {},
                onMove = { _, _ -> },
                onReset = {}
            )
        }
    }
}

@Composable
private fun PreviewKeyRow(
    labels: List<Pair<String, String?>>,
    bg: Color,
    fg: Color,
    shadowColor: Color,
    prefs: KeyboardPreferences,
    keyHeightDp: Float,
    cornerRadiusDp: Float
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(prefs.keySpacingDp.dp)
    ) {
        labels.forEach { (label, hint) ->
            PreviewKey(label, hint, bg, fg, shadowColor, prefs, keyHeightDp, cornerRadiusDp, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewKey(
    label: String,
    cornerHint: String?,
    bg: Color,
    fg: Color,
    shadowColor: Color,
    prefs: KeyboardPreferences,
    keyHeightDp: Float,
    cornerRadiusDp: Float,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadiusDp.dp)
    Box(
        modifier = modifier
            .height(keyHeightDp.dp)
            .background(shadowColor, shape)
            .padding(bottom = 1.dp)
            .clip(shape)
            .background(bg)
    ) {
        if (cornerHint != null && keyHeightDp >= 24f) {
            Text(
                text = cornerHint,
                color = fg.copy(alpha = 0.55f),
                fontSize = 7.5.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp, end = 2.dp)
            )
        }
        val baseFont = when {
            label.length >= 4 -> if (keyHeightDp < 28f) 9.sp else 10.5.sp
            keyHeightDp < 28f -> (11.5f * prefs.keySizeScale).sp
            else -> (13.5f * prefs.keySizeScale).sp
        }
        Text(
            text = label,
            color = fg,
            fontSize = baseFont,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
            .then(modifier),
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
