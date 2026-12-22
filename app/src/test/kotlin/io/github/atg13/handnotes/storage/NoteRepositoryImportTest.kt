package io.github.atg13.handnotes.storage

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.AddOutcome
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.ocr.FakeOcrEngine
import io.github.atg13.handnotes.ocr.OcrResult
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class NoteRepositoryImportTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var dao: NoteDao
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var uriReader: FakeUriContentReader
    private lateinit var imageCropper: FakeImageCropper
    private lateinit var ocrEngine: FakeOcrEngine
    private lateinit var ocrScope: TestScope
    private lateinit var repository: NoteRepository
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC)

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    HandnotesDatabase::class.java,
                ).allowMainThreadQueries()
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .build()
        dao = db.noteDao()
        folder = InMemoryNoteFolder()
        uriReader = FakeUriContentReader()
        imageCropper = FakeImageCropper()
        ocrEngine = FakeOcrEngine()
        ocrScope = TestScope(StandardTestDispatcher())
        repository = NoteRepository(dao, folder, ocrEngine, ocrScope, uriReader, imageCropper, clock)
    }

    @After
    fun tearDown() {
        ocrScope.cancel()
        db.close()
    }

    @Test
    fun addImageFromUriStoresPngSchedulesOcrAndShowsNote() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.writeCapturedAt = 7777L
            uriReader.responses["content://picker/img"] = PNG_BYTES
            ocrEngine.result = OcrResult.Success("  Scanned text  ")

            val outcome = repository.addImageFromUri("content://picker/img")

            assertEquals(AddOutcome.Added("handnote_1000000.png"), outcome)
            assertEquals(
                listOf("handnote_1000000.png"),
                folder.listImages()?.map { it.filename },
            )
            assertEquals(
                PNG_BYTES.toList(),
                folder.readImage("handnote_1000000.png")?.toList(),
            )
            assertEquals(listOf("content://picker/img"), uriReader.calls)
            assertTrue(imageCropper.calls.isEmpty())
            assertEquals(
                Note(
                    id = "handnote_1000000.png",
                    contentUri = "content://doc/handnote_1000000.png",
                    capturedAt = 7777L,
                    caption = "",
                    tags = emptyList(),
                    ocrText = "",
                    ocrState = OcrState.Pending,
                ),
                repository.notes.first().single(),
            )

            ocrScope.advanceUntilIdle()

            assertEquals(listOf("content://doc/handnote_1000000.png"), ocrEngine.calls)
            assertEquals(
                "Scanned text",
                repository.notes
                    .first()
                    .single()
                    .ocrText,
            )
            assertEquals(
                OcrState.Done,
                repository.notes
                    .first()
                    .single()
                    .ocrState,
            )
        }

    @Test
    fun addImageFromUriUsesDetectedExtensionForJpgAndWebp() =
        runTest {
            folder.setFolder("content://tree/notes")
            uriReader.responses["u/jpg"] = JPEG_BYTES
            uriReader.responses["u/webp"] = WEBP_BYTES

            assertEquals(AddOutcome.Added("handnote_1000000.jpg"), repository.addImageFromUri("u/jpg"))
            assertEquals(AddOutcome.Added("handnote_1000000.webp"), repository.addImageFromUri("u/webp"))
            assertEquals(
                listOf("handnote_1000000.jpg", "handnote_1000000.webp"),
                folder.listImages()?.map { it.filename },
            )
        }

    @Test
    fun addImageFromUriSuffixesFilenameOnCollision() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("handnote_1000000.png", "content://doc/existing", 500L))
            uriReader.responses["u/img"] = PNG_BYTES

            assertEquals(AddOutcome.Added("handnote_1000000_1.png"), repository.addImageFromUri("u/img"))
            assertEquals(AddOutcome.Added("handnote_1000000_2.png"), repository.addImageFromUri("u/img"))
            assertTrue(folder.listImages()?.any { it.filename == "handnote_1000000.png" } == true)
        }

    @Test
    fun addImageFromUriReturnsNoFolderWhenFolderMissingOrListingFails() =
        runTest {
            uriReader.responses["u/img"] = PNG_BYTES

            assertEquals(AddOutcome.NoFolder, repository.addImageFromUri("u/img"))
            assertTrue(uriReader.calls.isEmpty())

            folder.setFolder("content://tree/notes")
            folder.unavailable = true

            assertEquals(AddOutcome.NoFolder, repository.addImageFromUri("u/img"))
            assertTrue(folder.listImages() == null)
        }

    @Test
    fun addImageFromUriReturnsUnreadableWhenReaderOrFormatFails() =
        runTest {
            folder.setFolder("content://tree/notes")
            uriReader.responses["u/unknown"] = "GIF89a".toByteArray()

            assertEquals(AddOutcome.UnreadableImage, repository.addImageFromUri("u/missing"))
            assertEquals(AddOutcome.UnreadableImage, repository.addImageFromUri("u/unknown"))
            assertEquals(listOf("u/missing", "u/unknown"), uriReader.calls)
            assertTrue(folder.listImages()?.isEmpty() == true)
            assertTrue(repository.notes.first().isEmpty())
        }

    @Test
    fun addImageFromUriReturnsWriteFailedWithoutAddingNote() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.failWrite = true
            uriReader.responses["u/img"] = PNG_BYTES

            assertEquals(AddOutcome.WriteFailed, repository.addImageFromUri("u/img"))
            assertTrue(repository.notes.first().isEmpty())
            assertTrue(folder.listImages()?.isEmpty() == true)
            ocrScope.advanceUntilIdle()
            assertTrue(ocrEngine.calls.isEmpty())
        }

    @Test
    fun addImageFromUriWithCropStoresCroppedBytesAndDetectsFormat() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.writeCapturedAt = 8888L
            uriReader.responses["u/crop"] = JPEG_BYTES
            imageCropper.result = PNG_BYTES
            val transform =
                ImageTransform(
                    crop = CropRect(left = 0.1f, top = 0.2f, right = 0.8f, bottom = 0.9f),
                    rotationDegrees = 180,
                )

            val outcome = repository.addImageFromUri("u/crop", transform)

            assertEquals(AddOutcome.Added("handnote_1000000.png"), outcome)
            assertEquals(1, imageCropper.calls.size)
            assertEquals(
                JPEG_BYTES.toList(),
                imageCropper.calls
                    .single()
                    .first
                    .toList(),
            )
            assertEquals(transform, imageCropper.calls.single().second)
            assertEquals(
                PNG_BYTES.toList(),
                folder.readImage("handnote_1000000.png")?.toList(),
            )
            assertEquals(
                Note(
                    id = "handnote_1000000.png",
                    contentUri = "content://doc/handnote_1000000.png",
                    capturedAt = 8888L,
                    caption = "",
                    tags = emptyList(),
                    ocrText = "",
                    ocrState = OcrState.Pending,
                ),
                repository.notes.first().single(),
            )
        }

    @Test
    fun addImageFromUriWithCropReturnsUnreadableWhenCropFails() =
        runTest {
            folder.setFolder("content://tree/notes")
            uriReader.responses["u/crop"] = PNG_BYTES
            imageCropper.result = null
            val transform = ImageTransform(crop = CropRect(left = 0.25f, top = 0.25f, right = 0.75f, bottom = 0.75f))

            assertEquals(AddOutcome.UnreadableImage, repository.addImageFromUri("u/crop", transform))

            assertEquals(1, imageCropper.calls.size)
            assertTrue(folder.listImages()?.isEmpty() == true)
            assertTrue(repository.notes.first().isEmpty())
        }
}

private val PNG_BYTES = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x42)
private val JPEG_BYTES = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
private val WEBP_BYTES =
    "RIFF".toByteArray() + byteArrayOf(0x24, 0x00, 0x00, 0x00) + "WEBP".toByteArray() + byteArrayOf(0x56)
