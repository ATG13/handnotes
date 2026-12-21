package io.github.atg13.handnotes.ui

import io.github.atg13.handnotes.settings.InMemoryThemeStore
import io.github.atg13.handnotes.settings.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialThemeComesFromStore() =
        runTest(dispatcher) {
            val store = InMemoryThemeStore(ThemeMode.DARK)

            val viewModel = AppViewModel(store)
            advanceUntilIdle()

            assertEquals(ThemeMode.DARK, viewModel.themeMode.value)
        }

    @Test
    fun storeUpdatesPropagateToStateFlow() =
        runTest(dispatcher) {
            val store = InMemoryThemeStore(ThemeMode.SYSTEM)
            val viewModel = AppViewModel(store)
            advanceUntilIdle()
            assertEquals(ThemeMode.SYSTEM, viewModel.themeMode.value)

            store.setThemeMode(ThemeMode.LIGHT)
            advanceUntilIdle()
            assertEquals(ThemeMode.LIGHT, viewModel.themeMode.value)

            store.setThemeMode(ThemeMode.DARK)
            advanceUntilIdle()
            assertEquals(ThemeMode.DARK, viewModel.themeMode.value)
        }
}
