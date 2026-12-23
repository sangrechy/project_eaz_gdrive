package com.eaz.gdrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eaz.gdrive.config.CameraOutputFormat
import com.eaz.gdrive.config.LinkTarget
import com.eaz.gdrive.config.MediaType
import com.eaz.gdrive.config.StoragePathResolver
import com.eaz.gdrive.ui.theme.LocalPortfolioColors
import kotlinx.coroutines.delay
import java.time.LocalDateTime

@Composable
fun HomeScreen(
    state: MainUiState,
    onSignIn: () -> Unit,
    onTakePhoto: () -> Unit,
    onChooseFiles: () -> Unit,
    onCameraFormatChange: (CameraOutputFormat) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onConfirmManualName: (String) -> Unit,
    onCancelManualName: () -> Unit,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    onDismissNotice: () -> Unit,
    onOpenLink: (String) -> Unit,
    onCopyLink: (String) -> Unit
) {
    val colors = LocalPortfolioColors.current
    val busy = state.isBusy

    val notice = state.notice
    LaunchedEffect(notice) {
        if (notice?.kind == NoticeKind.Success) {
            delay(4_000)
            onDismissNotice()
        }
    }

    val destination = remember(state.config, state.cameraFormat) {
        StoragePathResolver.resolve(state.config, state.cameraFormat.mediaType, LocalDateTime.now()).folderPath
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        ScreenHeader(title = "Eaz GDrive") {
            IconAction(Icons.Outlined.FolderOpen, "Browse Drive folder", onOpenBrowse)
            IconAction(Icons.Outlined.Settings, "Settings", onOpenSettings)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp)
        ) {
            item {
                AccountLine(state.account, onSignIn)
                Spacer(Modifier.height(16.dp))
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onTakePhoto,
                        enabled = !busy,
                        shape = ControlShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.textOnAccent,
                            disabledContainerColor = colors.accent.copy(alpha = 0.4f),
                            disabledContentColor = colors.textOnAccent.copy(alpha = 0.8f)
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Take photo", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onChooseFiles,
                        enabled = !busy,
                        shape = ControlShape,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textHeading),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderMuted),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Choose files", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                StatusArea(state, onRetry, onDiscard, onDismissNotice)
            }

            item {
                Spacer(Modifier.height(16.dp))
                Hairline()
                SettingRow(
                    title = "Camera saves as",
                    trailing = {
                        SegmentedControl(
                            options = CameraOutputFormat.entries.map { it.label },
                            selectedIndex = state.cameraFormat.ordinal,
                            onSelect = { onCameraFormatChange(CameraOutputFormat.entries[it]) },
                            enabled = !busy,
                            modifier = Modifier.width(128.dp)
                        )
                    }
                )
                Hairline()
                SettingRow(
                    title = "Uploads to",
                    subtitle = destination,
                    onClick = onOpenStorage,
                    trailing = {
                        Text("Change", style = MaterialTheme.typography.labelMedium, color = colors.accentText)
                    }
                )
                Hairline()
                Spacer(Modifier.height(24.dp))
                SectionLabel("Recent uploads")
                Spacer(Modifier.height(4.dp))
            }

            if (state.recent.isEmpty()) {
                item {
                    Text(
                        text = "Files you upload will be listed here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(state.recent, key = { it.id }) { record ->
                    val linkTag = if (record.linkTarget != LinkTarget.FILE) " · ${record.linkTarget.label}" else ""
                    val sharedTag = if (record.isShared) " · Shared" else ""
                    RecentRow(
                        name = record.name,
                        detail = "${record.folderPath} · ${formatUploadTime(record.uploadedAtMillis)}$linkTag$sharedTag",
                        isPdf = record.mediaType == MediaType.PDF,
                        onOpen = record.link?.let { link -> { onOpenLink(link) } },
                        onCopy = record.link?.let { link -> { onCopyLink(link) } }
                    )
                    Hairline()
                }
            }
        }
    }

    state.namingPrompt?.let { prompt ->
        ManualNameDialog(
            prompt = prompt,
            config = state.config,
            onConfirm = onConfirmManualName,
            onDismiss = onCancelManualName
        )
    }
}

@Composable
private fun ManualNameDialog(
    prompt: NamingPrompt,
    config: com.eaz.gdrive.config.StorageConfig,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalPortfolioColors.current
    var name by rememberSaveable { mutableStateOf("") }
    val now = remember { LocalDateTime.now() }
    val preview = remember(name, config, prompt) {
        StoragePathResolver.resolve(config, prompt.sampleMediaType, now, manualName = name).fullPath
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (prompt.fileCount > 1) "Name for ${prompt.fileCount} files" else "Name this upload")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("e.g. GatePass") },
                    singleLine = true,
                    shape = ControlShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.borderMuted,
                        cursorColor = colors.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = colors.textMuted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) {
                Text("Upload", color = colors.accentText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun AccountLine(account: AccountState, onSignIn: () -> Unit) {
    val colors = LocalPortfolioColors.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (account.isSignedIn) colors.success else colors.borderOutline)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = when {
                account.isAuthorizing -> "Signing in…"
                account.isSignedIn -> account.email ?: "Signed in to Google Drive"
                else -> "Not signed in to Google Drive"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!account.isSignedIn && !account.isAuthorizing) {
            TextButton(onClick = onSignIn) {
                Text("Sign in", style = MaterialTheme.typography.labelLarge, color = colors.accentText)
            }
        }
    }
}

@Composable
private fun StatusArea(
    state: MainUiState,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalPortfolioColors.current
    val upload = state.upload
    val notice = state.notice

    when {
        upload != null -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = upload.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                upload.fraction?.let {
                    Text(
                        text = "${(it * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                }
            }
            val barModifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
            if (upload.fraction != null) {
                LinearProgressIndicator(
                    progress = { upload.fraction },
                    modifier = barModifier,
                    color = colors.accent,
                    trackColor = colors.borderSubtle,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            } else {
                LinearProgressIndicator(
                    modifier = barModifier,
                    color = colors.accent,
                    trackColor = colors.borderSubtle
                )
            }
        }

        notice != null -> {
            val isError = notice.kind == NoticeKind.Error
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ControlShape)
                    .background(if (isError) colors.errorSoft else colors.successSoft)
                    .padding(start = 14.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = notice.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) colors.error else colors.success,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                )
                if (isError && state.failedCount > 0) {
                    TextButton(onClick = onRetry) {
                        Text("Retry", style = MaterialTheme.typography.labelMedium, color = colors.error)
                    }
                    TextButton(onClick = onDiscard) {
                        Text("Discard", style = MaterialTheme.typography.labelMedium, color = colors.error)
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text(
                            "Dismiss",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isError) colors.error else colors.success
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentRow(
    name: String,
    detail: String,
    isPdf: Boolean,
    onOpen: (() -> Unit)?,
    onCopy: (() -> Unit)?
) {
    val colors = LocalPortfolioColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isPdf) Icons.Outlined.Description else Icons.Outlined.Image,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textHeading,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onCopy != null) {
            IconAction(
                icon = Icons.Outlined.ContentCopy,
                contentDescription = "Copy Drive link",
                onClick = onCopy,
                tint = colors.textMuted
            )
        }
        if (onOpen != null) {
            IconAction(
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open in Google Drive",
                onClick = onOpen,
                tint = colors.textMuted
            )
        }
    }
}
