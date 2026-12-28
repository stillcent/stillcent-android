package com.stillcent.ui.settings

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Narrow abstraction over Android SAF document streams so [SettingsViewModel]
 * can be unit tested without Robolectric ContentResolver wiring.
 */
interface LocalDocumentIo {
    fun writeUtf8(uri: Uri, content: String)
    fun readUtf8(uri: Uri, maxBytes: Int = MAX_BACKUP_READ_BYTES): String

    companion object {
        const val MAX_BACKUP_READ_BYTES = 50 * 1024 * 1024 // 50 MB safety cap
    }
}

@Singleton
class ContentResolverLocalDocumentIo @Inject constructor(
    @param:ApplicationContext private val context: Context
) : LocalDocumentIo {

    override fun writeUtf8(uri: Uri, content: String) {
        val stream = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")
        }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Could not open destination file for writing.")
        stream.use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }

    override fun readUtf8(uri: Uri, maxBytes: Int): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open selected file for reading.")
        stream.use { input ->
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IOException("Selected file is too large to restore.")
                }
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
