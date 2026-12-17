package com.levinium.photoeditor

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.levinium.photoeditor.io.MediaAccess
import com.levinium.photoeditor.io.MediaLibrary
import com.levinium.photoeditor.ui.EditorScreen
import com.levinium.photoeditor.ui.GalleryActions
import com.levinium.photoeditor.ui.GalleryScreen

private const val PREFS = "gallery"
private const val ASKED_KEY = "asked_media_access"

/**
 * The single activity. ACTION_EDIT and ACTION_SEND bring an image, and closing it ends the
 * activity; the launcher entry starts on the gallery, and closing a photo goes back to it.
 */
class EditorActivity : ComponentActivity() {

    private val vm: EditorViewModel by viewModels()
    private val gallery: GalleryViewModel by viewModels()

    /** Opened with a photo by another app: there is no gallery to go back to. */
    private val broughtImage get() = imageUri(intent) != null

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(::openPicked)
    }

    private val documents = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::openPicked)
    }

    private val askAccess = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        gallery.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val bars = SystemBarSizes.measure(this)

        // After Android ended the process in the background, pick up the edit where it was.
        if (vm.sourceUri == null && !vm.restoreSession()) {
            imageUri(intent)?.let(vm::load)
        }

        val actions = GalleryActions(
            openPhoto = vm::load,
            askAccess = ::requestAccess,
            pickWithSystem = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            browseFiles = { documents.launch(arrayOf("image/*")) },
        )

        setContent {
            val dark = isSystemInDarkTheme()
            val context = LocalContext.current
            val scheme = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = scheme) {
                if (vm.sourceUri != null) {
                    EditorScreen(vm, bars, onExit = ::closePhoto)
                } else {
                    GalleryScreen(gallery, actions)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Access may have changed in Settings, and photos may have come or gone meanwhile.
        gallery.refresh()
    }

    override fun onStop() {
        super.onStop()
        if (isFinishing) vm.endSession() else vm.persistSession()
    }

    private fun openPicked(uri: Uri) {
        vm.keepReadGrant(uri)
        vm.load(uri)
    }

    private fun closePhoto() {
        // "Saved a copy" would vanish with the editor; a toast outlives it.
        vm.message?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        vm.message = null
        if (broughtImage) {
            finish()
        } else {
            vm.close()
            gallery.refresh()
        }
    }

    /**
     * Asks for photo access. Once Android stops showing its own dialog (refused twice, or
     * "Don't allow" with no second chance), opens this app's settings page instead.
     */
    private fun requestAccess() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val asked = prefs.getBoolean(ASKED_KEY, false)
        val canAsk = MediaLibrary.permissions.any(::shouldShowRequestPermissionRationale)
        if (asked && !canAsk && MediaLibrary.access(this) == MediaAccess.NONE) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()),
            )
        } else {
            prefs.edit { putBoolean(ASKED_KEY, true) }
            askAccess.launch(MediaLibrary.permissions)
        }
    }

    private fun imageUri(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_EDIT, Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        else -> null
    }
}
