package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.SettingsViewModel
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AppRoutes
import com.example.ui.screens.AppearanceScreen
import com.example.ui.screens.ClipboardAndQuickTextScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PrivacyScreen
import com.example.ui.screens.SoundHapticsScreen
import com.example.ui.screens.ToolbarCustomizerScreen
import com.example.ui.screens.TranslationScreen
import com.example.ui.screens.TypingScreen
import com.example.ui.theme.IosKeyboardTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var requestMicFromIntent by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestMicFromIntent = intent?.getBooleanExtra(EXTRA_REQUEST_MIC_PERMISSION, false) == true
        setContent {
            val viewModel: SettingsViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            IosKeyboardTheme(themeMode = prefs.themeMode) {
                CompanionAppRoot(
                    viewModel = viewModel,
                    requestMicOnOpen = requestMicFromIntent,
                    onMicIntentConsumed = { requestMicFromIntent = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_REQUEST_MIC_PERMISSION, false)) {
            requestMicFromIntent = true
        }
    }

    companion object {
        const val EXTRA_REQUEST_MIC_PERMISSION = "request_mic_permission"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanionAppRoot(
    viewModel: SettingsViewModel,
    requestMicOnOpen: Boolean = false,
    onMicIntentConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.HOME

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val imeStatus by viewModel.imeStatus.collectAsStateWithLifecycle()
    val clipboardEntries by viewModel.clipboardEntries.collectAsStateWithLifecycle()
    val quickTexts by viewModel.quickTextSnippets.collectAsStateWithLifecycle()
    val learnedWordCount by viewModel.learnedWordCount.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) {
                    "Đã cấp quyền Micro cho nhập liệu giọng nói"
                } else {
                    "Chưa cấp quyền Micro. Bạn vẫn có thể chọn IME giọng nói hệ thống."
                }
            )
        }
    }

    LaunchedEffect(requestMicOnOpen) {
        if (requestMicOnOpen) {
            onMicIntentConsumed()
            if (currentRoute != AppRoutes.TYPING) {
                navController.navigate(AppRoutes.TYPING)
            }
            if (!hasMicPermission) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val title = when (currentRoute) {
        AppRoutes.APPEARANCE -> "Giao diện & Bố cục"
        AppRoutes.TOOLBAR -> "Tùy chỉnh thanh công cụ"
        AppRoutes.TYPING -> "Kiểu gõ & Tiếng Việt"
        AppRoutes.SOUND_HAPTICS -> "Âm thanh & Rung phản hồi"
        AppRoutes.CLIPBOARD -> "Bảng nhớ tạm & Nhập nhanh"
        AppRoutes.TRANSLATION -> "Dịch trực tiếp"
        AppRoutes.PRIVACY -> "Quyền riêng tư & Bảo mật"
        AppRoutes.ABOUT -> "Thông tin & Giấy phép"
        else -> "IOS Keyboard"
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (currentRoute != AppRoutes.HOME) {
                TopAppBar(
                    title = { Text(title) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Quay lại"
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoutes.HOME,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(AppRoutes.HOME) {
                HomeScreen(
                    imeStatus = imeStatus,
                    preferences = prefs,
                    onRefreshStatus = viewModel::refreshImeStatus,
                    onNavigate = { route -> navController.navigate(route) }
                )
            }
            composable(AppRoutes.APPEARANCE) {
                AppearanceScreen(preferences = prefs, viewModel = viewModel)
            }
            composable(AppRoutes.TOOLBAR) {
                ToolbarCustomizerScreen(preferences = prefs, viewModel = viewModel)
            }
            composable(AppRoutes.TYPING) {
                TypingScreen(
                    preferences = prefs,
                    viewModel = viewModel,
                    hasMicPermission = hasMicPermission,
                    onRequestMicPermission = {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
            }
            composable(AppRoutes.SOUND_HAPTICS) {
                SoundHapticsScreen(preferences = prefs, viewModel = viewModel)
            }
            composable(AppRoutes.CLIPBOARD) {
                ClipboardAndQuickTextScreen(
                    preferences = prefs,
                    clipboardEntries = clipboardEntries,
                    quickTexts = quickTexts,
                    viewModel = viewModel
                )
            }
            composable(AppRoutes.TRANSLATION) {
                TranslationScreen(
                    preferences = prefs,
                    viewModel = viewModel
                )
            }
            composable(AppRoutes.PRIVACY) {
                PrivacyScreen(
                    preferences = prefs,
                    learnedWordCount = learnedWordCount,
                    viewModel = viewModel
                )
            }
            composable(AppRoutes.ABOUT) {
                AboutScreen()
            }
        }
    }
}
