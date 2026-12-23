package com.eaz.gdrive

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eaz.gdrive.media.MediaProcessor
import com.eaz.gdrive.ui.BrowseScreen
import com.eaz.gdrive.ui.HomeScreen
import com.eaz.gdrive.ui.MainEvent
import com.eaz.gdrive.ui.MainViewModel
import com.eaz.gdrive.ui.NoticeKind
import com.eaz.gdrive.ui.SettingsScreen
import com.eaz.gdrive.ui.StorageScreen
import com.eaz.gdrive.ui.theme.EazGDriveTheme
import java.io.File

private enum class Screen { Home, Browse, Settings, Storage }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App() }
    }
}

@androidx.compose.runtime.Composable
private fun App() {
    val context = LocalContext.current
    val viewModel: MainViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var captureFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var exportXml by rememberSaveable { mutableStateOf<String?>(null) }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { viewModel.onAuthConsentResult(it.data) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { taken ->
        val file = captureFilePath?.let(::File)
        captureFilePath = null
        if (taken && file != null) viewModel.onPhotoCaptured(file) else file?.delete()
    }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> viewModel.onFilesPicked(uris) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importConfig(uri) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/xml")
    ) { uri ->
        val xml = exportXml
        exportXml = null
        if (uri != null && xml != null) viewModel.exportConfig(uri, xml)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is MainEvent.LaunchAuthConsent ->
                    consentLauncher.launch(IntentSenderRequest.Builder(event.pendingIntent.intentSender).build())
            }
        }
    }

    val openLink: (String) -> Unit = { link ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (_: ActivityNotFoundException) {
            viewModel.showNotice("No app can open this link.", NoticeKind.Error)
        }
    }

    val copyLink: (String) -> Unit = { link ->
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Drive link", link))
        viewModel.showNotice("Link copied to clipboard.", NoticeKind.Success)
    }

    BackHandler(enabled = screen == Screen.Settings || screen == Screen.Storage) {
        screen = if (screen == Screen.Storage) Screen.Settings else Screen.Home
    }

    EazGDriveTheme(themeMode = state.themeMode) {
        when (screen) {
            Screen.Home -> HomeScreen(
                state = state,
                onSignIn = viewModel::signIn,
                onTakePhoto = {
                    val (file, uri) = MediaProcessor.newCaptureTarget(context)
                    captureFilePath = file.absolutePath
                    try {
                        cameraLauncher.launch(uri)
                    } catch (_: ActivityNotFoundException) {
                        captureFilePath = null
                        viewModel.showNotice("No camera app is available on this device.", NoticeKind.Error)
                    }
                },
                onChooseFiles = { pickLauncher.launch(arrayOf("image/*", "application/pdf")) },
                onCameraFormatChange = viewModel::setCameraFormat,
                onOpenBrowse = {
                    screen = Screen.Browse
                    viewModel.openRootBrowse()
                },
                onOpenSettings = { screen = Screen.Settings },
                onOpenStorage = { screen = Screen.Storage },
                onConfirmManualName = viewModel::confirmManualName,
                onCancelManualName = viewModel::cancelManualName,
                onRetry = viewModel::retryFailed,
                onDiscard = viewModel::discardFailed,
                onDismissNotice = viewModel::dismissNotice,
                onOpenLink = openLink,
                onCopyLink = copyLink
            )

            Screen.Browse -> BrowseScreen(
                browse = state.browse,
                rootFolderName = state.config.rootFolder,
                onBackToHome = { screen = Screen.Home },
                onOpenFolder = viewModel::openBrowseFolder,
                onNavigateToCrumb = viewModel::navigateBrowseTo,
                onRefresh = viewModel::refreshBrowse,
                onOpenLink = openLink,
                onCopyLink = copyLink
            )

            Screen.Settings -> SettingsScreen(
                state = state,
                onBack = { screen = Screen.Home },
                onSignIn = viewModel::signIn,
                onSignOut = viewModel::signOut,
                onThemeChange = viewModel::setThemeMode,
                onOpenStorage = { screen = Screen.Storage }
            )

            Screen.Storage -> StorageScreen(
                savedXml = state.configXml,
                onBack = { screen = Screen.Settings },
                onSave = viewModel::saveConfigXml,
                onReset = viewModel::resetConfig,
                onImport = { importLauncher.launch(arrayOf("text/xml", "application/xml", "text/plain")) },
                onExport = { xml ->
                    exportXml = xml
                    exportLauncher.launch("storage_config.xml")
                }
            )
        }
    }
}
