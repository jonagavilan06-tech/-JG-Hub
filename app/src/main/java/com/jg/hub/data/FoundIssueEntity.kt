package com.jg.hub.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "found_issues")
data class FoundIssueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long? = null,
    val title: String,
    val description: String = "",
    val severity: String = "Media",
    val status: String = "Abierto",
    val solution: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
