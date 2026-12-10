package com.jg.hub.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TechnicalRecordDao {
    @Query("SELECT * FROM technical_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TechnicalRecordEntity>>

    @Insert
    suspend fun insert(record: TechnicalRecordEntity): Long

    @Query("DELETE FROM technical_records WHERE projectId = :projectId")
    suspend fun deleteByProjectId(projectId: Long)

    @Query("DELETE FROM technical_records")
    suspend fun deleteAll()

    @Query("DELETE FROM technical_records WHERE id = :recordId")
    suspend fun deleteById(recordId: Long)

    @Query("SELECT COUNT(*) FROM technical_records")
    suspend fun count(): Int
}
