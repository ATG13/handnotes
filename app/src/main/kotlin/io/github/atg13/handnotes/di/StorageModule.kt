package io.github.atg13.handnotes.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.atg13.handnotes.library.ImageCropper
import io.github.atg13.handnotes.library.NoteFolder
import io.github.atg13.handnotes.library.UriContentReader
import io.github.atg13.handnotes.storage.BitmapImageCropper
import io.github.atg13.handnotes.storage.ContentUriReader
import io.github.atg13.handnotes.storage.SafNoteFolder
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {
    @Binds
    @Singleton
    abstract fun bindNoteFolder(folder: SafNoteFolder): NoteFolder

    @Binds
    @Singleton
    abstract fun bindUriContentReader(reader: ContentUriReader): UriContentReader

    @Binds
    @Singleton
    abstract fun bindImageCropper(cropper: BitmapImageCropper): ImageCropper
}
