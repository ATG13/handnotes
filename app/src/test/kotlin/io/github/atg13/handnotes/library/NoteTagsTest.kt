package io.github.atg13.handnotes.library

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteTagsTest {
    @Test
    fun parseTagsTrimsAndDropsBlankEntries() {
        assertEquals(
            listOf("algebra", "history"),
            parseTags(" algebra , history ,,  "),
        )
    }

    @Test
    fun parseTagsDeduplicatesPreservingFirstOrder() {
        assertEquals(
            listOf("math", "algebra", "geometry"),
            parseTags("math, algebra, math, geometry, algebra"),
        )
    }

    @Test
    fun parseTagsEmptyOrBlankInputReturnsEmptyList() {
        assertEquals(emptyList<String>(), parseTags(""))
        assertEquals(emptyList<String>(), parseTags("   "))
    }

    @Test
    fun parseTagsSingleTagWithoutCommasReturnsIt() {
        assertEquals(listOf("chemistry"), parseTags("chemistry"))
    }
}
