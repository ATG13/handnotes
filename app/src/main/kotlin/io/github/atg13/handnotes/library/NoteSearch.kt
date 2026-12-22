package io.github.atg13.handnotes.library

import java.text.Normalizer
import java.util.Locale

private const val MIN_FUZZY_LENGTH = 3
private const val MIN_PHONETIC_LENGTH = 5
private const val SHORT_WORD_MAX_LENGTH = 4
private const val MEDIUM_WORD_MAX_LENGTH = 6
private const val SHORT_WORD_EDITS = 1
private const val MEDIUM_WORD_EDITS = 2
private const val LONG_WORD_EDITS = 3
private const val EDGE_PUNCTUATION = ".,;:!?()[]{}\"'"

/**
 * Case-insensitive, whitespace-token AND search across OCR text, caption and tags. Each term matches
 * exact substrings, prefixes, near spellings (edit distance) or, for longer words, words that sound
 * the same, so common OCR misreads and typos still find the note.
 */
fun searchNotes(
    notes: List<Note>,
    query: String,
): List<Note> {
    if (query.isBlank()) return notes
    val terms = queryTerms(query)
    if (terms.isEmpty()) return emptyList()
    return notes.filter { note -> matchesNote(note, terms) }
}

private data class QueryTerm(
    val raw: String,
    val token: Token?,
)

private data class Token(
    val raw: String,
    val canonical: String,
    val phonetic: String,
)

private fun queryTerms(query: String): List<QueryTerm> =
    query
        .trim()
        .split(Regex("\\s+"))
        .map { chunk ->
            val raw = chunk.lowercase(Locale.ROOT)
            val trimmed = raw.trim { it in EDGE_PUNCTUATION }
            if (trimmed.isNotEmpty() && trimmed.all { it.isLetterOrDigit() }) {
                QueryTerm(raw, toToken(trimmed))
            } else {
                QueryTerm(raw, null)
            }
        }

private fun matchesNote(
    note: Note,
    terms: List<QueryTerm>,
): Boolean {
    val fields = listOf(note.ocrText, note.caption, note.tags.joinToString(" "))
    val rawHaystack = fields.joinToString("\n").lowercase(Locale.ROOT)
    val tokens = fields.flatMap(::tokenize)
    return terms.all { term ->
        rawHaystack.contains(term.raw) ||
            (term.token != null && tokens.any { token -> matchesToken(term.token, token) })
    }
}

private fun matchesToken(
    query: Token,
    candidate: Token,
): Boolean {
    val queryIsLongEnough = query.raw.length >= MIN_FUZZY_LENGTH
    val substringOrPrefix =
        candidate.raw.contains(query.raw) ||
            (
                queryIsLongEnough &&
                    (
                        candidate.canonical.contains(query.canonical) ||
                            candidate.raw.startsWith(query.raw) ||
                            candidate.canonical.startsWith(query.canonical)
                    )
            )
    return substringOrPrefix ||
        fuzzyMatch(query.canonical, candidate.canonical) ||
        phoneticMatch(query, candidate)
}

private fun phoneticMatch(
    query: Token,
    candidate: Token,
): Boolean =
    query.raw.length >= MIN_PHONETIC_LENGTH &&
        candidate.raw.length >= MIN_PHONETIC_LENGTH &&
        query.phonetic.isNotEmpty() &&
        query.phonetic == candidate.phonetic

private fun fuzzyMatch(
    query: String,
    candidate: String,
): Boolean {
    if (query.length < MIN_FUZZY_LENGTH || candidate.length < MIN_FUZZY_LENGTH) return false
    val longest = maxOf(query.length, candidate.length)
    val allowed =
        when {
            longest <= SHORT_WORD_MAX_LENGTH -> SHORT_WORD_EDITS
            longest <= MEDIUM_WORD_MAX_LENGTH -> MEDIUM_WORD_EDITS
            else -> LONG_WORD_EDITS
        }
    if (longest - minOf(query.length, candidate.length) > allowed) return false
    return withinEditDistance(query, candidate, allowed)
}

private fun withinEditDistance(
    query: String,
    candidate: String,
    limit: Int,
): Boolean {
    var previousPrevious = IntArray(candidate.length + 1)
    var previous = IntArray(candidate.length + 1) { it }
    for (i in 1..query.length) {
        val current = IntArray(candidate.length + 1)
        current[0] = i
        var rowMinimum = i
        for (j in 1..candidate.length) {
            val substitution = if (query[i - 1] == candidate[j - 1]) 0 else 1
            var distance =
                minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + substitution,
                )
            if (isTransposition(query, candidate, i, j)) {
                distance = minOf(distance, previousPrevious[j - 2] + 1)
            }
            current[j] = distance
            rowMinimum = minOf(rowMinimum, distance)
        }
        if (rowMinimum > limit) return false
        previousPrevious = previous
        previous = current
    }
    return previous[candidate.length] <= limit
}

private fun isTransposition(
    query: String,
    candidate: String,
    i: Int,
    j: Int,
): Boolean {
    if (i <= 1 || j <= 1) return false
    return query[i - 1] == candidate[j - 2] && query[i - 2] == candidate[j - 1]
}

private fun tokenize(text: String): List<Token> {
    if (text.isBlank()) return emptyList()
    val normalized =
        Normalizer
            .normalize(text, Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
    return normalized
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .map(::toToken)
}

private fun toToken(raw: String): Token =
    Token(
        raw = raw,
        canonical = canonicalize(raw),
        phonetic = soundex(raw),
    )

private fun canonicalize(word: String): String {
    val mapped =
        buildString(word.length) {
            for (char in word) {
                append(
                    when (char) {
                        '0' -> 'o'
                        '1' -> 'i'
                        '2' -> 'z'
                        '4' -> 'a'
                        '5' -> 's'
                        '6' -> 'b'
                        '7' -> 't'
                        '8' -> 'b'
                        '9' -> 'g'
                        'l' -> 'i'
                        else -> char
                    },
                )
            }
        }
    return mapped
        .replace("rn", "m")
        .replace("vv", "w")
}

private fun soundex(word: String): String {
    if (word.isEmpty() || word.any { !it.isLetter() }) return ""
    val first = word.first()
    val builder = StringBuilder(word.length)
    builder.append(first)
    var previousCode = soundexCode(first)
    for (index in 1 until word.length) {
        val code = soundexCode(word[index])
        when {
            code == '0' -> {
                previousCode = code
            }

            code != previousCode -> {
                builder.append(code)
                previousCode = code
            }
        }
        if (builder.length == SOUNDEX_LENGTH) break
    }
    while (builder.length < SOUNDEX_LENGTH) builder.append('0')
    return builder.toString()
}

private fun soundexCode(char: Char): Char =
    when (char) {
        in "bfpv" -> '1'
        in "cgjkqsxz" -> '2'
        in "dt" -> '3'
        'l' -> '4'
        in "mn" -> '5'
        'r' -> '6'
        else -> '0'
    }

private const val SOUNDEX_LENGTH = 4
