package io.github.atg13.handnotes.library

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteSearchTest {
    private fun note(
        id: String,
        ocrText: String = "",
        caption: String = "",
        tags: List<String> = emptyList(),
    ) = Note(
        id = id,
        contentUri = "content://doc/$id",
        capturedAt = 1000L,
        caption = caption,
        tags = tags,
        ocrText = ocrText,
        ocrState = OcrState.Done,
    )

    @Test
    fun blankQueryReturnsAllNotesUnchanged() {
        val notes =
            listOf(
                note("a.jpg", ocrText = "alpha"),
                note("b.jpg", caption = "beta"),
            )

        assertEquals(notes, searchNotes(notes, ""))
        assertEquals(notes, searchNotes(notes, "   "))
    }

    @Test
    fun matchesCaseInsensitively() {
        val notes = listOf(note("a.jpg", ocrText = "Photosynthesis Notes"))

        assertEquals(notes, searchNotes(notes, "photosynthesis"))
        assertEquals(notes, searchNotes(notes, "PHOTOSYNTHESIS"))
    }

    @Test
    fun matchesCaption() {
        val notes = listOf(note("a.jpg", caption = "Biology revision"))

        assertEquals(notes, searchNotes(notes, "revision"))
    }

    @Test
    fun matchesTag() {
        val notes = listOf(note("a.jpg", tags = listOf("school", "exam")))

        assertEquals(notes, searchNotes(notes, "exam"))
    }

    @Test
    fun multipleTokensMatchAcrossDifferentFields() {
        val notes =
            listOf(
                note(
                    "a.jpg",
                    ocrText = "Cellular respiration",
                    caption = "Biology",
                    tags = listOf("exam"),
                ),
            )

        assertEquals(notes, searchNotes(notes, "respiration biology"))
        assertEquals(notes, searchNotes(notes, "biology exam"))
        assertEquals(emptyList<Note>(), searchNotes(notes, "respiration physics"))
    }

    @Test
    fun matchesSubstringWithinAField() {
        val notes = listOf(note("a.jpg", ocrText = "keyboard shortcuts"))

        assertEquals(notes, searchNotes(notes, "key"))
    }

    @Test
    fun nonMatchingTokenExcludesNote() {
        val notes = listOf(note("a.jpg", ocrText = "chemistry notes"))

        assertEquals(emptyList<Note>(), searchNotes(notes, "chemistry missing"))
    }

    @Test
    fun preservesInputOrder() {
        val matching = listOf(note("b.jpg", ocrText = "chem"), note("a.jpg", ocrText = "chem"))
        val notes = listOf(note("c.jpg", ocrText = "math")) + matching

        assertEquals(matching, searchNotes(notes, "chem"))
    }

    @Test
    fun matchesHandwrittenOcrMisreads() {
        val note =
            note(
                "a.jpg",
                ocrText = "· andrdl apb create\nME app\nSessfons\nrate care",
            )

        assertEquals(listOf(note), searchNotes(listOf(note), "android app"))
        assertEquals(listOf(note), searchNotes(listOf(note), "sessions"))
        assertEquals(listOf(note), searchNotes(listOf(note), "rate card"))
        assertEquals(listOf(note), searchNotes(listOf(note), "app"))
    }

    @Test
    fun matchesOcrLookalikeDigitsAndLetterPairs() {
        val note = note("a.jpg", ocrText = "Sessf0ns andrnoid")

        assertEquals(listOf(note), searchNotes(listOf(note), "sessions"))
        assertEquals(listOf(note), searchNotes(listOf(note), "android"))
    }

    @Test
    fun matchesSmallTypos() {
        val note = note("a.jpg", ocrText = "keyboard shortcuts\nNewton's laws")

        assertEquals(listOf(note), searchNotes(listOf(note), "keybord"))
        assertEquals(listOf(note), searchNotes(listOf(note), "newtun"))
        assertEquals(listOf(note), searchNotes(listOf(note), "shortcut"))
    }

    @Test
    fun matchesPhoneticSpellingErrors() {
        val note = note("a.jpg", ocrText = "banana smoothie")

        assertEquals(listOf(note), searchNotes(listOf(note), "bonono"))
    }

    @Test
    fun shortUnrelatedWordsDoNotFuzzyMatch() {
        val note = note("a.jpg", ocrText = "dog")

        assertEquals(emptyList<Note>(), searchNotes(listOf(note), "cat"))
        assertEquals(emptyList<Note>(), searchNotes(listOf(note), "task"))
    }

    @Test
    fun trailingPunctuationOnQueryDoesNotBreakMatching() {
        val note = note("a.jpg", ocrText = "task list")

        assertEquals(listOf(note), searchNotes(listOf(note), "task,"))
    }

    @Test
    fun numericQueryDoesNotMatchLookalikeLettersOrShortCanonicalSubstrings() {
        val note = note("a.jpg", ocrText = "index")

        assertEquals(emptyList<Note>(), searchNotes(listOf(note), "1"))
        assertEquals(emptyList<Note>(), searchNotes(listOf(note), "0"))
    }

    @Test
    fun punctuationOnlyQueryStillMatchesLiterally() {
        val cpp = note("a.jpg", ocrText = "C++ notes")
        val plain = note("b.jpg", ocrText = "cat notes")

        assertEquals(listOf(cpp), searchNotes(listOf(cpp, plain), "C++"))
    }
}
