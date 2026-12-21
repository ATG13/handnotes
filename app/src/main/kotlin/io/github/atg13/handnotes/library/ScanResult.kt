package io.github.atg13.handnotes.library

sealed interface ScanResult {
    data class Synced(
        val count: Int,
    ) : ScanResult

    data object NotConfigured : ScanResult

    data object FolderUnavailable : ScanResult
}
