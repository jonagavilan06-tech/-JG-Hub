package com.jg.hub.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FoundIssueDao {
    @Query("SELECT * FROM found_issues ORDER BY CASE severity WHEN 'Crítica' THEN 0 WHEN 'Alta' THEN 1 WHEN 'Media' THEN 2 ELSE 3 END, createdAt DESC")
    fun observeAll(): Flow<List<FoundIssueEntity>>

    @Insert
    suspend fun insert(issue: FoundIssueEntity): Long

    @Update
    suspend fun update(issue: FoundIssueEntity)

    @Query("UPDATE found_issues SET status = :status, solution = :solution, updatedAt = :updatedAt WHERE id = :issueId")
    suspend fun resolve(issueId: Long, status: String, solution: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM found_issues WHERE projectId = :projectId")
    suspend fun deleteByProjectId(projectId: Long)

    @Query("DELETE FROM found_issues")
    suspend fun deleteAll()

    @Query("DELETE FROM found_issues WHERE id = :issueId")
    suspend fun deleteById(issueId: Long)
}
