package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM recent_documents ORDER BY lastOpenedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM recent_documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DocumentEntity?

    @Query("SELECT * FROM recent_documents WHERE localPath = :localPath LIMIT 1")
    suspend fun getByLocalPath(localPath: String): DocumentEntity?

    @Query("SELECT COUNT(*) FROM recent_documents")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(doc: DocumentEntity): Long

    @Update
    suspend fun update(doc: DocumentEntity)

    @Query("UPDATE recent_documents SET tag = :tag WHERE id = :id")
    suspend fun updateTag(id: Long, tag: String)

    @Query("UPDATE recent_documents SET title = :title, formulaCount = :formulaCount, lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun updateMetadata(id: Long, title: String, formulaCount: Int, timestamp: Long)

    @Query("DELETE FROM recent_documents WHERE id = :id")
    suspend fun deleteById(id: Long)
}
