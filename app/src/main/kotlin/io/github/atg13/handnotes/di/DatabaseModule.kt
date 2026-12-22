package io.github.atg13.handnotes.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.atg13.handnotes.storage.HandnotesDatabase
import io.github.atg13.handnotes.storage.NoteDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): HandnotesDatabase =
        Room
            .databaseBuilder(context, HandnotesDatabase::class.java, "handnotes.db")
            .addMigrations(HandnotesDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideNoteDao(db: HandnotesDatabase): NoteDao = db.noteDao()
}
