package com.eink.launcher.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.components.EsterLogoIcon
import com.eink.launcher.ui.theme.EInkTypography

@Composable
fun EsterMenuDialog(
    isDefaultHome: Boolean,
    onDismiss: () -> Unit,
    onOpenLauncherSettings: () -> Unit,
    onOpenAddWidgets: () -> Unit,
    onOpenWallpaperAndGrid: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenDefaultHomeApp: () -> Unit
) {
    EInkDialogFrame(
        title = "ester",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EsterLogoIcon(size = 20.dp)
                Spacer(Modifier.width(8.dp))
                EInkText(
                    text = if (isDefaultHome) "Set as default Home app" else "Tap below to set as default Home app",
                    style = EInkTypography.Caption
                )
            }

            EInkButton(
                label = "Launcher settings",
                onClick = {
                    onDismiss()
                    onOpenLauncherSettings()
                },
                modifier = Modifier.fillMaxWidth()
            )
            EInkButton(
                label = "Add widgets",
                filled = true,
                onClick = {
                    onDismiss()
                    onOpenAddWidgets()
                },
                modifier = Modifier.fillMaxWidth()
            )
            EInkButton(
                label = "Wallpaper and grid",
                onClick = {
                    onDismiss()
                    onOpenWallpaperAndGrid()
                },
                modifier = Modifier.fillMaxWidth()
            )
            EInkButton(
                label = "Presets",
                onClick = {
                    onDismiss()
                    onOpenPresets()
                },
                modifier = Modifier.fillMaxWidth()
            )
            EInkButton(
                label = "Default Home app",
                onClick = {
                    onDismiss()
                    onOpenDefaultHomeApp()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
