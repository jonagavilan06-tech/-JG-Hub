package com.jg.hub.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectNoteDao {
    @Query("SELECT * FROM project_notes ORDER BY updatedAt DESC, title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ProjectNoteEntity>>

    @Insert
    suspend fun insert(note: ProjectNoteEntity): Long

    @Update
    suspend fun update(note: ProjectNoteEntity)

    @Query("DELETE FROM project_notes WHERE id = :noteId")
    suspend fun deleteById(noteId: Long)

    @Query("DELETE FROM project_notes WHERE projectId = :projectId")
    suspend fun deleteByProjectId(projectId: Long)

    @Query("DELETE FROM project_notes")
    suspend fun deleteAll()
}
