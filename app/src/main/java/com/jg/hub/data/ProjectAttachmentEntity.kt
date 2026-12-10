package com.jg.hub.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "project_attachments",
    foreignKeys = [
        ForeignKey(
            entity = ProjectNoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["noteId"])]
)
data class ProjectAttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val displayName: String,
    val mimeType: String,
    val uri: String,
    val createdAt: Long = System.currentTimeMillis()
)
