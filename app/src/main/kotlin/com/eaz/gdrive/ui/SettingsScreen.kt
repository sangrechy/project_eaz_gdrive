package com.eaz.gdrive.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eaz.gdrive.ui.theme.LocalPortfolioColors
import com.eaz.gdrive.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onOpenStorage: () -> Unit
) {
    val colors = LocalPortfolioColors.current
    val context = LocalContext.current
    val version = remember { appVersion(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        ScreenHeader(title = "Settings", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp)
        ) {
            SectionLabel("Account")
            Spacer(Modifier.height(4.dp))
            Hairline()
            SettingRow(
                title = "Google Drive",
                subtitle = when {
                    state.account.isSignedIn -> state.account.email ?: "Signed in"
                    state.account.isAuthorizing -> "Signing in…"
                    else -> "Not signed in"
                },
                trailing = {
                    if (state.account.isSignedIn) {
                        TextButton(onClick = onSignOut, enabled = !state.isBusy) {
                            Text("Sign out", style = MaterialTheme.typography.labelLarge, color = colors.accentText)
                        }
                    } else {
                        TextButton(onClick = onSignIn, enabled = !state.account.isAuthorizing) {
                            Text("Sign in", style = MaterialTheme.typography.labelLarge, color = colors.accentText)
                        }
                    }
                }
            )
            Hairline()

            Spacer(Modifier.height(28.dp))
            SectionLabel("Storage")
            Spacer(Modifier.height(4.dp))
            Hairline()
            SettingRow(
                title = "Folder structure",
                subtitle = state.config.folderTemplate,
                onClick = onOpenStorage,
                trailing = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textMuted
                    )
                }
            )
            Hairline()

            Spacer(Modifier.height(28.dp))
            SectionLabel("Appearance")
            Spacer(Modifier.height(4.dp))
            Hairline()
            SettingRow(title = "Theme")
            SegmentedControl(
                options = ThemeMode.entries.map { it.label },
                selectedIndex = state.themeMode.ordinal,
                onSelect = { onThemeChange(ThemeMode.entries[it]) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Hairline()

            Spacer(Modifier.height(28.dp))
            SectionLabel("About")
            Spacer(Modifier.height(4.dp))
            Hairline()
            SettingRow(title = "Eaz GDrive", subtitle = version)
            Hairline()
        }
    }
}

private fun appVersion(context: Context): String {
    val name = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()
    return "Version ${name ?: "1.0"}"
}
