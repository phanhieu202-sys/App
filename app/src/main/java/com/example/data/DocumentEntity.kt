package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.DocumentTag

@Entity(tableName = "recent_documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val localPath: String,
    val sourceUri: String? = null,
    val tag: String = DocumentTag.OTHER.name,
    val formulaCount: Int = 0,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val isSample: Boolean = false,
)
