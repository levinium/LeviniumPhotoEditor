package com.levinium.photoeditor.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A third-party part shipped in the APK, and the asset holding its licence text. */
private data class Component(val name: String, val use: String, val licence: String, val asset: String)

private const val APACHE = "licenses/apache-2.0.txt"

private val COMPONENTS = listOf(
    Component("MI-GAN", "Erase model, Picsart AI Research", "MIT", "models/LICENSE-migan.txt"),
    Component("YuNet", "Face detection model, OpenCV Zoo", "MIT", "models/LICENSE-yunet.txt"),
    Component("ONNX Runtime", "Runs the two models, Microsoft", "MIT", "licenses/onnxruntime.txt"),
    Component("Tesseract and Tesseract4Android", "Text recognition", "Apache-2.0", APACHE),
    Component("tessdata_fast (English)", "Text recognition model", "Apache-2.0", APACHE),
    Component("Jetpack Compose and AndroidX", "User interface, Google", "Apache-2.0", APACHE),
    Component("kotlinx.serialization", "Saving edits in progress, JetBrains", "Apache-2.0", APACHE),
)

const val SOURCE_URL = "github.com/levinium/LeviniumPhotoEditor"

/** Version, source, and the notices the bundled open-source parts ask to be shown. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf<Component?>(null) }
    val version = remember { versionName(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Levinium Photo Editor") },
        text = {
            Column(
                Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Version $version")
                Text(
                    "Free software under the GNU GPL, version 3 or later. " +
                        "Works entirely offline: it has no network permission.",
                )
                Text("Source code, releases and updates:")
                SelectionContainer { Text(SOURCE_URL, color = MaterialTheme.colorScheme.primary) }
                Text(
                    "Open-source parts",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                COMPONENTS.forEach { c ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${c.use}. ${c.licence}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { shown = c }) { Text("Licence") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )

    shown?.let { c -> LicenceDialog(c, onDismiss = { shown = null }) }
}

@Composable
private fun LicenceDialog(component: Component, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = remember(component) {
        runCatching { context.assets.open(component.asset).bufferedReader().use { reflow(it.readText()) } }
            .getOrElse { "Licence text missing: ${component.asset}" }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(component.name) },
        text = {
            SelectionContainer(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Joins the hard-wrapped lines of each paragraph, so the text wraps to the dialog instead. */
private fun reflow(text: String): String =
    text.trim().split(Regex("\\n\\s*\\n"))
        .joinToString("\n\n") { it.trim().replace(Regex("\\s*\\n\\s*"), " ") }

private fun versionName(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
