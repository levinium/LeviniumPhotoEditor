package com.levinium.photoeditor.ui

import android.Manifest
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.levinium.photoeditor.EditorViewModel
import com.levinium.photoeditor.SystemBarSizes
import com.levinium.photoeditor.Tool
import com.levinium.photoeditor.model.TextOp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: EditorViewModel, bars: SystemBarSizes, onExit: () -> Unit) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var confirmOverwrite by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    fun requestClose() {
        if (vm.isDirty && vm.loadError == null) confirmClose = true else onExit()
    }

    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) vm.overwrite() else vm.message = "Overwrite cancelled"
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) vm.saveCopy() else vm.message = "Storage permission is needed to save on this Android version"
    }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }
    LaunchedEffect(vm.shareIntent) {
        vm.shareIntent?.let {
            context.startActivity(it)
            vm.shareIntent = null
        }
    }
    LaunchedEffect(vm.writeRequest) {
        vm.writeRequest?.let {
            writeLauncher.launch(IntentSenderRequest.Builder(it).build())
            vm.writeRequest = null
        }
    }
    LaunchedEffect(vm.needsStoragePermission) {
        if (vm.needsStoragePermission) {
            vm.needsStoragePermission = false
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    // Back steps out of the open tool first; with none open it closes the photo.
    BackHandler {
        if (vm.tool != Tool.NONE) {
            vm.tool = Tool.NONE
            vm.selectedId = null
        } else {
            requestClose()
        }
    }

    Scaffold(
        // The tool bar pads itself for the navigation bar; the top app bar pads for the status bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding().padding(bottom = 140.dp)) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                title = {},
                navigationIcon = {
                    IconButton(onClick = ::requestClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    // A long press on Undo lists every step to jump to.
                    LongPressIconButton(
                        onClick = vm::undo,
                        onLongClick = { historyOpen = true },
                        enabled = vm.canUndo || vm.canRedo,
                        dimmed = !vm.canUndo,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = vm::redo, enabled = vm.canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = vm::share, enabled = vm.image != null && !vm.busy) {
                        Icon(Icons.Filled.Share, contentDescription = "Share")
                    }
                    Button(
                        onClick = vm::saveCopy,
                        enabled = vm.image != null && !vm.busy,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) { Text("Save") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Save as copy") },
                                onClick = {
                                    menuOpen = false
                                    vm.saveCopy()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Overwrite original…") },
                                enabled = vm.sourceUri != null,
                                onClick = {
                                    menuOpen = false
                                    confirmOverwrite = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Edit history") },
                                enabled = vm.canUndo || vm.canRedo,
                                onClick = {
                                    menuOpen = false
                                    historyOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("About") },
                                onClick = {
                                    menuOpen = false
                                    aboutOpen = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            if (vm.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            val error = vm.loadError
            if (error != null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Could not open the image: $error", Modifier.padding(24.dp))
                }
            } else {
                EditorCanvas(vm, Modifier.weight(1f))
                // No tools for an image that could not be opened: they would wait for it forever.
                if (vm.tool != Tool.NONE) ToolOptions(vm, bars)
                ToolBar(vm)
            }
        }
    }

    if (confirmOverwrite) {
        AlertDialog(
            onDismissRequest = { confirmOverwrite = false },
            title = { Text("Overwrite the original?") },
            text = { Text("The original image is replaced with the edited one. This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    confirmOverwrite = false
                    vm.overwrite()
                }) { Text("Overwrite") }
            },
            dismissButton = { TextButton(onClick = { confirmOverwrite = false }) { Text("Cancel") } },
        )
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Save your changes?") },
            text = { Text("This photo has edits that are not saved yet.") },
            confirmButton = {
                Button(onClick = {
                    confirmClose = false
                    vm.saveCopy(then = onExit)
                }) { Text("Save copy") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirmClose = false
                        onExit()
                    }) { Text("Discard") }
                    TextButton(onClick = { confirmClose = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (historyOpen) {
        val (steps, applied) = remember(vm.ops) { vm.historySteps() }
        HistorySheet(steps, applied, onPick = vm::jumpTo, onDismiss = { historyOpen = false })
    }

    vm.textDraft?.let { draft -> TextDialog(vm, draft.text) }
    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
}

@Composable
private fun TextDialog(vm: EditorViewModel, initial: String) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = { vm.textDraft = null },
        title = { Text(if (vm.textDraft?.editingId != null) "Edit text" else "Add text") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            Button(onClick = {
                val draft = vm.textDraft ?: return@Button
                vm.textDraft = null
                val editing = draft.editingId?.let { id -> vm.ops.firstOrNull { it.id == id } as? TextOp }
                when {
                    editing != null && text.isBlank() -> vm.delete(editing.id)
                    editing != null -> vm.replace(editing.copy(text = text))
                    text.isNotBlank() -> vm.add(
                        TextOp(vm.newId(), draft.at, text, vm.color, vm.textSize, draft.lin, vm.textBackground),
                    )
                }
            }) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = { vm.textDraft = null }) { Text("Cancel") } },
    )
}
