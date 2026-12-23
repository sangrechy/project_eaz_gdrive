package com.eaz.gdrive.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eaz.gdrive.config.CameraOutputFormat
import com.eaz.gdrive.config.MediaType
import com.eaz.gdrive.config.StorageConfig
import com.eaz.gdrive.config.StorageConfigRepository
import com.eaz.gdrive.data.AppPreferences
import com.eaz.gdrive.data.RecentUploadsStore
import com.eaz.gdrive.data.UploadRecord
import com.eaz.gdrive.drive.DriveApiException
import com.eaz.gdrive.drive.DriveAuthResult
import com.eaz.gdrive.drive.DriveBrowseEntry
import com.eaz.gdrive.drive.DriveUnauthorizedException
import com.eaz.gdrive.drive.GoogleDriveAuthManager
import com.eaz.gdrive.drive.GoogleDriveClient
import com.eaz.gdrive.drive.UploadService
import com.eaz.gdrive.media.MediaProcessor
import com.eaz.gdrive.media.PreparedUpload
import com.eaz.gdrive.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class AccountState(
    val isSignedIn: Boolean = false,
    val email: String? = null,
    val isAuthorizing: Boolean = false
)

data class UploadProgress(val message: String, val fraction: Float? = null)

data class NamingPrompt(val fileCount: Int, val sampleMediaType: MediaType)

data class BrowseCrumb(val id: String, val name: String, val link: String)

data class BrowseState(
    val path: List<BrowseCrumb> = emptyList(),
    val entries: List<DriveBrowseEntry> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

enum class NoticeKind { Success, Error }

data class Notice(val text: String, val kind: NoticeKind)

data class MainUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val cameraFormat: CameraOutputFormat = CameraOutputFormat.JPG,
    val account: AccountState = AccountState(),
    val config: StorageConfig = StorageConfig(),
    val configXml: String = "",
    val upload: UploadProgress? = null,
    val namingPrompt: NamingPrompt? = null,
    val notice: Notice? = null,
    /** Files that failed to upload and are kept so they can be retried. */
    val failedCount: Int = 0,
    val recent: List<UploadRecord> = emptyList(),
    val browse: BrowseState = BrowseState()
) {
    val isBusy: Boolean get() = upload != null || account.isAuthorizing
}

sealed interface MainEvent {
    data class LaunchAuthConsent(val pendingIntent: PendingIntent) : MainEvent
}

private data class QueuedUpload(
    val prepared: PreparedUpload,
    val manualName: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val recentStore = RecentUploadsStore(application)
    private val configRepository = StorageConfigRepository(application)
    private val authManager = GoogleDriveAuthManager(application)
    private val uploadService = UploadService(GoogleDriveClient())

    /** Only one capture/upload job runs at a time, so folders are never created twice. */
    private val jobMutex = Mutex()
    private var browseJob: Job? = null
    private var accessToken: String? = null
    private var awaitingSignIn: List<QueuedUpload>? = null
    private var awaitingBrowseSignIn: Boolean = false
    private var awaitingManualName: Pair<List<PreparedUpload>, String?>? = null
    private val failed = mutableListOf<QueuedUpload>()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = Channel<MainEvent>(Channel.BUFFERED)
    val events: Flow<MainEvent> = _events.receiveAsFlow()

    init {
        val (xml, config) = configRepository.load()
        _uiState.value = MainUiState(
            themeMode = prefs.themeMode,
            cameraFormat = prefs.cameraFormat,
            config = config,
            configXml = xml,
            recent = recentStore.load()
        )
        viewModelScope.launch(Dispatchers.IO) { MediaProcessor.pruneCache(application) }
        if (prefs.wasSignedIn) {
            viewModelScope.launch {
                val result = authManager.authorize()
                if (result is DriveAuthResult.Authorized) applyAuthorized(result)
            }
        }
    }

    // region Preferences

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setCameraFormat(format: CameraOutputFormat) {
        prefs.cameraFormat = format
        _uiState.update { it.copy(cameraFormat = format) }
    }

    // endregion

    // region Account

    fun signIn() {
        if (_uiState.value.account.isAuthorizing) return
        viewModelScope.launch {
            val result = ensureToken(force = true)
            if (result is TokenResult.Failed) showNotice(result.message, NoticeKind.Error)
        }
    }

    fun signOut() {
        if (_uiState.value.isBusy) return
        browseJob?.cancel()
        accessToken = null
        uploadService.clearCache()
        prefs.wasSignedIn = false
        _uiState.update { it.copy(account = AccountState(), browse = BrowseState()) }
    }

    fun onAuthConsentResult(data: Intent?) {
        when (val result = authManager.parseConsentResult(data)) {
            is DriveAuthResult.Authorized -> {
                applyAuthorized(result)
                val queued = awaitingSignIn
                awaitingSignIn = null
                if (queued != null) launchJob { process(queued) }
                if (awaitingBrowseSignIn) {
                    awaitingBrowseSignIn = false
                    refreshBrowse()
                }
            }
            else -> {
                val message = (result as? DriveAuthResult.Error)?.message ?: "Sign-in was cancelled."
                awaitingSignIn?.let { failed.addAll(it) }
                awaitingSignIn = null
                val wasBrowse = awaitingBrowseSignIn
                awaitingBrowseSignIn = false
                _uiState.update {
                    it.copy(
                        account = it.account.copy(isAuthorizing = false),
                        failedCount = failed.size,
                        notice = if (!wasBrowse) Notice(message, NoticeKind.Error) else it.notice,
                        browse = if (wasBrowse) it.browse.copy(isLoading = false, error = message) else it.browse
                    )
                }
            }
        }
    }

    private fun applyAuthorized(result: DriveAuthResult.Authorized) {
        accessToken = result.accessToken
        prefs.wasSignedIn = true
        _uiState.update {
            it.copy(account = AccountState(isSignedIn = true, email = result.email ?: it.account.email))
        }
    }

    private sealed interface TokenResult {
        data class Ready(val token: String) : TokenResult
        data object WaitingForUser : TokenResult
        data class Failed(val message: String) : TokenResult
    }

    private suspend fun ensureToken(force: Boolean): TokenResult {
        if (!force) accessToken?.let { return TokenResult.Ready(it) }
        _uiState.update { it.copy(account = it.account.copy(isAuthorizing = true)) }
        return when (val result = authManager.authorize()) {
            is DriveAuthResult.Authorized -> {
                applyAuthorized(result)
                TokenResult.Ready(result.accessToken)
            }
            is DriveAuthResult.NeedsResolution -> {
                _events.send(MainEvent.LaunchAuthConsent(result.pendingIntent))
                TokenResult.WaitingForUser
            }
            is DriveAuthResult.Error -> {
                _uiState.update { it.copy(account = it.account.copy(isAuthorizing = false)) }
                TokenResult.Failed(result.message)
            }
            DriveAuthResult.Cancelled -> {
                _uiState.update { it.copy(account = it.account.copy(isAuthorizing = false)) }
                TokenResult.Failed("Sign-in was cancelled.")
            }
        }
    }

    // endregion

    // region Capture and upload

    fun onPhotoCaptured(photo: File) = launchJob {
        setProgress("Preparing photo")
        val prepared = try {
            MediaProcessor.fromCapture(getApplication(), photo, _uiState.value.cameraFormat)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            photo.delete()
            finishWithError(describe(e))
            return@launchJob
        }
        dispatchPrepared(listOf(prepared), skippedReason = null)
    }

    fun onFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        launchJob {
            val prepared = mutableListOf<PreparedUpload>()
            var skipped: String? = null
            uris.forEachIndexed { index, uri ->
                setProgress(if (uris.size > 1) "Reading file ${index + 1} of ${uris.size}" else "Reading file")
                try {
                    prepared += MediaProcessor.fromPicked(getApplication(), uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    skipped = skipped ?: describe(e)
                }
            }
            if (prepared.isEmpty()) {
                finishWithError(skipped ?: "Nothing could be read.")
                return@launchJob
            }
            dispatchPrepared(prepared, skippedReason = skipped)
        }
    }

    private suspend fun dispatchPrepared(prepared: List<PreparedUpload>, skippedReason: String?) {
        val config = _uiState.value.config
        if (config.requiresManualName(prepared.map { it.mediaType })) {
            awaitingManualName = prepared to skippedReason
            _uiState.update {
                it.copy(
                    upload = null,
                    namingPrompt = NamingPrompt(prepared.size, prepared.first().mediaType)
                )
            }
            return
        }
        process(prepared.map { QueuedUpload(it) }, skippedReason = skippedReason)
    }

    fun confirmManualName(rawName: String) {
        val pending = awaitingManualName ?: return
        awaitingManualName = null
        _uiState.update { it.copy(namingPrompt = null) }
        val clean = rawName.trim().takeIf { it.isNotEmpty() }
        val queued = pending.first.map { QueuedUpload(it, manualName = clean) }
        launchJob { process(queued, skippedReason = pending.second) }
    }

    fun cancelManualName() {
        val pending = awaitingManualName
        awaitingManualName = null
        pending?.first?.forEach { it.file.delete() }
        _uiState.update { it.copy(namingPrompt = null) }
    }

    fun retryFailed() {
        if (failed.isEmpty() || _uiState.value.isBusy) return
        val items = failed.toList()
        failed.clear()
        _uiState.update { it.copy(failedCount = 0, notice = null) }
        launchJob { process(items) }
    }

    fun discardFailed() {
        failed.forEach { it.prepared.file.delete() }
        failed.clear()
        _uiState.update { it.copy(failedCount = 0, notice = null) }
    }

    private fun launchJob(block: suspend () -> Unit) {
        viewModelScope.launch {
            jobMutex.withLock {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    finishWithError(describe(e))
                }
            }
        }
    }

    private sealed interface Outcome {
        data object Done : Outcome
        data object NeedsSignIn : Outcome
        data class Failed(val message: String) : Outcome
    }

    private suspend fun process(items: List<QueuedUpload>, skippedReason: String? = null) {
        var succeeded = 0
        var firstError: String? = null
        var lastFolder = ""

        for ((index, item) in items.withIndex()) {
            val prefix = if (items.size > 1) "${index + 1} of ${items.size} · " else ""
            setProgress(prefix + "Connecting")
            when (val outcome = uploadOne(item, prefix)) {
                is Outcome.Done -> {
                    succeeded++
                    lastFolder = _uiState.value.recent.firstOrNull()?.folderPath.orEmpty()
                }
                is Outcome.NeedsSignIn -> {
                    awaitingSignIn = items.drop(index)
                    _uiState.update { it.copy(upload = null, failedCount = failed.size) }
                    return
                }
                is Outcome.Failed -> {
                    failed += item
                    firstError = firstError ?: outcome.message
                }
            }
        }

        val notice = when {
            failed.isNotEmpty() -> {
                val head = if (succeeded > 0) "$succeeded uploaded, ${failed.size} failed. " else ""
                Notice(head + (firstError ?: "${failed.size} file(s) are still waiting to upload."), NoticeKind.Error)
            }
            skippedReason != null ->
                Notice("$succeeded uploaded. Skipped a file: $skippedReason", NoticeKind.Error)
            succeeded == 1 -> Notice("Uploaded to $lastFolder", NoticeKind.Success)
            else -> Notice("$succeeded files uploaded to $lastFolder", NoticeKind.Success)
        }
        _uiState.update { it.copy(upload = null, notice = notice, failedCount = failed.size) }
    }

    private suspend fun uploadOne(item: QueuedUpload, prefix: String): Outcome {
        var forceRefresh = false
        repeat(2) {
            val token = when (val result = ensureToken(forceRefresh)) {
                is TokenResult.Ready -> result.token
                TokenResult.WaitingForUser -> return Outcome.NeedsSignIn
                is TokenResult.Failed -> return Outcome.Failed(result.message)
            }
            try {
                val record = uploadService.upload(
                    token = token,
                    item = item.prepared,
                    config = _uiState.value.config,
                    manualName = item.manualName,
                    userEmail = _uiState.value.account.email,
                    onStatus = { setProgress(prefix + it) },
                    onProgress = { fraction ->
                        _uiState.update { s -> s.upload?.let { s.copy(upload = it.copy(fraction = fraction)) } ?: s }
                    }
                )
                item.prepared.file.delete()
                recordUpload(record)
                return Outcome.Done
            } catch (e: DriveUnauthorizedException) {
                // The token expired or was revoked. Fetch a fresh one and retry this file once.
                accessToken = null
                forceRefresh = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Outcome.Failed(describe(e))
            }
        }
        return Outcome.Failed("Google rejected the sign-in. Please sign in again.")
    }

    private fun recordUpload(record: UploadRecord) {
        val updated = (listOf(record) + _uiState.value.recent).take(RecentUploadsStore.MAX_ITEMS)
        recentStore.save(updated)
        _uiState.update { it.copy(recent = updated) }
    }

    private fun setProgress(message: String) {
        _uiState.update { it.copy(upload = UploadProgress(message), notice = null) }
    }

    private fun finishWithError(message: String) {
        _uiState.update {
            it.copy(upload = null, notice = Notice(message, NoticeKind.Error), failedCount = failed.size)
        }
    }

    private fun describe(e: Exception): String = when (e) {
        is UnknownHostException, is ConnectException -> "No internet connection."
        is SocketTimeoutException -> "The connection timed out."
        is DriveApiException -> e.message ?: "Google Drive returned an error."
        else -> e.localizedMessage ?: "Something went wrong."
    }

    // endregion

    // region Storage configuration

    fun saveConfigXml(xml: String): Result<StorageConfig> = runCatching { configRepository.save(xml) }
        .onSuccess { config -> _uiState.update { it.copy(config = config, configXml = xml) } }

    fun resetConfig(): String {
        val (xml, config) = configRepository.resetToDefault()
        _uiState.update { it.copy(config = config, configXml = xml) }
        return xml
    }

    fun importConfig(uri: Uri): Result<String> = runCatching { configRepository.importFrom(uri) }
        .map { (xml, config) ->
            _uiState.update { it.copy(config = config, configXml = xml) }
            xml
        }
        .onFailure { showNotice(it.localizedMessage ?: "Could not import that file.", NoticeKind.Error) }

    fun exportConfig(uri: Uri, xml: String) {
        runCatching { configRepository.exportTo(uri, xml) }
            .onSuccess { showNotice("Configuration exported.", NoticeKind.Success) }
            .onFailure { showNotice(it.localizedMessage ?: "Could not export the file.", NoticeKind.Error) }
    }

    // endregion

    // region Drive browser

    fun openRootBrowse() {
        _uiState.update { it.copy(browse = BrowseState(isLoading = true)) }
        loadBrowse(targetPath = emptyList())
    }

    fun openBrowseFolder(entry: DriveBrowseEntry) {
        if (!entry.isFolder) return
        val link = entry.webViewLink ?: "https://drive.google.com/drive/folders/${entry.id}"
        val nextPath = _uiState.value.browse.path + BrowseCrumb(entry.id, entry.name, link)
        loadBrowse(targetPath = nextPath)
    }

    fun navigateBrowseTo(index: Int) {
        val current = _uiState.value.browse.path
        if (index !in current.indices) return
        loadBrowse(targetPath = current.take(index + 1))
    }

    fun refreshBrowse() {
        loadBrowse(targetPath = _uiState.value.browse.path)
    }

    private fun loadBrowse(targetPath: List<BrowseCrumb>) {
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            _uiState.update {
                it.copy(browse = it.browse.copy(path = targetPath, isLoading = true, error = null))
            }
            var forceRefresh = false
            repeat(2) {
                val token = when (val result = ensureToken(forceRefresh)) {
                    is TokenResult.Ready -> result.token
                    TokenResult.WaitingForUser -> {
                        awaitingBrowseSignIn = true
                        return@launch
                    }
                    is TokenResult.Failed -> {
                        _uiState.update {
                            it.copy(browse = it.browse.copy(isLoading = false, error = result.message))
                        }
                        return@launch
                    }
                }
                try {
                    val resolvedPath = if (targetPath.isEmpty()) {
                        val (rootName, rootRef) = uploadService.findRootFolder(token, _uiState.value.config)
                        if (rootRef == null) {
                            _uiState.update {
                                it.copy(
                                    browse = BrowseState(
                                        path = emptyList(),
                                        entries = emptyList(),
                                        isLoading = false,
                                        error = null
                                    )
                                )
                            }
                            return@launch
                        }
                        listOf(BrowseCrumb(rootRef.id, rootName, rootRef.webViewLink))
                    } else {
                        targetPath
                    }

                    val entries = uploadService.listFolderContents(token, resolvedPath.last().id)
                    _uiState.update {
                        it.copy(
                            browse = BrowseState(
                                path = resolvedPath,
                                entries = entries,
                                isLoading = false,
                                error = null
                            )
                        )
                    }
                    return@launch
                } catch (e: DriveUnauthorizedException) {
                    accessToken = null
                    forceRefresh = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(browse = it.browse.copy(isLoading = false, error = describe(e)))
                    }
                    return@launch
                }
            }
            _uiState.update {
                it.copy(browse = it.browse.copy(isLoading = false, error = "Google rejected the sign-in. Please sign in again."))
            }
        }
    }

    // endregion

    fun showNotice(text: String, kind: NoticeKind) {
        _uiState.update { it.copy(notice = Notice(text, kind)) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
