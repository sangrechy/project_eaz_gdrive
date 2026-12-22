package com.eaz.gatedrive.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eaz.gatedrive.config.CameraOutputFormat
import com.eaz.gatedrive.config.MediaType
import com.eaz.gatedrive.config.StoragePathResolver
import com.eaz.gatedrive.ui.theme.LocalPortfolioColors
import java.time.LocalDateTime

@Composable
fun HomeScreen(
    uiState: GateDriveUiState,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onConnectDrive: () -> Unit,
    onDisconnectDrive: () -> Unit,
    onTakePhoto: () -> Unit,
    onUploadFile: () -> Unit,
    onCameraFormatChange: (CameraOutputFormat) -> Unit,
    onOpenSettings: () -> Unit,
    onClearBanners: () -> Unit
) {
    val colors = LocalPortfolioColors.current
    val context = LocalContext.current

    val previewTarget = remember(uiState.config) {
        StoragePathResolver.resolve(
            config = uiState.config,
            mediaType = uiState.config.cameraOutputFormat.mediaType,
            timestamp = LocalDateTime.now()
        )
    }

    Scaffold(
        containerColor = colors.bgCanvas,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgCanvas)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Eaz GDrive",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textHeading
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderSquareButton(
                            onClick = onToggleTheme,
                            contentDescription = "Toggle theme"
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = "Toggle theme",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        HeaderSquareButton(
                            onClick = onOpenSettings,
                            contentDescription = "Settings"
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Connection status bar
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.bgSurface,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (uiState.isAuthorizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (uiState.isConnected) colors.success else colors.borderOutline)
                                )
                            }
                            Column {
                                Text(
                                    text = when {
                                        uiState.isAuthorizing -> "Connecting to Google Drive..."
                                        uiState.isConnected -> "Google Drive Connected"
                                        else -> "Google Drive Not Connected"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textHeading
                                )
                                Text(
                                    text = if (uiState.isConnected) "Ready to auto-upload" else "Sign in to upload files",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (uiState.isConnected) onDisconnectDrive() else onConnectDrive()
                            },
                            enabled = !uiState.isAuthorizing,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, colors.borderMuted),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = if (uiState.isConnected) "Disconnect" else "Connect",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Upload progress banner
            if (uiState.isUploading) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = uiState.uploadStatus ?: "Uploading...",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.accentText
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                                color = colors.accent,
                                trackColor = colors.borderSubtle
                            )
                        }
                    }
                }
            }

            // Error banner
            uiState.errorMessage?.let { error ->
                item {
                    StatusBanner(
                        message = error,
                        containerColor = colors.errorSoft,
                        borderColor = colors.error.copy(alpha = 0.3f),
                        contentColor = colors.error,
                        icon = Icons.Outlined.ErrorOutline,
                        onDismiss = onClearBanners
                    )
                }
            }

            // Success banner
            uiState.successMessage?.let { success ->
                item {
                    StatusBanner(
                        message = success,
                        containerColor = colors.successSoft,
                        borderColor = colors.success.copy(alpha = 0.3f),
                        contentColor = colors.success,
                        icon = Icons.Outlined.CheckCircle,
                        onDismiss = onClearBanners
                    )
                }
            }

            // Primary actions: Take Photo & Upload File
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onTakePhoto,
                        enabled = !uiState.isUploading,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.textOnAccent,
                            disabledContainerColor = colors.accent.copy(alpha = 0.45f),
                            disabledContentColor = colors.textOnAccent.copy(alpha = 0.7f)
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                        contentPadding = PaddingValues(vertical = 22.dp, horizontal = 12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "Take Photo",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onUploadFile,
                        enabled = !uiState.isUploading,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.bgSurface,
                            contentColor = colors.textHeading
                        ),
                        border = BorderStroke(1.dp, colors.borderMuted),
                        contentPadding = PaddingValues(vertical = 22.dp, horizontal = 12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "Upload File",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Capture format toggle + quiet destination indicator
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.bgSurface,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Camera Save Format",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SegmentedPill(
                                    label = "JPG",
                                    selected = uiState.config.cameraOutputFormat == CameraOutputFormat.JPG,
                                    onClick = { onCameraFormatChange(CameraOutputFormat.JPG) }
                                )
                                SegmentedPill(
                                    label = "PDF",
                                    selected = uiState.config.cameraOutputFormat == CameraOutputFormat.PDF,
                                    onClick = { onCameraFormatChange(CameraOutputFormat.PDF) }
                                )
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenSettings),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${previewTarget.folderPath}/",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Customize",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accentText
                            )
                        }
                    }
                }
            }

            // Recent uploads section
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "RECENT UPLOADS",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    letterSpacing = 0.8.sp
                )
            }

            if (uiState.recentUploads.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.bgSurface2,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No uploads yet this session. Capture a photo or choose a file to upload.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(uiState.recentUploads, key = { it.fileId + it.uploadedAt }) { item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.bgSurface,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(colors.bgSurface2)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (item.mediaType == MediaType.PDF) {
                                        Icons.Outlined.Description
                                    } else {
                                        Icons.Outlined.Image
                                    },
                                    contentDescription = null,
                                    tint = colors.accentText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textHeading,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.folderPath} · ${item.uploadedAt}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            item.webViewLink?.let { link ->
                                HeaderSquareButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                        }
                                    },
                                    contentDescription = "Open in Google Drive"
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open in Google Drive",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HeaderSquareButton(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit
) {
    val colors = LocalPortfolioColors.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.bgSurface)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(7.dp))
            .clickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun SegmentedPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPortfolioColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent.copy(alpha = 0.35f) else colors.borderSubtle,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.accentText else colors.textSecondary
        )
    }
}

@Composable
private fun StatusBanner(
    message: String,
    containerColor: Color,
    borderColor: Color,
    contentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Dismiss",
                tint = contentColor,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onDismiss)
            )
        }
    }
}
