package io.github.atg13.handnotes.storage

import io.github.atg13.handnotes.di.ApplicationScope
import io.github.atg13.handnotes.library.ConfiguredFolder
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.NoteFolder
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.library.ScanResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NoteRepository
    @Inject
    constructor(
        private val dao: NoteDao,
        private val noteFolder: NoteFolder,
        val clock: Clock,
        @param:ApplicationScope val scope: CoroutineScope,
    ) {
        val folder: Flow<ConfiguredFolder?> = noteFolder.folder

        val notes: Flow<List<Note>> =
            dao.observeAll().map { entities -> entities.map { it.toDomain() } }

        suspend fun rescan(): ScanResult {
            if (noteFolder.folder.first() == null) return ScanResult.NotConfigured
            val images = noteFolder.listImages() ?: return ScanResult.FolderUnavailable
            val existing = dao.getAll().associateBy { it.id }
            val imageIds = images.map { it.filename }.toSet()
            val toUpsert =
                images.map { image ->
                    val previous = existing[image.filename]
                    if (previous == null) {
                        NoteEntity(
                            id = image.filename,
                            contentUri = image.contentUri,
                            capturedAt = image.capturedAt,
                            caption = "",
                            tags = "",
                            ocrText = "",
                            ocrState = OcrState.Pending.toString(),
                        )
                    } else {
                        previous.copy(
                            contentUri = image.contentUri,
                            capturedAt = image.capturedAt,
                        )
                    }
                }
            dao.upsertAll(toUpsert)
            existing.keys
                .filter { it !in imageIds }
                .forEach { dao.deleteById(it) }
            return ScanResult.Synced(images.size)
        }

        suspend fun setFolder(treeUri: String): ScanResult {
            noteFolder.setFolder(treeUri)
            return rescan()
        }
    }

private fun NoteEntity.toDomain(): Note =
    Note(
        id = id,
        contentUri = contentUri,
        capturedAt = capturedAt,
        caption = caption,
        tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        ocrText = ocrText,
        ocrState = OcrState.fromName(ocrState),
    )
