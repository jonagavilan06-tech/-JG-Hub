package com.jg.hub.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "project_notes")
data class ProjectNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long? = null,
    val title: String,
    val content: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
