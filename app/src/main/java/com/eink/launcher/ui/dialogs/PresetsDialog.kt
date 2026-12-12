package com.eink.launcher.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eink.launcher.data.LauncherPreset
import com.eink.launcher.data.LauncherPresets
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkCard
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography

@Composable
fun PresetsDialog(
    presets: List<LauncherPreset> = LauncherPresets.all,
    onApplyPreset: (LauncherPreset) -> Unit,
    onDismiss: () -> Unit
) {
    EInkDialogFrame(
        title = "Presets",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkText(
                text = "Applying a preset replaces your current grid, theme settings, and widgets.",
                style = EInkTypography.Caption.copy(color = EInkColors.MidGray)
            )

            presets.forEach { preset ->
                EInkCard(modifier = Modifier.fillMaxWidth()) {
                    EInkText(
                        text = preset.name,
                        style = EInkTypography.CardTitle.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(4.dp))
                    EInkText(
                        text = preset.description,
                        style = EInkTypography.Caption
                    )
                    Spacer(Modifier.height(10.dp))
                    EInkButton(
                        label = "Apply preset",
                        filled = preset.id == presets.firstOrNull()?.id,
                        onClick = {
                            onApplyPreset(preset)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
