package io.github.atg13.handnotes.library

fun parseTags(input: String): List<String> =
    input
        .split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
