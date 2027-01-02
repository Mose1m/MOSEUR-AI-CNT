package com.example.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette

/**
 * Monochrome explainer for enabling JarvisAccessibilityService, including Android 13+ sideload steps.
 */
@Composable
fun AccessibilityExplainerView(
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "phone control", backLabel = "back", onBack = onBack)

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Hey Moseur needs Android Accessibility permission to read screen labels and tap, type, or scroll when you ask for help inside apps like WhatsApp Business or YouTube. Banking, payment, wallet, and password apps are always blocked.",
            style = JarvisTypography.bodyLight,
            color = palette.primary
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "android 13+ sideloaded apk steps",
            style = JarvisTypography.statusMono,
            color = palette.secondary
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "1. Open App info below, tap the three dots in the top-right corner, and choose Allow restricted settings.\n2. Open Accessibility below, select Hey Moseur, and turn it on.",
            style = JarvisTypography.bodyLight,
            color = palette.secondary
        )

        Spacer(modifier = Modifier.height(32.dp))
        HairlineDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .testTag("open_app_info_row")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "app info",
                style = JarvisTypography.bodyLight,
                color = palette.primary
            )
            Text(
                text = "open",
                style = JarvisTypography.statusMono,
                color = palette.secondary
            )
        }
        HairlineDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .testTag("open_accessibility_row")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "open accessibility",
                style = JarvisTypography.bodyLight,
                color = palette.primary
            )
            Text(
                text = "open",
                style = JarvisTypography.statusMono,
                color = palette.secondary
            )
        }
        HairlineDivider()
    }
}
