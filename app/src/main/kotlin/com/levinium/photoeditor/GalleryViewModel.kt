package com.levinium.photoeditor

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.levinium.photoeditor.io.MediaAccess
import com.levinium.photoeditor.io.MediaFolder
import com.levinium.photoeditor.io.MediaImage
import com.levinium.photoeditor.io.MediaLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAB_KEY = "gallery_tab"
private const val FOLDER_KEY = "gallery_folder"
private const val REFRESH_DELAY_MS = 300L

enum class GalleryTab(val label: String) { RECENT("Recent"), FOLDERS("Folders") }

/** The start screen's photo library: what the app may see, every photo, and their folders. */
class GalleryViewModel(app: Application, private val state: SavedStateHandle) : AndroidViewModel(app) {

    var access by mutableStateOf(MediaLibrary.access(app))
        private set
    var images by mutableStateOf<List<MediaImage>>(emptyList())
        private set
    var folders by mutableStateOf<List<MediaFolder>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set

    var tab by mutableStateOf(state.get<String>(TAB_KEY)?.let(GalleryTab::valueOf) ?: GalleryTab.RECENT)
        private set

    /** The folder being browsed; null for the Recent or Folders list. */
    var openFolder by mutableStateOf<MediaFolder?>(null)
        private set
    private var openFolderId: Long? = state.get<Long>(FOLDER_KEY)

    val openFolderImages: List<MediaImage>
        get() = openFolder?.let { f -> images.filter { it.folderId == f.id } }.orEmpty()

    private var refreshJob: Job? = null

    /** Photos saved, deleted or added by other apps show up without leaving the screen. */
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) = refresh(delayed = true)
    }

    init {
        app.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        refresh()
    }

    fun pickTab(next: GalleryTab) {
        tab = next
        state[TAB_KEY] = next.name
    }

    fun open(folder: MediaFolder?) {
        openFolder = folder
        openFolderId = folder?.id
        state[FOLDER_KEY] = folder?.id
    }

    /** Reads the permission again (after asking, or on return from Settings) and the library. */
    fun refresh(delayed: Boolean = false) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            if (delayed) delay(REFRESH_DELAY_MS)
            val app = getApplication<Application>()
            access = MediaLibrary.access(app)
            if (access == MediaAccess.NONE) {
                images = emptyList()
                folders = emptyList()
                loading = false
                return@launch
            }
            val (all, names) = withContext(Dispatchers.IO) { runCatching { MediaLibrary.query(app) }.getOrNull() }
                ?: (emptyList<MediaImage>() to emptyMap())
            images = all
            folders = withContext(Dispatchers.Default) { MediaLibrary.folders(all, names) }
            openFolder = openFolderId?.let { id -> folders.firstOrNull { it.id == id } }
            loading = false
        }
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
        super.onCleared()
    }
}
