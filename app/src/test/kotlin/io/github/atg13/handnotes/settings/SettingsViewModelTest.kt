package io.github.atg13.handnotes.settings

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.ocr.FakeOcrEngine
import io.github.atg13.handnotes.storage.FakeImageCropper
import io.github.atg13.handnotes.storage.FakeUriContentReader
import io.github.atg13.handnotes.storage.HandnotesDatabase
import io.github.atg13.handnotes.storage.InMemoryNoteFolder
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
class SettingsViewModelTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var uriReader: FakeUriContentReader
    private lateinit var ocrEngine: FakeOcrEngine
    private lateinit var repository: NoteRepository
    private lateinit var themeStore: InMemoryThemeStore
    private lateinit var viewModel: SettingsViewModel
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
        uriReader = FakeUriContentReader()
        ocrEngine = FakeOcrEngine()
        themeStore = InMemoryThemeStore()
        repository =
            NoteRepository(
                db.noteDao(),
                folder,
                ocrEngine,
                CoroutineScope(Dispatchers.Unconfined),
                uriReader,
                FakeImageCropper(),
                clock,
            )
    }

    private fun createViewModel() = SettingsViewModel(repository, themeStore)

    private fun TestScope.startCollecting() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect {}
        }
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateReflectsThemeFolderAndIndexedNotes() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 2000L))
            repository.rescan()
            themeStore = InMemoryThemeStore(ThemeMode.LIGHT)

            viewModel = createViewModel()
            startCollecting()
            advanceUntilIdle()

            assertEquals(
                SettingsUiState(
                    themeMode = ThemeMode.LIGHT,
                    folderName = "Handnotes",
                    noteCount = 2,
                    scanning = false,
                    error = null,
                ),
                viewModel.state.value,
            )
        }

    @Test
    fun onThemeSelectedUpdatesStoreAndState() =
        runTest(dispatcher) {
            viewModel = createViewModel()
            startCollecting()
            advanceUntilIdle()

            viewModel.onThemeSelected(ThemeMode.DARK)
            advanceUntilIdle()

            assertEquals(listOf(ThemeMode.DARK), themeStore.recorded)
            assertEquals(ThemeMode.DARK, viewModel.state.value.themeMode)
        }

    @Test
    fun onFolderChosenStoresFolderScansImagesAndUpdatesState() =
        runTest(dispatcher) {
            viewModel = createViewModel()
            startCollecting()
            advanceUntilIdle()
            assertEquals(null, viewModel.state.value.folderName)
            assertEquals(0, viewModel.state.value.noteCount)
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 2000L))

            viewModel.onFolderChosen("content://tree/notes")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("Handnotes", state.folderName)
            assertEquals(2, state.noteCount)
            assertEquals(false, state.scanning)
            assertEquals(null, state.error)
        }

    @Test
    fun onFolderChosenWhenFolderUnavailableSetsError() =
        runTest(dispatcher) {
            folder.failList = true
            viewModel = createViewModel()
            startCollecting()
            advanceUntilIdle()

            viewModel.onFolderChosen("content://tree/notes")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(SettingsError.FolderUnavailable, state.error)
            assertEquals(false, state.scanning)
            assertEquals("Handnotes", state.folderName)
            assertEquals(0, state.noteCount)
        }

    @Test
    fun onRescanPicksUpNewImageAndClearsPriorError() =
        runTest(dispatcher) {
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            folder.failList = true
            viewModel = createViewModel()
            startCollecting()
            advanceUntilIdle()

            viewModel.onFolderChosen("content://tree/notes")
            advanceUntilIdle()
            assertEquals(SettingsError.FolderUnavailable, viewModel.state.value.error)
            assertEquals(0, viewModel.state.value.noteCount)

            folder.failList = false
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 2000L))
            viewModel.onRescan()
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(null, state.error)
            assertEquals("Handnotes", state.folderName)
            assertEquals(2, state.noteCount)
            assertEquals(false, state.scanning)
        }

    @Test
    fun onRescanReportsScanningWhileFolderListingIsInFlight() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            viewModel = createViewModel()
            startCollecting()
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            folder.listGate = gate

            viewModel.onRescan()
            runCurrent()

            assertEquals(true, viewModel.state.value.scanning)

            folder.listGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.scanning)
            assertEquals(1, viewModel.state.value.noteCount)
        }

    @Test
    fun onRescanWithoutFolderClearsErrorAndShowsNoFolder() =
        runTest(dispatcher) {
            folder.failList = true
            viewModel = createViewModel()
            startCollecting()
            advanceUntilIdle()
            viewModel.onFolderChosen("content://tree/notes")
            advanceUntilIdle()
            assertEquals(SettingsError.FolderUnavailable, viewModel.state.value.error)

            folder.failList = false
            folder.clearFolder()
            viewModel.onRescan()
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(null, state.error)
            assertEquals(null, state.folderName)
            assertEquals(0, state.noteCount)
            assertEquals(false, state.scanning)
        }
}
