package io.github.atg13.handnotes.gallery

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.storage.HandnotesDatabase
import io.github.atg13.handnotes.storage.InMemoryNoteFolder
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GalleryViewModelTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var repository: NoteRepository
    private lateinit var viewModel: GalleryViewModel
    private val dispatcher = UnconfinedTestDispatcher()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        db =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    HandnotesDatabase::class.java,
                ).allowMainThreadQueries()
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .build()
        folder = InMemoryNoteFolder()
        repository = NoteRepository(db.noteDao(), folder, clock, CoroutineScope(Dispatchers.Unconfined))
    }

    private fun createViewModel() = GalleryViewModel(repository, clock)

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun initialNoFolderShowsLoadingThenNoFolder() =
        runTest(dispatcher) {
            folder.holdFolder = true
            viewModel = createViewModel()

            assertEquals(GalleryContent.Loading, viewModel.state.value.content)

            folder.releaseFolder()
            advanceUntilIdle()
            assertEquals(GalleryContent.NoFolder, viewModel.state.value.content)
        }

    @Test
    fun folderWithImagesShowsNotesGroupedByDay() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("today.jpg", "content://doc/today", 1797853200000L))
            folder.addImage(FolderImage("yesterday.jpg", "content://doc/yesterday", 1797766800000L))

            viewModel = createViewModel()
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("Handnotes", state.folderName)
            assertEquals(false, state.scanning)
            val content = state.content as GalleryContent.Notes
            assertEquals(listOf("Today", "Yesterday"), content.sections.map { it.label })
            assertEquals(listOf("today.jpg"), content.sections[0].notes.map { it.id })
            assertEquals(listOf("yesterday.jpg"), content.sections[1].notes.map { it.id })
        }

    @Test
    fun onFolderChosenStoresFolderAndShowsNotes() =
        runTest(dispatcher) {
            viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(GalleryContent.NoFolder, viewModel.state.value.content)
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))

            viewModel.onFolderChosen("content://tree/notes")
            advanceUntilIdle()

            val content = viewModel.state.value.content as GalleryContent.Notes
            assertEquals(
                listOf("a.jpg"),
                content.sections
                    .single()
                    .notes
                    .map { it.id },
            )
            assertEquals("Handnotes", viewModel.state.value.folderName)
        }

    @Test
    fun unavailableFolderShowsFolderUnavailable() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.unavailable = true

            viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(GalleryContent.FolderUnavailable, viewModel.state.value.content)
        }

    @Test
    fun refreshKeepsContentWhileScanningThenPicksUpNewImage() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))
            viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(
                listOf("a.jpg"),
                (viewModel.state.value.content as GalleryContent.Notes)
                    .sections
                    .single()
                    .notes
                    .map { it.id },
            )
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 1797853300000L))
            val gate = CompletableDeferred<Unit>()
            folder.listGate = gate

            viewModel.onRefresh()
            runCurrent()

            val scanningState = viewModel.state.value
            assertEquals(true, scanningState.scanning)
            assertEquals(
                listOf("a.jpg"),
                (scanningState.content as GalleryContent.Notes)
                    .sections
                    .single()
                    .notes
                    .map { it.id },
            )

            folder.listGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            val doneState = viewModel.state.value
            assertEquals(false, doneState.scanning)
            assertEquals(
                listOf("b.jpg", "a.jpg"),
                (doneState.content as GalleryContent.Notes)
                    .sections
                    .single()
                    .notes
                    .map { it.id },
            )
        }
}
