package com.levinium.photos

import android.app.Application
import android.content.ContentUris
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.levinium.photos.io.MediaAccess
import com.levinium.photos.io.MediaFolder
import com.levinium.photos.io.MediaImage
import com.levinium.photos.io.MediaLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAB_KEY = "gallery_tab"
private const val FOLDER_KEY = "gallery_folder"
private const val VIEWED_KEY = "gallery_viewed"
private const val VISITOR_KEY = "gallery_visitor"
private const val MILLIS = 1000L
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

    /** Whether the Trash is showing, and what is in it. */
    var trashOpen by mutableStateOf(false)
        private set
    private var trash by mutableStateOf<List<MediaImage>>(emptyList())

    /** The photos of the place being looked at: the trash, a folder or the whole library. */
    val shown: List<MediaImage> by derivedStateOf {
        val folder = openFolder
        when {
            trashOpen -> trash
            folder != null -> images.filter { it.folderId == folder.id }
            else -> images
        }
    }

    /** The name of the folder or trash being looked at; null for the whole library. */
    val placeName: String? get() = if (trashOpen) "Trash" else openFolder?.name
    val offersTrash: Boolean get() = MediaLibrary.hasTrash && access != MediaAccess.NONE

    /** Photos ticked to share or delete together. */
    var selectedIds by mutableStateOf<Set<Long>>(emptySet())
        private set
    val selected: List<MediaImage> by derivedStateOf { shown.filter { it.id in selectedIds } }

    /** The photo open in the viewer; null on the grids. */
    var viewedId by mutableStateOf(state.get<Long>(VIEWED_KEY))
        private set

    /** A photo another app sent to look at, shown alone. */
    var visitor by mutableStateOf(state.get<Uri>(VISITOR_KEY))

    /**
     * Shows the copy just saved from the viewer in place of its original: sharing the original by
     * mistake would give away what the edit was meant to hide.
     */
    fun viewCopy(uri: Uri) {
        if (visitor != null) {
            visitor = uri
            state[VISITOR_KEY] = uri
        }
        if (viewedId == null) return
        val id = runCatching { ContentUris.parseId(uri) }.getOrNull() ?: return view(null)
        pickTab(GalleryTab.RECENT)
        open(null)
        // Its folder and date are read by the next refresh.
        val copy = MediaImage(id, uri, folderId = 0, dateModified = System.currentTimeMillis() / MILLIS)
        images = listOf(copy) + images.filter { it.id != id }
        view(copy)
    }

    private var refreshJob: Job? = null

    /** Photos saved, deleted or added by other apps show up without leaving the screen. */
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) = refresh(delayed = true)
    }

    init {
        addCloseable { app.contentResolver.unregisterContentObserver(observer) }
        app.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        refresh()
    }

    fun pickTab(next: GalleryTab) {
        tab = next
        state[TAB_KEY] = next.name
        selectedIds = emptySet()
    }

    fun openTrash(open: Boolean) {
        trashOpen = open
        selectedIds = emptySet()
        if (open) refresh()
    }

    /** What Back does: stop selecting first, then leave the trash or folder; null when at the start. */
    val back: (() -> Unit)?
        get() = when {
            selectedIds.isNotEmpty() -> { { select(emptyList()) } }
            trashOpen -> { { openTrash(false) } }
            openFolder != null -> { { open(null) } }
            else -> null
        }

    /** Opens the photo, or ticks it while selecting. Trashed photos can only be ticked. */
    fun tap(image: MediaImage) = if (selectedIds.isNotEmpty() || trashOpen) toggle(image) else view(image)

    fun toggle(image: MediaImage) {
        selectedIds = if (image.id in selectedIds) selectedIds - image.id else selectedIds + image.id
    }

    fun select(list: List<MediaImage>) {
        selectedIds = list.mapTo(HashSet()) { it.id }
    }

    /** Opens the viewer on a photo, notes the one swiped to, or closes it with null. */
    fun view(image: MediaImage?) {
        viewedId = image?.id
        state[VIEWED_KEY] = image?.id
    }

    fun open(folder: MediaFolder?) {
        openFolder = folder
        openFolderId = folder?.id
        state[FOLDER_KEY] = folder?.id
        selectedIds = emptySet()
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
            val grouped = withContext(Dispatchers.Default) { MediaLibrary.folders(all, names) }
            val binned = withContext(Dispatchers.IO) {
                if (trashOpen) runCatching { MediaLibrary.trash(app) }.getOrNull() else null
            }
            show(all, grouped, binned.orEmpty())
        }
    }

    private fun show(all: List<MediaImage>, grouped: List<MediaFolder>, binned: List<MediaImage>) {
        val viewedAt = shown.indexOfFirst { it.id == viewedId }
        images = all
        folders = grouped
        trash = binned
        openFolder = openFolderId?.let { id -> folders.firstOrNull { it.id == id } }
        loading = false
        // The photo being viewed was deleted: its neighbour takes its place.
        if (viewedId != null && shown.none { it.id == viewedId }) {
            view(if (viewedAt < 0) null else shown.getOrNull(viewedAt.coerceAtMost(shown.lastIndex)))
        }
        select(selected)
    }
}
