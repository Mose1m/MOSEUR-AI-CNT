package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.JarvisConstants
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette

/**
 * Identity & custom user program screen.
 * The AI name is locked to MOSEUR; users personalize their name, preferred title
 * (e.g. boss / bro / sir), and custom greeting/behavior program.
 */
@Composable
fun IdentityEditorView(
    initialUserName: String,
    initialUserTitle: String,
    initialUserProgram: String,
    onSave: (userName: String, userTitle: String, userProgram: String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val onePx = with(LocalDensity.current) { 1.toDp() }

    var nameDraft by remember { mutableStateOf(initialUserName) }
    var titleDraft by remember { mutableStateOf(initialUserTitle) }
    var programDraft by remember { mutableStateOf(initialUserProgram) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "identity", backLabel = "cancel", onBack = onBack)

        Spacer(modifier = Modifier.height(22.dp))

        // Locked AI Name badge
        Text(
            text = "ai name",
            style = JarvisTypography.statusMono,
            color = palette.secondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceCard)
                .border(1.2.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = JarvisConstants.ASSISTANT_NAME,
                style = JarvisTypography.titleLight,
                color = palette.accentBright
            )
            Text(
                text = "locked",
                style = JarvisTypography.captionMono,
                color = palette.secondary
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "your name",
            style = JarvisTypography.statusMono,
            color = palette.secondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceCard)
                .border(onePx, palette.divider, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (nameDraft.isEmpty()) {
                Text(
                    text = "e.g. Sakir",
                    style = JarvisTypography.bodyLight,
                    color = palette.secondary.copy(alpha = 0.7f)
                )
            }
            BasicTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                singleLine = true,
                textStyle = JarvisTypography.bodyLight.copy(color = palette.primary),
                cursorBrush = SolidColor(palette.accentBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("user_name_input")
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "call you (title)",
            style = JarvisTypography.statusMono,
            color = palette.secondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceCard)
                .border(onePx, palette.divider, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (titleDraft.isEmpty()) {
                Text(
                    text = "e.g. boss, bro, sir",
                    style = JarvisTypography.bodyLight,
                    color = palette.secondary.copy(alpha = 0.7f)
                )
            }
            BasicTextField(
                value = titleDraft,
                onValueChange = { titleDraft = it },
                singleLine = true,
                textStyle = JarvisTypography.bodyLight.copy(color = palette.primary),
                cursorBrush = SolidColor(palette.accentBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("user_title_input")
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "custom program",
            style = JarvisTypography.statusMono,
            color = palette.secondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 128.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceCard)
                .border(onePx, palette.divider, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.TopStart
        ) {
            if (programDraft.isEmpty()) {
                Text(
                    text = "Example: Greet me with 'Hello Sakir boss, bolo ki korte hobe'. Always call me boss.",
                    style = JarvisTypography.bodyLight,
                    color = palette.secondary.copy(alpha = 0.65f)
                )
            }
            BasicTextField(
                value = programDraft,
                onValueChange = { programDraft = it },
                singleLine = false,
                textStyle = JarvisTypography.bodyLight.copy(color = palette.primary),
                cursorBrush = SolidColor(palette.accentBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .testTag("user_program_input")
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "creator: ${JarvisConstants.CREATOR_NAME.lowercase()} · ${JarvisConstants.OWNER_WHATSAPP_DISPLAY}",
            style = JarvisTypography.captionMono,
            color = palette.secondary
        )

        Spacer(modifier = Modifier.height(28.dp))

        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onBack
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("cancel", style = JarvisTypography.statusMono, color = palette.secondary)
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("identity_save_button")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSave(nameDraft, titleDraft, programDraft) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("save", style = JarvisTypography.statusMono, color = palette.accentBright)
            }
        }
    }
}
