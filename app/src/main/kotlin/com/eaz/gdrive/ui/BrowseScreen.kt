package com.eaz.gdrive.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eaz.gdrive.drive.DriveBrowseEntry
import com.eaz.gdrive.ui.theme.LocalPortfolioColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun BrowseScreen(
    browse: BrowseState,
    rootFolderName: String,
    onBackToHome: () -> Unit,
    onOpenFolder: (DriveBrowseEntry) -> Unit,
    onNavigateToCrumb: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenLink: (String) -> Unit,
    onCopyLink: (String) -> Unit
) {
    val colors = LocalPortfolioColors.current
    val current = browse.path.lastOrNull()
    val title = current?.name ?: rootFolderName

    val navigateBack: () -> Unit = {
        if (browse.path.size > 1) {
            onNavigateToCrumb(browse.path.lastIndex - 1)
        } else {
            onBackToHome()
        }
    }
    BackHandler(onBack = navigateBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        ScreenHeader(title = title, onBack = navigateBack) {
            current?.link?.let { link ->
                IconAction(
                    icon = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy folder link",
                    onClick = { onCopyLink(link) }
                )
            }
            IconAction(
                icon = Icons.Outlined.Refresh,
                contentDescription = "Refresh",
                onClick = onRefresh,
                enabled = !browse.isLoading
            )
        }

        if (browse.path.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ScreenPadding, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                browse.path.forEachIndexed { index, crumb ->
                    val isLast = index == browse.path.lastIndex
                    Text(
                        text = crumb.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isLast) colors.textHeading else colors.accentText,
                        modifier = Modifier
                            .then(
                                if (!isLast) Modifier.clickable(role = Role.Button) { onNavigateToCrumb(index) }
                                else Modifier
                            )
                            .padding(vertical = 4.dp)
                    )
                    if (!isLast) {
                        Text(
                            text = " / ",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }

        if (browse.isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = colors.accent,
                trackColor = colors.borderSubtle
            )
        } else {
            Hairline()
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 12.dp)
        ) {
            browse.error?.let { err ->
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ControlShape)
                            .background(colors.errorSoft)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = colors.error)
                        TextButton(onClick = onRefresh) {
                            Text("Try again", style = MaterialTheme.typography.labelMedium, color = colors.error)
                        }
                    }
                }
            }

            if (!browse.isLoading && browse.error == null && browse.entries.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (browse.path.isEmpty()) {
                                "Folder '$rootFolderName' does not exist in Drive yet."
                            } else {
                                "This folder is empty."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }

            items(browse.entries, key = { it.id }) { entry ->
                BrowseEntryRow(
                    entry = entry,
                    onClick = {
                        if (entry.isFolder) {
                            onOpenFolder(entry)
                        } else {
                            entry.webViewLink?.let(onOpenLink)
                        }
                    },
                    onCopy = entry.webViewLink?.let { link -> { onCopyLink(link) } },
                    onOpenExternal = if (!entry.isFolder) entry.webViewLink?.let { link -> { onOpenLink(link) } } else null
                )
                Hairline()
            }
        }
    }
}

@Composable
private fun BrowseEntryRow(
    entry: DriveBrowseEntry,
    onClick: () -> Unit,
    onCopy: (() -> Unit)?,
    onOpenExternal: (() -> Unit)?
) {
    val colors = LocalPortfolioColors.current
    val icon = when {
        entry.isFolder -> Icons.Outlined.Folder
        entry.mimeType == "application/pdf" -> Icons.Outlined.Description
        entry.mimeType.startsWith("image/") -> Icons.Outlined.Image
        else -> Icons.Outlined.InsertDriveFile
    }
    val subtitle = buildString {
        append(
            when {
                entry.isFolder -> "Folder"
                entry.mimeType == "application/pdf" -> "PDF"
                entry.mimeType.startsWith("image/") -> "Photo"
                else -> "File"
            }
        )
        entry.modifiedTime?.let(::formatDriveTimestamp)?.let {
            append(" · ")
            append(it)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (entry.isFolder) colors.accentText else colors.textMuted,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textHeading,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onCopy != null) {
            IconAction(
                icon = Icons.Outlined.ContentCopy,
                contentDescription = "Copy link",
                onClick = onCopy,
                tint = colors.textMuted
            )
        }
        if (entry.isFolder) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        } else if (onOpenExternal != null) {
            IconAction(
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open in Google Drive",
                onClick = onOpenExternal,
                tint = colors.textMuted
            )
        }
    }
}

private fun formatDriveTimestamp(iso: String): String? = runCatching {
    val instant = Instant.parse(iso)
    val zoned = instant.atZone(ZoneId.systemDefault())
    zoned.format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
}.getOrNull()
