package kr.stonecold.roottapper

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.stonecold.roottapper.data.TapConfigRepository
import kr.stonecold.roottapper.service.TapperService
import kr.stonecold.roottapper.ui.MainScreen
import kr.stonecold.roottapper.ui.SettingsScreen
import kr.stonecold.roottapper.ui.TestScreen
import kr.stonecold.roottapper.ui.ImageTouchScreen
import kr.stonecold.roottapper.model.TapConfig
import kr.stonecold.template.ui.theme.AndroidTemplateTheme

class MainActivity : ComponentActivity() {
    private lateinit var repository: TapConfigRepository
    private val hasOverlayPermissionState = mutableStateOf(false)
    private val showSettingsState = mutableStateOf(false)
    private val imageUri = mutableStateOf<Uri?>(null)
    private val imageConfig = mutableStateOf<TapConfig?>(null)
    private val imagePicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        imageUri.value = uri
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    private val overlaySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        hasOverlayPermissionState.value = Settings.canDrawOverlays(this)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = TapConfigRepository(this)
        showSettingsState.value = savedInstanceState?.getBoolean("showSettings")
            ?: (intent?.action == TapperService.ACTION_RETURN_FROM_PICKER)
        hasOverlayPermissionState.value = Settings.canDrawOverlays(this)
        requestNotificationPermissionIfNeeded()

        setContent {
            AndroidTemplateTheme {
                val profileState by repository.state.collectAsStateWithLifecycle()
                val config = profileState.selected.config
                val status by TapperService.status.collectAsStateWithLifecycle()
                val errorMessage by TapperService.errorMessage.collectAsStateWithLifecycle()
                val hasOverlayPermission by hasOverlayPermissionState
                var showSettings by showSettingsState
                var showTest by remember { mutableStateOf(false) }

                val selectedImage by imageUri
                BackHandler(enabled = selectedImage == null && (showSettings || showTest)) {
                    if (showSettings) showSettings = false else showTest = false
                }
                if (selectedImage != null) {
                    ImageTouchScreen(
                        uri = selectedImage!!,
                        config = imageConfig.value,
                        onSave = { updated -> repository.updateConfig(updated); imageUri.value = null },
                        onBack = { imageUri.value = null },
                    )
                } else Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(if (showSettings) "좌표 및 간격 설정" else if (showTest) "터치 테스트" else "Root Tapper")
                            },
                        )
                    },
                ) { innerPadding ->
                    if (showSettings) {
                        SettingsScreen(
                            config = config,
                            onSave = { updated -> repository.updateConfig(updated) },
                            onBack = { showSettings = false },
                            onPick = { updated ->
                                repository.updateConfig(updated)
                                if (Settings.canDrawOverlays(this)) {
                                    TapperService.pick(this)
                                    moveTaskToBack(true)
                                } else {
                                    overlaySettingsLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri()))
                                }
                            },
                            onPickImage = { updated ->
                                imageConfig.value = updated
                                imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.padding(innerPadding),
                        )
                    } else if (showTest) {
                        TestScreen(onBack = { showTest = false }, onPickImage = {
                            imageConfig.value = null
                            imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, modifier = Modifier.padding(innerPadding))
                    } else {
                        MainScreen(
                            config = config,
                            profileState = profileState,
                            onSelectProfile = repository::selectProfile,
                            onAddProfile = repository::addProfile,
                            onDeleteProfile = repository::deleteSelectedProfile,
                            status = status,
                            errorMessage = errorMessage,
                            hasOverlayPermission = hasOverlayPermission,
                            onRequestOverlayPermission = {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    "package:$packageName".toUri(),
                                )
                                overlaySettingsLauncher.launch(intent)
                            },
                            onStartClick = {
                                TapperService.start(this)
                            },
                            onStopClick = {
                                TapperService.stop(this)
                            },
                            onOpenSettings = { showSettings = true },
                            onOpenTest = { showTest = true },
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasOverlayPermissionState.value = Settings.canDrawOverlays(this)
        if (::repository.isInitialized) repository.reload()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == TapperService.ACTION_RETURN_FROM_PICKER) {
            showSettingsState.value = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("showSettings", showSettingsState.value)
        super.onSaveInstanceState(outState)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
