package io.github.atg13.handnotes.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.atg13.handnotes.library.ConfiguredFolder
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.NoteFolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private val Context.folderDataStore by preferencesDataStore(name = "folder_prefs")

@Singleton
class SafNoteFolder
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val clock: Clock,
    ) : NoteFolder {
        private val treeUriKey = stringPreferencesKey("tree_uri")
        private val displayNameKey = stringPreferencesKey("display_name")

        override val folder: Flow<ConfiguredFolder?> =
            context.folderDataStore.data.map { prefs ->
                val treeUri = prefs[treeUriKey] ?: return@map null
                val displayName = prefs[displayNameKey] ?: displayNameFor(treeUri)
                ConfiguredFolder(treeUri = treeUri, displayName = displayName)
            }

        override suspend fun setFolder(treeUri: String) {
            val uri = treeUri.toUri()
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // Permission may already be held or the provider may not offer persistable grants.
            }
            val displayName = displayNameFor(treeUri)
            context.folderDataStore.edit { prefs ->
                prefs[treeUriKey] = treeUri
                prefs[displayNameKey] = displayName
            }
        }

        override suspend fun listImages(): List<FolderImage>? {
            val directory = readableDirectory() ?: return null
            return try {
                directory
                    .listFiles()
                    .filter { it.isFile && isImage(it) }
                    .mapNotNull { it.toFolderImage() }
            } catch (_: SecurityException) {
                null
            } catch (_: IOException) {
                null
            }
        }

        override suspend fun readImage(filename: String): ByteArray? {
            val directory = readableDirectory() ?: return null
            val file = directory.findFile(filename) ?: return null
            return try {
                context.contentResolver.openInputStream(file.uri)?.use { it.readBytes() }
            } catch (_: SecurityException) {
                null
            } catch (_: IOException) {
                null
            }
        }

        override suspend fun writeImage(
            filename: String,
            bytes: ByteArray,
        ): FolderImage? {
            val directory = readableDirectory() ?: return null
            val created =
                try {
                    directory.createFile(mimeTypeFor(filename), filename)
                } catch (_: SecurityException) {
                    null
                } catch (_: IOException) {
                    null
                } ?: return null
            val written =
                try {
                    context.contentResolver.openOutputStream(created.uri)?.use { it.write(bytes) }
                    true
                } catch (_: SecurityException) {
                    false
                } catch (_: IOException) {
                    false
                }
            if (!written) {
                created.delete()
                return null
            }
            return FolderImage(
                filename = created.name ?: filename,
                contentUri = versionedUri(created.uri, created.lastModified()),
                capturedAt = capturedAtOf(created),
            )
        }

        override suspend fun overwriteImage(
            filename: String,
            bytes: ByteArray,
            capturedAt: Long,
        ): FolderImage? {
            val directory = readableDirectory() ?: return null
            val file = directory.findFile(filename) ?: return null
            return if (writeBytes(file.uri, bytes)) {
                writeExifTimestamp(file.uri, capturedAt)
                FolderImage(
                    filename = file.name ?: filename,
                    contentUri = versionedUri(file.uri, file.lastModified()),
                    capturedAt = capturedAt,
                )
            } else {
                null
            }
        }

        private fun writeBytes(
            uri: Uri,
            bytes: ByteArray,
        ): Boolean {
            val stream =
                try {
                    context.contentResolver.openOutputStream(uri, "wt")
                } catch (_: SecurityException) {
                    null
                } catch (_: IOException) {
                    null
                } ?: return false
            return try {
                stream.use { it.write(bytes) }
                true
            } catch (_: IOException) {
                false
            }
        }

        override suspend fun deleteImage(filename: String): Boolean {
            val treeUri = currentTreeUri() ?: return false
            val directory = DocumentFile.fromTreeUri(context, treeUri.toUri()) ?: return false
            val file = directory.findFile(filename) ?: return false
            return try {
                file.delete()
            } catch (_: SecurityException) {
                false
            }
        }

        private suspend fun currentTreeUri(): String? = context.folderDataStore.data.first()[treeUriKey]

        private suspend fun readableDirectory(): DocumentFile? {
            val treeUri = currentTreeUri() ?: return null
            if (!hasReadPermission(treeUri)) return null
            val directory = DocumentFile.fromTreeUri(context, treeUri.toUri()) ?: return null
            return directory.takeIf { it.canRead() }
        }

        private fun hasReadPermission(treeUri: String): Boolean =
            context.contentResolver.persistedUriPermissions.any { permission ->
                permission.isReadPermission && permission.uri.toString() == treeUri
            }

        private fun isImage(file: DocumentFile): Boolean {
            val mime = file.type
            if (mime != null && mime.startsWith("image/")) return true
            val extension = file.name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
            return extension in IMAGE_EXTENSIONS
        }

        private fun DocumentFile.toFolderImage(): FolderImage? {
            val name = name ?: return null
            return FolderImage(
                filename = name,
                contentUri = versionedUri(uri, lastModified()),
                capturedAt = capturedAtOf(this),
            )
        }

        private fun versionedUri(
            uri: Uri,
            modified: Long,
        ): String =
            if (modified > 0L) {
                uri
                    .buildUpon()
                    .appendQueryParameter("v", modified.toString())
                    .build()
                    .toString()
            } else {
                uri.toString()
            }

        private fun capturedAtOf(file: DocumentFile): Long {
            val exifMillis = readExifTimestamp(file.uri)
            if (exifMillis != null) return exifMillis
            val modified = file.lastModified()
            return if (modified > 0L) modified else clock.millis()
        }

        private fun readExifTimestamp(uri: Uri): Long? {
            val raw =
                try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ExifInterface(stream).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    }
                } catch (_: SecurityException) {
                    null
                } catch (_: IOException) {
                    null
                } ?: return null
            return try {
                LocalDateTime
                    .parse(raw.trim(), EXIF_FORMATTER)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            } catch (_: DateTimeParseException) {
                null
            }
        }

        private fun writeExifTimestamp(
            uri: Uri,
            capturedAt: Long,
        ) {
            val formatted =
                Instant
                    .ofEpochMilli(capturedAt)
                    .atZone(ZoneId.systemDefault())
                    .format(EXIF_FORMATTER)
            try {
                context.contentResolver.openFileDescriptor(uri, "rw")?.use { descriptor ->
                    val exif = ExifInterface(descriptor.fileDescriptor)
                    exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formatted)
                    exif.saveAttributes()
                }
            } catch (_: SecurityException) {
                // Best effort: a provider may not allow writing EXIF back.
            } catch (_: IOException) {
                // Best effort: a format or provider may not support EXIF writing.
            }
        }

        private fun displayNameFor(treeUri: String): String {
            val documentId =
                try {
                    DocumentsContract.getTreeDocumentId(treeUri.toUri())
                } catch (_: IllegalArgumentException) {
                    treeUri.toUri().lastPathSegment.orEmpty()
                }
            val path = documentId.substringAfter(':', documentId)
            return path.substringAfterLast('/').takeIf { it.isNotBlank() } ?: path
        }

        private companion object {
            val EXIF_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")
            val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

            fun mimeTypeFor(filename: String): String =
                when (filename.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "application/octet-stream"
                }
        }
    }
