package com.example.jokes.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(
    tableName = "jokes",
    primaryKeys = ["page_number", "source_id"]
)
data class JokeEntity(
    @ColumnInfo(name = "source_id")
    val sourceId: Int,
    @ColumnInfo(name = "page_number")
    val pageNumber: Int,
    val position: Int,
    val text: String,
    val category: String,
    val rating: Int,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
