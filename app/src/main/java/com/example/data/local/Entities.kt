package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.AssetCategory

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sourcePdfPath: String,
    val thumbnailPath: String?,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val elementCount: Int,
    val elementsJson: String,
    val lastExportPath: String? = null,
    val lastExportedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val category: String = AssetCategory.IMAGE.name,
    val filePath: String,
    val widthPx: Int,
    val heightPx: Int,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
