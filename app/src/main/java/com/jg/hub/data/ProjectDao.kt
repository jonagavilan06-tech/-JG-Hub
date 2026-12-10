package com.jg.hub.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: ProjectEntity): Long

    @Query("DELETE FROM projects")
    suspend fun deleteAll()

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteById(projectId: Long)

    @Query("UPDATE projects SET name = :name, description = :description, objective = :objective, status = :status, githubUrl = :githubUrl, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun update(
        projectId: Long,
        name: String,
        description: String,
        objective: String,
        status: String,
        githubUrl: String,
        updatedAt: Long = System.currentTimeMillis()
    )
}
