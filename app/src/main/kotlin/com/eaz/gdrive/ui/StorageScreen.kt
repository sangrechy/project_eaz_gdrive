package com.eaz.gdrive.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eaz.gdrive.config.AccessConfig
import com.eaz.gdrive.config.AccessRole
import com.eaz.gdrive.config.AccessTarget
import com.eaz.gdrive.config.AccessVisibility
import com.eaz.gdrive.config.FileNamingConfig
import com.eaz.gdrive.config.MediaType
import com.eaz.gdrive.config.StorageConfig
import com.eaz.gdrive.config.StorageConfigXmlCodec
import com.eaz.gdrive.config.StoragePathResolver
import com.eaz.gdrive.ui.theme.LocalPortfolioColors
import java.time.LocalDateTime

@Composable
fun StorageScreen(
    savedXml: String,
    onBack: () -> Unit,
    onSave: (String) -> Result<StorageConfig>,
    onReset: () -> String,
    onImport: () -> Unit,
    onExport: (String) -> Unit
) {
    val colors = LocalPortfolioColors.current
    var text by rememberSaveable { mutableStateOf(savedXml) }
    var feedback by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    // The text field follows the saved file when it changes from outside (import or reset).
    var lastSaved by rememberSaveable { mutableStateOf(savedXml) }
    if (savedXml != lastSaved) {
        lastSaved = savedXml
        text = savedXml
    }

    val dirty = text != savedXml
    val parsed = remember(text) { runCatching { StorageConfigXmlCodec.parse(text) } }
    val now = remember(text) { LocalDateTime.now() }

    val leave: () -> Unit = {
        if (dirty) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(onBack = leave)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding()
    ) {
        ScreenHeader(title = "Folder structure", onBack = leave)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Controls where files go in Google Drive, how they are named, and who can access them. " +
                    "Edit the XML below; changes apply to the next upload.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            // Live preview, or the reason the XML is not valid yet.
            parsed.fold(
                onSuccess = { config ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionLabel("Preview")
                        for (type in MediaType.entries) {
                            Text(
                                text = StoragePathResolver.resolve(config, type, now, manualName = "sample").fullPath,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.textPrimary
                            )
                        }
                        val accessDesc = if (config.access.visibility == AccessVisibility.PRIVATE) {
                            "Access: private"
                        } else {
                            "Access: ${config.access.visibility.xmlValue} (${config.access.role.xmlValue}) on ${config.access.target.xmlValue}"
                        }
                        val linkDesc = " · Returns: ${config.linkTarget.xmlValue} link"
                        val promptNote = if (config.requiresManualName()) " · prompts for {name}" else ""
                        Text(
                            text = accessDesc + linkDesc + promptNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                },
                onFailure = { error ->
                    Text(
                        text = error.message ?: "The XML is not valid.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ControlShape)
                            .background(colors.errorSoft)
                            .padding(12.dp)
                    )
                }
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Start from")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val base = parsed.getOrDefault(StorageConfig())
                    Preset("Date + Period") {
                        text = StorageConfigXmlCodec.serialize(
                            base.copy(folderLevels = listOf("{yyyy}-{MM}-{dd}_{day}", "{period}"))
                        )
                        feedback = null
                    }
                    Preset("Year / Month / Day") {
                        text = StorageConfigXmlCodec.serialize(
                            base.copy(folderLevels = listOf("{yyyy}", "{MMM}", "{dd}_{day}"))
                        )
                        feedback = null
                    }
                    Preset("Day only") {
                        text = StorageConfigXmlCodec.serialize(
                            base.copy(folderLevels = listOf("{day-full}"))
                        )
                        feedback = null
                    }
                    Preset("Manual name + Public") {
                        text = StorageConfigXmlCodec.serialize(
                            base.copy(
                                folderLevels = listOf("{yyyy}-{MM}-{dd}", "{period}"),
                                fileNaming = FileNamingConfig(
                                    photoPattern = "{name}_{yyyy}{MM}{dd}_{period}_{seq}",
                                    pdfPattern = "{name}_{yyyy}{MM}{dd}_{period}_{seq}",
                                    sequenceDigits = base.fileNaming.sequenceDigits
                                ),
                                access = AccessConfig(
                                    visibility = AccessVisibility.ANYONE,
                                    role = AccessRole.READER,
                                    target = AccessTarget.FILE
                                )
                            )
                        )
                        feedback = null
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    feedback = null
                },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = colors.textPrimary
                ),
                shape = ControlShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.bgSurface,
                    unfocusedContainerColor = colors.bgSurface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderMuted,
                    cursorColor = colors.accent
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp)
            )

            feedback?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.accentText)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        text = onReset()
                        feedback = "Restored the default structure."
                    },
                    shape = ControlShape,
                    border = BorderStroke(1.dp, colors.borderMuted),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Reset", style = MaterialTheme.typography.labelLarge) }

                Button(
                    onClick = {
                        onSave(text).fold(
                            onSuccess = { feedback = "Saved." },
                            onFailure = { feedback = it.message ?: "Could not save." }
                        )
                    },
                    enabled = dirty && parsed.isSuccess,
                    shape = ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.textOnAccent
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Save", style = MaterialTheme.typography.labelLarge) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onImport) {
                    Text("Import XML", style = MaterialTheme.typography.labelLarge, color = colors.accentText)
                }
                TextButton(onClick = { onExport(text) }, enabled = parsed.isSuccess) {
                    Text("Export XML", style = MaterialTheme.typography.labelLarge, color = colors.accentText)
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to the folder structure have not been saved.") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onBack() }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") }
            }
        )
    }
}

@Composable
private fun Preset(label: String, onApply: () -> Unit) {
    val colors = LocalPortfolioColors.current
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(ControlShape)
            .border(1.dp, colors.borderMuted, ControlShape)
            .clickable(role = Role.Button, onClick = onApply)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
    }
}
