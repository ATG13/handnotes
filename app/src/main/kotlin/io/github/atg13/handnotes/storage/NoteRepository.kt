package io.github.atg13.handnotes.storage

import io.github.atg13.handnotes.di.ApplicationScope
import io.github.atg13.handnotes.library.AddOutcome
import io.github.atg13.handnotes.library.ConfiguredFolder
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.ImageCropper
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.NoteFolder
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.library.ScanResult
import io.github.atg13.handnotes.library.UriContentReader
import io.github.atg13.handnotes.library.detectImageExtension
import io.github.atg13.handnotes.ocr.OcrEngine
import io.github.atg13.handnotes.ocr.OcrResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NoteRepository
    @Inject
    constructor(
        private val dao: NoteDao,
        private val noteFolder: NoteFolder,
        private val ocrEngine: OcrEngine,
        @param:ApplicationScope private val scope: CoroutineScope,
        private val uriReader: UriContentReader,
        private val imageCropper: ImageCropper,
        private val clock: Clock,
    ) {
        private val ocrMutex = Mutex()

        val folder: Flow<ConfiguredFolder?> = noteFolder.folder

        val notes: Flow<List<Note>> =
            dao.observeAll().map { entities -> entities.map { it.toDomain() } }

        fun observeNote(id: String): Flow<Note?> = dao.observeById(id).map { it?.toDomain() }

        suspend fun updateMetadata(
            noteId: String,
            caption: String,
            tags: List<String>,
            ocrText: String,
        ) {
            dao.updateMetadata(noteId, caption, tags.joinToString(","), ocrText)
        }

        suspend fun retryOcr(noteId: String) {
            if (dao.getById(noteId) == null) return
            dao.updateOcrState(noteId, OcrState.Pending.toString())
            scope.launch { processPendingOcr() }
        }

        suspend fun deleteNote(noteId: String): Boolean {
            if (dao.getById(noteId) == null) return false
            if (!noteFolder.deleteImage(noteId)) return false
            dao.deleteById(noteId)
            return true
        }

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
            if (dao.hasPendingOcr()) {
                scope.launch { processPendingOcr() }
            }
            return ScanResult.Synced(images.size)
        }

        suspend fun setFolder(treeUri: String): ScanResult {
            noteFolder.setFolder(treeUri)
            return rescan()
        }

        suspend fun addImageFromUri(
            uri: String,
            transform: ImageTransform? = null,
        ): AddOutcome {
            if (noteFolder.folder.first() == null) return AddOutcome.NoFolder
            val original = uriReader.readBytes(uri)
            val bytes =
                when {
                    original == null -> null
                    transform == null -> original
                    else -> imageCropper.transform(original, transform)
                }
            val extension = bytes?.let(::detectImageExtension)
            if (bytes == null || extension == null) return AddOutcome.UnreadableImage
            val existing = noteFolder.listImages() ?: return AddOutcome.NoFolder
            return saveImage(existing, bytes, extension)
        }

        suspend fun editImage(
            noteId: String,
            transform: ImageTransform,
        ): Boolean {
            if (!transform.isValid()) return false
            val existing = dao.getById(noteId) ?: return false
            val written =
                transformStoredImage(existing, transform) ?: return false
            if (existing.ocrTextEdited) {
                dao.updateContentUri(noteId, written.contentUri)
            } else {
                dao.updateAfterImageEdit(noteId, written.contentUri)
                scope.launch { processPendingOcr() }
            }
            return true
        }

        private suspend fun transformStoredImage(
            existing: NoteEntity,
            transform: ImageTransform,
        ): FolderImage? {
            val original = noteFolder.readImage(existing.id) ?: return null
            val edited = imageCropper.transform(original, transform) ?: return null
            return noteFolder.overwriteImage(existing.id, edited, existing.capturedAt)
        }

        private suspend fun saveImage(
            existing: List<FolderImage>,
            bytes: ByteArray,
            extension: String,
        ): AddOutcome {
            val filename = uniqueFilename(existing, extension)
            val written = noteFolder.writeImage(filename, bytes) ?: return AddOutcome.WriteFailed
            dao.upsert(
                NoteEntity(
                    id = written.filename,
                    contentUri = written.contentUri,
                    capturedAt = written.capturedAt,
                    caption = "",
                    tags = "",
                    ocrText = "",
                    ocrState = OcrState.Pending.toString(),
                ),
            )
            scope.launch { processPendingOcr() }
            return AddOutcome.Added(written.filename)
        }

        private fun uniqueFilename(
            existing: List<FolderImage>,
            extension: String,
        ): String {
            val base = "handnote_${clock.millis()}"
            if (existing.none { it.filename == "$base.$extension" }) return "$base.$extension"
            var suffix = 1
            while (existing.any { it.filename == "${base}_$suffix.$extension" }) {
                suffix++
            }
            return "${base}_$suffix.$extension"
        }

        private suspend fun processPendingOcr() {
            ocrMutex.withLock {
                dao.resetProcessingOcr()
                while (true) {
                    val note = dao.nextPendingOcr() ?: break
                    dao.updateOcrState(note.id, OcrState.Processing.toString())
                    when (val result = ocrEngine.recognize(note.contentUri)) {
                        is OcrResult.Success -> {
                            dao.updateOcr(note.id, result.text.trim(), OcrState.Done.toString())
                        }

                        is OcrResult.Failure -> {
                            dao.updateOcrState(note.id, OcrState.Failed.toString())
                        }
                    }
                }
            }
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
