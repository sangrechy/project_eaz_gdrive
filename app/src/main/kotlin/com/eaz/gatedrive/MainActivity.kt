package com.eaz.gatedrive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eaz.gatedrive.media.MediaProcessor
import com.eaz.gatedrive.ui.GateDriveEvent
import com.eaz.gatedrive.ui.GateDriveViewModel
import com.eaz.gatedrive.ui.HomeScreen
import com.eaz.gatedrive.ui.SettingsScreen
import com.eaz.gatedrive.ui.theme.EazGDriveTheme
import com.eaz.gatedrive.ui.theme.ThemeMode
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val viewModel: GateDriveViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val isDarkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            EazGDriveTheme(themeMode = uiState.themeMode) {
                var showSettings by rememberSaveable { mutableStateOf(false) }
                var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
                var pendingExportXml by rememberSaveable { mutableStateOf<String?>(null) }

                BackHandler(enabled = showSettings) {
                    showSettings = false
                }

                val authConsentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    viewModel.onAuthConsentResult(result.data)
                }

                val takePictureLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicture()
                ) { success ->
                    val file = pendingCameraFilePath?.let { File(it) }
                    pendingCameraFilePath = null
                    if (success && file != null) {
                        viewModel.handleCapturedPhoto(file)
                    } else {
                        file?.delete()
                    }
                }

                val pickDocumentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.handlePickedDocument(uri)
                    }
                }

                val importXmlLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.importConfigFromUri(uri)
                    }
                }

                val exportXmlLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/xml")
                ) { uri ->
                    val xml = pendingExportXml
                    pendingExportXml = null
                    if (uri != null && xml != null) {
                        viewModel.exportConfigToUri(uri, xml)
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is GateDriveEvent.LaunchAuthConsent -> {
                                val request = IntentSenderRequest.Builder(
                                    event.pendingIntent.intentSender
                                ).build()
                                authConsentLauncher.launch(request)
                            }
                        }
                    }
                }

                if (showSettings) {
                    SettingsScreen(
                        uiState = uiState,
                        onBack = { showSettings = false },
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        onConnectDrive = { viewModel.connectGoogleDrive() },
                        onDisconnectDrive = { viewModel.disconnectGoogleDrive() },
                        onSaveXml = { xml -> viewModel.saveConfigXml(xml) },
                        onResetDefault = { viewModel.resetConfigToDefault() },
                        onImportXml = {
                            importXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
                        },
                        onExportXml = { xml ->
                            pendingExportXml = xml
                            exportXmlLauncher.launch("storage_config.xml")
                        }
                    )
                } else {
                    HomeScreen(
                        uiState = uiState,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = { viewModel.toggleLightDark(isDarkTheme) },
                        onConnectDrive = { viewModel.connectGoogleDrive() },
                        onDisconnectDrive = { viewModel.disconnectGoogleDrive() },
                        onTakePhoto = {
                            val (file, uri) = MediaProcessor.createCameraTempFile(context)
                            pendingCameraFilePath = file.absolutePath
                            takePictureLauncher.launch(uri)
                        },
                        onUploadFile = {
                            pickDocumentLauncher.launch(arrayOf("image/*", "application/pdf"))
                        },
                        onCameraFormatChange = { format ->
                            viewModel.setCameraOutputFormat(format)
                        },
                        onOpenSettings = { showSettings = true },
                        onClearBanners = { viewModel.clearBanners() }
                    )
                }
            }
        }
    }
}
