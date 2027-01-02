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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.live.GeminiLiveClient
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch

/**
 * Monochrome Gemini API key entry view with paste, clear, live WebSocket test, save, and cancel.
 */
@Composable
fun ApiKeyEntryView(
    initialKey: String,
    isUsingDefaultKey: Boolean,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val onePx = with(LocalDensity.current) { 1.toDp() }

    var draft by remember { mutableStateOf(initialKey) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "api key", backLabel = "cancel", onBack = onCancel)

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = if (isUsingDefaultKey && draft.isEmpty()) {
                "using pre-configured default key. enter a custom key below to override, stored locally with encryption."
            } else {
                "stored locally with hardware-backed encryption. clear to fall back to the default key."
            },
            style = JarvisTypography.bodyLight,
            color = palette.secondary
        )

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .background(palette.surfaceCard)
                .border(onePx, palette.accent.copy(alpha = 0.65f))
                .padding(horizontal = 14.dp, vertical = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (draft.isEmpty()) {
                Text(
                    text = if (isUsingDefaultKey) "default key active · paste to override" else "paste gemini api key",
                    style = JarvisTypography.bodyLight,
                    color = palette.secondary
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = {
                    draft = it.trim()
                    testStatus = null
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                textStyle = JarvisTypography.bodyLight.copy(color = palette.primary),
                cursorBrush = SolidColor(palette.accentBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("api_key_input")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MonoTextAction("paste", testTag = "api_key_paste") {
                val clipText = clipboard.getText()?.text?.trim()
                if (!clipText.isNullOrEmpty()) {
                    draft = clipText
                    testStatus = null
                }
            }

            MonoTextAction("clear", testTag = "api_key_clear") {
                draft = ""
                testStatus = null
                onClear()
            }

            MonoTextAction(if (testing) "testing..." else "test", testTag = "api_key_test") {
                if (testing || draft.isBlank()) {
                    if (draft.isBlank()) testStatus = "failed"
                    return@MonoTextAction
                }
                testing = true
                testStatus = null
                scope.launch {
                    val ok = GeminiLiveClient.testConnection(draft)
                    testStatus = if (ok) "ok" else "failed"
                    testing = false
                }
            }

            testStatus?.let { status ->
                Text(
                    text = status,
                    style = JarvisTypography.statusMono,
                    color = palette.primary
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MonoTextAction("cancel", color = palette.secondary, testTag = "api_key_cancel", onClick = onCancel)
            MonoTextAction("save", color = palette.primary, testTag = "api_key_save") {
                onSave(draft)
            }
        }
    }
}

@Composable
private fun MonoTextAction(
    label: String,
    color: androidx.compose.ui.graphics.Color = LocalJarvisPalette.current.primary,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = JarvisTypography.statusMono,
            color = color
        )
    }
}
