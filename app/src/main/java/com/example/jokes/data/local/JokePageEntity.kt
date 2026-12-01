package com.example.jokes.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "joke_pages")
data class JokePageEntity(
    @PrimaryKey
    @ColumnInfo(name = "page_number")
    val pageNumber: Int,
    val source: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

enum class JokePageSource {
    API,
    FALLBACK
}
