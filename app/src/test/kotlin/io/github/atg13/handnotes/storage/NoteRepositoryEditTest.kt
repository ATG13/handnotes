package io.github.atg13.handnotes.storage

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.ocr.FakeOcrEngine
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class NoteRepositoryEditTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var dao: NoteDao
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var imageCropper: FakeImageCropper
    private val ocrEngine = FakeOcrEngine()
    private lateinit var ocrScope: TestScope
    private lateinit var repository: NoteRepository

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
        imageCropper = FakeImageCropper()
        ocrScope = TestScope(StandardTestDispatcher())
        repository =
            NoteRepository(
                dao,
                folder,
                ocrEngine,
                ocrScope,
                FakeUriContentReader(),
                imageCropper,
                Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC),
            )
    }

    @After
    fun tearDown() {
        ocrScope.cancel()
        db.close()
    }

    @Test
    fun editImageOverwritesExistingFilePreservingMetadataAndRequeuesOcr() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a.jpg",
                    capturedAt = 1000L,
                    caption = "Keep",
                    tags = "school,exam",
                    ocrText = "Old ocr",
                    ocrState = "Done",
                    ocrTextEdited = false,
                ),
            )
            val editedBytes = byteArrayOf(9, 8, 7)
            imageCropper.result = editedBytes
            val transform =
                ImageTransform(
                    crop = CropRect(left = 0.1f, top = 0.2f, right = 0.8f, bottom = 0.9f),
                    rotationDegrees = 90,
                )

            val edited = repository.editImage("a.jpg", transform)

            assertTrue(edited)
            assertEquals(
                listOf<Byte>(1),
                imageCropper.calls
                    .single()
                    .first
                    .toList(),
            )
            assertEquals(transform, imageCropper.calls.single().second)
            assertEquals(editedBytes.toList(), folder.readImage("a.jpg")?.toList())
            assertEquals(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a.jpg",
                    capturedAt = 1000L,
                    caption = "Keep",
                    tags = "school,exam",
                    ocrText = "Old ocr",
                    ocrState = "Pending",
                    ocrTextEdited = false,
                ),
                dao.getById("a.jpg"),
            )
            assertTrue(ocrEngine.calls.isEmpty())

            ocrScope.advanceUntilIdle()

            assertEquals(listOf("content://doc/a.jpg"), ocrEngine.calls)
        }

    @Test
    fun editImageKeepsEditedOcrTextWithoutReindexing() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a.jpg",
                    capturedAt = 1000L,
                    caption = "Keep",
                    tags = "",
                    ocrText = "Reviewed text",
                    ocrState = "Done",
                    ocrTextEdited = true,
                ),
            )
            imageCropper.result = byteArrayOf(9, 8, 7)

            val edited = repository.editImage("a.jpg", ImageTransform(rotationDegrees = 270))

            assertTrue(edited)
            assertEquals(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a.jpg",
                    capturedAt = 1000L,
                    caption = "Keep",
                    tags = "",
                    ocrText = "Reviewed text",
                    ocrState = "Done",
                    ocrTextEdited = true,
                ),
                dao.getById("a.jpg"),
            )
            ocrScope.advanceUntilIdle()
            assertTrue(ocrEngine.calls.isEmpty())
        }

    @Test
    fun editImageReturnsFalseWhenNoteOrImageOrTransformIsInvalid() =
        runTest {
            val transform = ImageTransform(rotationDegrees = 90)
            assertEquals(false, repository.editImage("missing.jpg", transform))

            folder.setFolder("content://tree/notes")
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a.jpg",
                    capturedAt = 1000L,
                    caption = "Keep",
                    tags = "",
                    ocrText = "",
                    ocrState = "Done",
                ),
            )
            assertEquals(false, repository.editImage("a.jpg", transform))

            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            imageCropper.result = byteArrayOf(9)
            assertEquals(false, repository.editImage("a.jpg", ImageTransform(rotationDegrees = 45)))
            assertTrue(imageCropper.calls.isEmpty())

            imageCropper.result = null
            assertEquals(false, repository.editImage("a.jpg", transform))
            assertEquals(listOf<Byte>(1), folder.readImage("a.jpg")?.toList())
            assertTrue(ocrEngine.calls.isEmpty())
        }

    @Test
    fun editImageReturnsFalseAndKeepsFileWhenOverwriteFails() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            folder.failWrite = true
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a.jpg",
                    capturedAt = 1000L,
                    caption = "Keep",
                    tags = "",
                    ocrText = "Old ocr",
                    ocrState = "Done",
                ),
            )
            imageCropper.result = byteArrayOf(9, 8, 7)

            assertFalse(repository.editImage("a.jpg", ImageTransform(rotationDegrees = 180)))

            assertEquals(listOf<Byte>(1), folder.readImage("a.jpg")?.toList())
            assertEquals("Done", dao.getById("a.jpg")?.ocrState)
            assertEquals("Old ocr", dao.getById("a.jpg")?.ocrText)
            assertTrue(ocrEngine.calls.isEmpty())
        }
}
