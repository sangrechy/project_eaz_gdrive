package com.eaz.gatedrive.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eaz.gatedrive.config.MediaType
import com.eaz.gatedrive.config.StorageConfig
import com.eaz.gatedrive.config.StorageConfigXmlCodec
import com.eaz.gatedrive.config.StoragePathResolver
import com.eaz.gatedrive.ui.theme.LocalPortfolioColors
import com.eaz.gatedrive.ui.theme.ThemeMode
import java.time.LocalDateTime

@Composable
fun SettingsScreen(
    uiState: GateDriveUiState,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onConnectDrive: () -> Unit,
    onDisconnectDrive: () -> Unit,
    onSaveXml: (String) -> Result<StorageConfig>,
    onResetDefault: () -> String,
    onImportXml: () -> Unit,
    onExportXml: (String) -> Unit
) {
    val colors = LocalPortfolioColors.current
    var editorText by remember { mutableStateOf(uiState.configXml) }
    var saveFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.configXml) {
        editorText = uiState.configXml
    }

    val parseResult = remember(editorText) {
        runCatching { StorageConfigXmlCodec.parse(editorText) }
    }
    val now = remember { LocalDateTime.now() }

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
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeaderSquareButton(
                        onClick = onBack,
                        contentDescription = "Back"
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textHeading
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Appearance section
            SettingsSectionHeader("APPEARANCE")
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.bgSurface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Theme",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textHeading
                        )
                        Text(
                            text = "Paper & Ink / Flat Carbon",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SegmentedPill(
                            label = "Auto",
                            selected = uiState.themeMode == ThemeMode.SYSTEM,
                            onClick = { onThemeModeChange(ThemeMode.SYSTEM) }
                        )
                        SegmentedPill(
                            label = "Light",
                            selected = uiState.themeMode == ThemeMode.LIGHT,
                            onClick = { onThemeModeChange(ThemeMode.LIGHT) }
                        )
                        SegmentedPill(
                            label = "Dark",
                            selected = uiState.themeMode == ThemeMode.DARK,
                            onClick = { onThemeModeChange(ThemeMode.DARK) }
                        )
                    }
                }
            }

            // 2. Google Drive Account section
            SettingsSectionHeader("GOOGLE DRIVE")
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.bgSurface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.isConnected) "Connected" else "Not Connected",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textHeading
                        )
                        Text(
                            text = "OAuth2 Drive API v3",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (uiState.isConnected) onDisconnectDrive() else onConnectDrive()
                        },
                        enabled = !uiState.isAuthorizing,
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.dp, colors.borderMuted),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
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

            // 3. Storage Organization (XML) section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsSectionHeader("STORAGE ORGANIZATION (XML)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeaderSquareButton(
                        onClick = onImportXml,
                        contentDescription = "Import XML"
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = "Import XML",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    HeaderSquareButton(
                        onClick = { onExportXml(editorText) },
                        contentDescription = "Export XML"
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = "Export XML",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Live preview or validation error
            parseResult.fold(
                onSuccess = { parsed ->
                    val photoTarget = StoragePathResolver.resolve(parsed, MediaType.PHOTO, now)
                    val pdfTarget = StoragePathResolver.resolve(parsed, MediaType.PDF, now)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.bgSurface2,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Live Path Preview",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textHeading
                            )
                            Text(
                                text = "JPG → ${photoTarget.fullPath}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "PDF → ${pdfTarget.fullPath}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = colors.textSecondary
                            )
                        }
                    }
                },
                onFailure = { error ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.errorSoft,
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "XML Error: ${error.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            )

            // Quick presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentedPill(
                    label = "gate / YYYY-MM-DD",
                    selected = false,
                    onClick = {
                        editorText = StorageConfigXmlCodec.serialize(
                            StorageConfig(
                                rootFolder = "gate",
                                folderLevels = listOf("{yyyy}-{MM}-{dd}")
                            )
                        )
                        saveFeedback = null
                    }
                )
                SegmentedPill(
                    label = "uploads / YYYY / MM / DD",
                    selected = false,
                    onClick = {
                        editorText = StorageConfigXmlCodec.serialize(
                            StorageConfig(
                                rootFolder = "uploads",
                                folderLevels = listOf("{yyyy}", "{MM}", "{dd}")
                            )
                        )
                        saveFeedback = null
                    }
                )
                SegmentedPill(
                    label = "gate / YYYY-MM-DD / type",
                    selected = false,
                    onClick = {
                        editorText = StorageConfigXmlCodec.serialize(
                            StorageConfig(
                                rootFolder = "gate",
                                folderLevels = listOf("{yyyy}-{MM}-{dd}", "{type}")
                            )
                        )
                        saveFeedback = null
                    }
                )
            }

            // Raw XML Editor
            OutlinedTextField(
                value = editorText,
                onValueChange = {
                    editorText = it
                    saveFeedback = null
                },
                label = { Text("storage_config.xml") },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = colors.textPrimary
                ),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.bgSurface,
                    unfocusedContainerColor = colors.bgSurface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedLabelColor = colors.accentText,
                    unfocusedLabelColor = colors.textMuted
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 280.dp)
            )

            saveFeedback?.let { feedback ->
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accentText
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        editorText = onResetDefault()
                        saveFeedback = "Restored default storage_config.xml"
                    },
                    shape = RoundedCornerShape(7.dp),
                    border = BorderStroke(1.dp, colors.borderMuted),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset", color = colors.textPrimary)
                }

                Button(
                    onClick = {
                        onSaveXml(editorText).fold(
                            onSuccess = {
                                saveFeedback = "Saved! Uploads will now use this layout."
                            },
                            onFailure = {
                                saveFeedback = "Cannot save: ${it.message}"
                            }
                        )
                    },
                    enabled = parseResult.isSuccess,
                    shape = RoundedCornerShape(7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.textOnAccent
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save XML")
                }
            }

            Text(
                text = "Placeholders: {yyyy} {MM} {dd} {HH} {mm} {ss} {type} {ext} {seq}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = colors.textMuted
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    val colors = LocalPortfolioColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = colors.textMuted,
        letterSpacing = 0.8.sp
    )
}
