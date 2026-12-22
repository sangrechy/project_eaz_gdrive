package com.eaz.gatedrive.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eaz.gatedrive.config.CameraOutputFormat
import com.eaz.gatedrive.config.ConflictStrategy
import com.eaz.gatedrive.config.MediaType
import com.eaz.gatedrive.config.StorageConfig
import com.eaz.gatedrive.config.StorageConfigRepository
import com.eaz.gatedrive.config.StoragePathResolver
import com.eaz.gatedrive.drive.DriveAuthResult
import com.eaz.gatedrive.drive.DriveUnauthorizedException
import com.eaz.gatedrive.drive.GoogleDriveAuthManager
import com.eaz.gatedrive.drive.GoogleDriveClient
import com.eaz.gatedrive.media.MediaProcessor
import com.eaz.gatedrive.media.PreparedUploadFile
import com.eaz.gatedrive.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class UploadedItem(
    val fileId: String,
    val fileName: String,
    val folderPath: String,
    val mediaType: MediaType,
    val webViewLink: String?,
    val uploadedAt: String
)

data class GateDriveUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val isConnected: Boolean = false,
    val isAuthorizing: Boolean = false,
    val config: StorageConfig = StorageConfig(),
    val configXml: String = "",
    val isUploading: Boolean = false,
    val uploadStatus: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val recentUploads: List<UploadedItem> = emptyList()
)

sealed interface GateDriveEvent {
    data class LaunchAuthConsent(val pendingIntent: PendingIntent) : GateDriveEvent
}

class GateDriveViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("eaz_gdrive_prefs", Context.MODE_PRIVATE)
    private val configRepository = StorageConfigRepository(application)
    private val authManager = GoogleDriveAuthManager(application)
    private val driveClient = GoogleDriveClient()

    private var accessToken: String? = null
    private var pendingUpload: PreparedUploadFile? = null

    private val _uiState = MutableStateFlow(GateDriveUiState())
    val uiState: StateFlow<GateDriveUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<GateDriveEvent>()
    val events: SharedFlow<GateDriveEvent> = _events.asSharedFlow()

    init {
        val savedTheme = prefs.getString("theme_mode", ThemeMode.SYSTEM.name)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val xml = configRepository.loadXml()
        val config = configRepository.loadConfig()
        _uiState.update { it.copy(themeMode = savedTheme, config = config, configXml = xml) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun toggleLightDark(currentlyDark: Boolean) {
        setThemeMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    fun connectGoogleDrive() {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthorizing = true, errorMessage = null) }
            when (val result = authManager.authorize()) {
                is DriveAuthResult.Authorized -> onTokenAcquired(result.accessToken)
                is DriveAuthResult.NeedsResolution -> {
                    _uiState.update { it.copy(isAuthorizing = false) }
                    _events.emit(GateDriveEvent.LaunchAuthConsent(result.pendingIntent))
                }
                is DriveAuthResult.Error -> {
                    pendingUpload = null
                    _uiState.update {
                        it.copy(
                            isAuthorizing = false,
                            isConnected = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun onAuthConsentResult(data: Intent?) {
        viewModelScope.launch {
            when (val result = authManager.handleAuthorizationIntentResult(data)) {
                is DriveAuthResult.Authorized -> onTokenAcquired(result.accessToken)
                is DriveAuthResult.NeedsResolution -> {
                    _events.emit(GateDriveEvent.LaunchAuthConsent(result.pendingIntent))
                }
                is DriveAuthResult.Error -> {
                    pendingUpload = null
                    _uiState.update {
                        it.copy(
                            isAuthorizing = false,
                            isConnected = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun disconnectGoogleDrive() {
        accessToken = null
        pendingUpload = null
        _uiState.update {
            it.copy(
                isConnected = false,
                successMessage = "Disconnected from Google Drive."
            )
        }
    }

    fun setCameraOutputFormat(format: CameraOutputFormat) {
        val updated = _uiState.value.config.copy(cameraOutputFormat = format)
        val xml = configRepository.saveConfig(updated)
        _uiState.update { it.copy(config = updated, configXml = xml) }
    }

    fun handleCapturedPhoto(photoFile: File) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUploading = true,
                    uploadStatus = "Preparing captured photo...",
                    errorMessage = null,
                    successMessage = null
                )
            }
            try {
                val prepared = MediaProcessor.prepareCapturedPhoto(
                    photoFile = photoFile,
                    outputFormat = _uiState.value.config.cameraOutputFormat
                )
                photoFile.delete()
                uploadOrAuthenticate(prepared)
            } catch (e: Exception) {
                photoFile.delete()
                _uiState.update {
                    it.copy(
                        isUploading = false,
                        uploadStatus = null,
                        errorMessage = e.localizedMessage ?: "Failed to process captured photo."
                    )
                }
            }
        }
    }

    fun handlePickedDocument(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUploading = true,
                    uploadStatus = "Reading selected file...",
                    errorMessage = null,
                    successMessage = null
                )
            }
            try {
                val prepared = MediaProcessor.preparePickedDocument(getApplication(), uri)
                uploadOrAuthenticate(prepared)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isUploading = false,
                        uploadStatus = null,
                        errorMessage = e.localizedMessage ?: "Failed to read selected file."
                    )
                }
            }
        }
    }

    fun saveConfigXml(xml: String): Result<StorageConfig> {
        return try {
            val parsed = configRepository.saveXml(xml)
            _uiState.update {
                it.copy(
                    config = parsed,
                    configXml = xml,
                    successMessage = "Storage XML configuration saved."
                )
            }
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun resetConfigToDefault(): String {
        val (xml, config) = configRepository.resetToDefault()
        _uiState.update {
            it.copy(
                config = config,
                configXml = xml,
                successMessage = "Reset to default storage_config.xml."
            )
        }
        return xml
    }

    fun importConfigFromUri(uri: Uri): Result<String> {
        return try {
            val (xml, config) = configRepository.importFromUri(uri)
            _uiState.update {
                it.copy(
                    config = config,
                    configXml = xml,
                    successMessage = "Imported storage configuration XML."
                )
            }
            Result.success(xml)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(errorMessage = e.localizedMessage ?: "Failed to import XML.")
            }
            Result.failure(e)
        }
    }

    fun exportConfigToUri(uri: Uri, xml: String) {
        try {
            configRepository.exportToUri(uri, xml)
            _uiState.update { it.copy(successMessage = "Exported storage_config.xml.") }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to export XML.") }
        }
    }

    fun clearBanners() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    private suspend fun onTokenAcquired(token: String) {
        accessToken = token
        _uiState.update {
            it.copy(
                isConnected = true,
                isAuthorizing = false,
                errorMessage = null,
                successMessage = if (pendingUpload == null) "Connected to Google Drive." else null
            )
        }
        val queued = pendingUpload
        if (queued != null) {
            pendingUpload = null
            performUpload(token, queued)
        }
    }

    private suspend fun uploadOrAuthenticate(prepared: PreparedUploadFile) {
        val token = accessToken
        if (token.isNullOrBlank()) {
            pendingUpload = prepared
            _uiState.update {
                it.copy(
                    isUploading = false,
                    uploadStatus = null
                )
            }
            connectGoogleDrive()
        } else {
            performUpload(token, prepared)
        }
    }

    private suspend fun performUpload(token: String, prepared: PreparedUploadFile) {
        val config = _uiState.value.config
        val now = LocalDateTime.now()

        _uiState.update {
            it.copy(
                isUploading = true,
                uploadStatus = "Resolving target folder...",
                errorMessage = null,
                successMessage = null
            )
        }

        try {
            val initialTarget = StoragePathResolver.resolve(
                config = config,
                mediaType = prepared.mediaType,
                timestamp = now
            )

            val folderId = driveClient.ensureFolderHierarchy(
                accessToken = token,
                folderSegments = initialTarget.folderSegments,
                onProgress = { msg ->
                    _uiState.update { it.copy(uploadStatus = msg) }
                }
            )

            _uiState.update { it.copy(uploadStatus = "Checking existing files...") }
            val existingEntries = driveClient.listFilesInFolder(token, folderId)
            val existingNames = existingEntries.map { it.name }.toSet()

            val finalTarget = StoragePathResolver.resolve(
                config = config,
                mediaType = prepared.mediaType,
                timestamp = now,
                existingFileNames = existingNames
            )

            val overwriteId = if (config.conflictStrategy == ConflictStrategy.OVERWRITE) {
                existingEntries.firstOrNull {
                    it.name.equals(finalTarget.fileName, ignoreCase = true)
                }?.id
            } else {
                null
            }

            _uiState.update { it.copy(uploadStatus = "Uploading ${finalTarget.fileName}...") }
            val result = driveClient.uploadFile(
                accessToken = token,
                folderId = folderId,
                folderPath = finalTarget.folderPath,
                fileName = finalTarget.fileName,
                mimeType = finalTarget.mediaType.mimeType,
                bytes = prepared.bytes,
                overwriteFileId = overwriteId
            )

            val item = UploadedItem(
                fileId = result.fileId,
                fileName = result.fileName,
                folderPath = result.folderPath,
                mediaType = finalTarget.mediaType,
                webViewLink = result.webViewLink,
                uploadedAt = now.format(DateTimeFormatter.ofPattern("HH:mm:ss"))
            )

            _uiState.update {
                it.copy(
                    isUploading = false,
                    uploadStatus = null,
                    successMessage = "Uploaded to ${result.folderPath}/${result.fileName}",
                    recentUploads = listOf(item) + it.recentUploads
                )
            }
        } catch (e: DriveUnauthorizedException) {
            accessToken = null
            pendingUpload = prepared
            _uiState.update {
                it.copy(
                    isConnected = false,
                    isUploading = false,
                    uploadStatus = null
                )
            }
            connectGoogleDrive()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isUploading = false,
                    uploadStatus = null,
                    errorMessage = e.localizedMessage ?: "Upload failed."
                )
            }
        }
    }
}
