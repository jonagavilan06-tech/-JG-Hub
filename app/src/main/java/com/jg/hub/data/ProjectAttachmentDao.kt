package com.jg.hub.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectAttachmentDao {
    @Query("SELECT * FROM project_attachments ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ProjectAttachmentEntity>>

    @Query("SELECT * FROM project_attachments WHERE noteId = :noteId ORDER BY createdAt DESC")
    fun observeForNote(noteId: Long): Flow<List<ProjectAttachmentEntity>>

    @Query("SELECT * FROM project_attachments WHERE noteId = :noteId ORDER BY createdAt DESC")
    suspend fun getForNote(noteId: Long): List<ProjectAttachmentEntity>

    @Query("SELECT a.* FROM project_attachments a INNER JOIN project_notes n ON n.id = a.noteId WHERE n.projectId = :projectId")
    suspend fun getForProject(projectId: Long): List<ProjectAttachmentEntity>

    @Query("SELECT * FROM project_attachments")
    suspend fun getAllOnce(): List<ProjectAttachmentEntity>

    @Query("SELECT COUNT(*) FROM project_attachments WHERE uri = :uri")
    suspend fun countByUri(uri: String): Int

    @Insert
    suspend fun insert(attachment: ProjectAttachmentEntity): Long

    @Query("DELETE FROM project_attachments WHERE id = :attachmentId")
    suspend fun deleteById(attachmentId: Long)

    @Query("DELETE FROM project_attachments")
    suspend fun deleteAll()
}
