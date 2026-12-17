package com.levinium.photoeditor

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import com.levinium.photoeditor.ui.EditorScreen

/**
 * The single activity. ACTION_EDIT and ACTION_SEND bring an image; the launcher entry opens
 * the system photo picker first.
 */
class EditorActivity : ComponentActivity() {

    private val vm: EditorViewModel by viewModels()

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) {
            if (vm.image == null) finish()
        } else {
            vm.keepReadGrant(uri)
            vm.load(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val bars = SystemBarSizes.measure(this)

        // After Android ended the process in the background, pick up the edit where it was.
        if (vm.sourceUri == null && !vm.restoreSession()) {
            val uri = imageUri(intent)
            if (uri != null) {
                vm.load(uri)
            } else if (savedInstanceState == null) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }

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
                EditorScreen(vm, bars, onExit = ::finish)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (isFinishing) vm.endSession() else vm.persistSession()
    }

    private fun imageUri(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_EDIT, Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        else -> null
    }
}
