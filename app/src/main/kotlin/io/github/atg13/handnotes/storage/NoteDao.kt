package io.github.atg13.handnotes.storage

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY capturedAt DESC, id DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY capturedAt DESC, id DESC")
    suspend fun getAll(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observeById(id: String): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: String): NoteEntity?

    @Upsert
    suspend fun upsert(note: NoteEntity)

    @Upsert
    suspend fun upsertAll(notes: List<NoteEntity>)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE ocrState IN ('Pending', 'Processing'))")
    suspend fun hasPendingOcr(): Boolean

    @Query(
        "SELECT * FROM notes WHERE ocrState IN ('Pending', 'Processing') " +
            "ORDER BY capturedAt ASC, id ASC LIMIT 1",
    )
    suspend fun nextPendingOcr(): NoteEntity?

    @Query("UPDATE notes SET ocrState = 'Pending' WHERE ocrState = 'Processing'")
    suspend fun resetProcessingOcr()

    @Query("UPDATE notes SET ocrState = :state WHERE id = :id")
    suspend fun updateOcrState(
        id: String,
        state: String,
    )

    @Query(
        "UPDATE notes SET ocrText = :ocrText, ocrState = :state, ocrTextEdited = 0 WHERE id = :id",
    )
    suspend fun updateOcr(
        id: String,
        ocrText: String,
        state: String,
    )

    @Query(
        "UPDATE notes SET caption = :caption, tags = :tags, ocrText = :ocrText, " +
            "ocrTextEdited = CASE WHEN ocrText = :ocrText THEN ocrTextEdited ELSE 1 END " +
            "WHERE id = :id",
    )
    suspend fun updateMetadata(
        id: String,
        caption: String,
        tags: String,
        ocrText: String,
    )

    @Query("UPDATE notes SET contentUri = :contentUri WHERE id = :id")
    suspend fun updateContentUri(
        id: String,
        contentUri: String,
    )

    @Query(
        "UPDATE notes SET contentUri = :contentUri, ocrState = 'Pending', ocrTextEdited = 0 " +
            "WHERE id = :id",
    )
    suspend fun updateAfterImageEdit(
        id: String,
        contentUri: String,
    )
}
