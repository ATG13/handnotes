package io.github.atg13.handnotes.library

sealed interface OcrState {
    data object Pending : OcrState

    data object Processing : OcrState

    data object Done : OcrState

    data object Failed : OcrState

    companion object {
        fun fromName(name: String): OcrState =
            when (name) {
                "Processing" -> Processing
                "Done" -> Done
                "Failed" -> Failed
                else -> Pending
            }
    }
}
