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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.stonecold.roottapper.data.TapConfigRepository
import kr.stonecold.roottapper.model.TapperStatus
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
    private val pickForTest = mutableStateOf(false)
    private val testImageUri = mutableStateOf<Uri?>(null)
    private val showTestState = mutableStateOf(false)
    private val imagePicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (pickForTest.value) {
            pickForTest.value = false
            if (uri != null) {
                testImageUri.value = uri
                showTestState.value = true
            }
        } else {
            imageUri.value = uri
        }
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
                AppUpdateEffect()
                val profileState by repository.state.collectAsStateWithLifecycle()
                val config = profileState.selected.config
                val status by TapperService.status.collectAsStateWithLifecycle()
                val errorMessage by TapperService.errorMessage.collectAsStateWithLifecycle()
                val hasOverlayPermission by hasOverlayPermissionState
                var showSettings by showSettingsState
                var showTest by showTestState
                var testImg by testImageUri
                var sawActiveInTest by remember { mutableStateOf(false) }
                var menuExpanded by remember { mutableStateOf(false) }
                var showUpdateDialog by remember { mutableStateOf(false) }

                val selectedImage by imageUri
                LaunchedEffect(showTest) {
                    if (showTest) {
                        sawActiveInTest = status != TapperStatus.IDLE
                        if (status == TapperStatus.IDLE && Settings.canDrawOverlays(this@MainActivity)) {
                            TapperService.start(this@MainActivity)
                        }
                    } else {
                        sawActiveInTest = false
                    }
                }
                LaunchedEffect(showTest, status) {
                    if (showTest) {
                        if (status != TapperStatus.IDLE) {
                            sawActiveInTest = true
                        } else if (sawActiveInTest) {
                            showTest = false
                            testImg = null
                        }
                    }
                }
                BackHandler(enabled = selectedImage == null && (showSettings || showTest)) {
                    if (showSettings) {
                        showSettings = false
                    } else {
                        showTest = false
                        testImg = null
                    }
                }
                AppUpdateMenuDialog(
                    visible = showUpdateDialog,
                    onDismiss = { showUpdateDialog = false },
                )
                if (selectedImage != null) {
                    ImageTouchScreen(
                        uri = selectedImage!!,
                        config = imageConfig.value,
                        onSave = { updated -> repository.updateConfig(updated); imageUri.value = null },
                        onBack = { imageUri.value = null },
                    )
                } else if (showTest) {
                    TestScreen(imageUri = testImg)
                } else Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(if (showSettings) "좌표 및 간격 설정" else "Root Tapper")
                            },
                            actions = {
                                if (!showSettings) {
                                    Box {
                                        TextButton(onClick = { menuExpanded = true }) {
                                            Text("⋮", style = MaterialTheme.typography.titleLarge)
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("앱 업데이트") },
                                                onClick = {
                                                    menuExpanded = false
                                                    showUpdateDialog = true
                                                },
                                            )
                                        }
                                    }
                                }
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
                                pickForTest.value = false
                                imageConfig.value = updated
                                imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.padding(innerPadding),
                        )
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
                            onOpenTest = {
                                testImg = null
                                showTest = true
                            },
                            onOpenImageTest = {
                                pickForTest.value = true
                                imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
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
