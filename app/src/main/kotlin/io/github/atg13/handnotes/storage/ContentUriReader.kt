package io.github.atg13.handnotes.storage

import android.content.Context
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.atg13.handnotes.library.UriContentReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentUriReader
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : UriContentReader {
        override suspend fun readBytes(uri: String): ByteArray? =
            withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri.toUri())?.use { it.readBytes() }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
    }
