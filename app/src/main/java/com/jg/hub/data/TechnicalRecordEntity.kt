package com.jg.hub.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "technical_records")
data class TechnicalRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long? = null,
    val category: String,
    val title: String,
    val device: String = "",
    val command: String = "",
    val result: String = "",
    val interpretation: String = "",
    val conclusion: String = "",
    val evidenceType: String = "Hecho",
    val createdAt: Long = System.currentTimeMillis()
)
