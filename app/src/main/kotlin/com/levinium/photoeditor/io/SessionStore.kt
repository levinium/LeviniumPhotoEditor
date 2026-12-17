package com.levinium.photoeditor.io

import android.content.Context
import com.levinium.photoeditor.model.Session
import java.io.File
import java.util.concurrent.TimeUnit

private const val DIR = "sessions"
private const val MAX_AGE_DAYS = 7L
private val MAX_AGE_MS = TimeUnit.DAYS.toMillis(MAX_AGE_DAYS)

/**
 * Edit sessions on disk, one small JSON file each, in no-backup storage. A file lives from the
 * first time the editor goes to the background until the user leaves the editor.
 */
class SessionStore(context: Context) {
    private val dir = File(context.noBackupFilesDir, DIR)

    private fun file(id: String) = File(dir, "$id.json")

    fun read(id: String): Session? = file(id).takeIf { it.isFile }?.let { Session.decode(it.readText()) }

    /** Writes to a temporary file first, so a process killed mid-write leaves the old session. */
    fun write(id: String, session: Session) {
        dir.mkdirs()
        val tmp = File(dir, "$id.tmp")
        tmp.writeText(session.encode())
        if (!tmp.renameTo(file(id))) {
            file(id).delete()
            tmp.renameTo(file(id))
        }
    }

    fun delete(id: String) {
        file(id).delete()
    }

    /**
     * Removes sessions nobody came back to (the task was swiped away, for example), telling
     * [onRemoved] each one's image so its read grant can be given back.
     */
    fun deleteStale(keep: String, onRemoved: (uri: String) -> Unit) {
        val cutoff = System.currentTimeMillis() - MAX_AGE_MS
        dir.listFiles()?.forEach { f ->
            if (f.nameWithoutExtension != keep && f.lastModified() < cutoff) {
                Session.decode(f.readText())?.let { onRemoved(it.uri) }
                f.delete()
            }
        }
    }
}
