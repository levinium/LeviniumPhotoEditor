package com.levinium.photos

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ShareCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.levinium.photos.io.MediaAccess
import com.levinium.photos.io.MediaImage
import com.levinium.photos.io.MediaLibrary
import com.levinium.photos.ui.DeleteDialog
import com.levinium.photos.ui.EditorScreen
import com.levinium.photos.ui.GalleryActions
import com.levinium.photos.ui.GalleryScreen
import com.levinium.photos.ui.ViewerActions
import com.levinium.photos.ui.ViewerScreen

private const val PREFS = "gallery"
private const val ASKED_KEY = "asked_media_access"

/**
 * The single activity: gallery, viewer and editor. ACTION_EDIT and ACTION_SEND bring an image to
 * edit, and closing it ends the activity; ACTION_VIEW brings one to look at. The launcher entry
 * starts on the gallery, and closing the editor goes back to where the photo was opened.
 */
class EditorActivity : ComponentActivity() {

    private val vm: EditorViewModel by viewModels()
    private val gallery: GalleryViewModel by viewModels()

    private val remover = PhotoRemover(this) {
        gallery.select(emptyList())
        gallery.refresh()
    }

    /** Opened to edit a photo by another app: there is no gallery to go back to. */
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
        if (intent?.action == Intent.ACTION_VIEW && gallery.visitor == null) gallery.visitor = intent.data

        val actions = GalleryActions(
            share = ::share,
            remove = remover::start,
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
                Screens(bars, actions)
            }
        }
    }

    /** The editor, the viewer or the gallery, whichever the photos call for. */
    @Composable
    private fun Screens(bars: SystemBarSizes, actions: GalleryActions) {
        val screens = rememberSaveableStateHolder()
        val visitor = gallery.visitor
        val viewed = gallery.viewedId
        when {
            vm.sourceUri != null -> EditorScreen(vm, bars, onExit = ::closePhoto)
            visitor != null -> {
                val alone = MediaImage(id = -1, uri = visitor, folderId = 0, dateModified = 0)
                Viewer(listOf(alone), alone.id, onClose = ::finish)
            }
            // Empty only until the library is read again after Android ended the process.
            viewed != null && gallery.shown.isNotEmpty() ->
                Viewer(gallery.shown, viewed, onClose = { gallery.view(null) })
            else -> screens.SaveableStateProvider("gallery") { GalleryScreen(gallery, actions) }
        }
        if (remover.toConfirm.isNotEmpty()) {
            DeleteDialog(remover.toConfirm.size, onDelete = remover::confirm, onDismiss = remover::cancel)
        }
    }

    @Composable
    private fun Viewer(images: List<MediaImage>, startId: Long, onClose: () -> Unit) {
        val own = gallery.visitor == null
        val delete: (MediaImage) -> Unit = { remover.start(listOf(it), Removal.TRASH) }
        ViewerScreen(
            images,
            startId,
            onPage = { if (own) gallery.view(it) },
            ViewerActions(
                close = onClose,
                edit = { vm.load(it.uri) },
                share = { share(listOf(it)) },
                delete = delete.takeIf { own },
            ),
        )
    }

    private fun share(images: List<MediaImage>) {
        val builder = ShareCompat.IntentBuilder(this).setType("image/*")
        images.forEach { builder.addStream(it.uri) }
        val chooser = builder.createChooserIntent()
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(componentName))
        // Android refuses to pass on a list of many hundreds of photos.
        runCatching { startActivity(chooser) }
            .onFailure { Toast.makeText(this, "Too many photos to share at once", Toast.LENGTH_SHORT).show() }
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
            vm.savedCopy?.let(gallery::viewCopy)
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
        Intent.ACTION_EDIT -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        else -> null
    }
}
