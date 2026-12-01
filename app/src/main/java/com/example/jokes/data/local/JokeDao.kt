package com.example.jokes.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface JokeDao {

    @Query("SELECT * FROM jokes WHERE page_number = :pageNumber ORDER BY position ASC")
    fun observePage(pageNumber: Int): Flow<List<JokeEntity>>

    @Query("SELECT COUNT(*) FROM jokes WHERE page_number = :pageNumber")
    suspend fun countPage(pageNumber: Int): Int

    @Query("SELECT * FROM joke_pages ORDER BY page_number ASC")
    fun observePages(): Flow<List<JokePageEntity>>

    @Query("SELECT * FROM joke_pages WHERE page_number = :pageNumber")
    suspend fun getPage(pageNumber: Int): JokePageEntity?

    @Query("SELECT * FROM jokes ORDER BY page_number ASC, position ASC")
    suspend fun getAll(): List<JokeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(jokes: List<JokeEntity>)

    @Query("DELETE FROM jokes WHERE page_number = :pageNumber")
    suspend fun deleteJokesOnPage(pageNumber: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPage(page: JokePageEntity)

    @Query("DELETE FROM joke_pages WHERE page_number = :pageNumber")
    suspend fun deletePageMeta(pageNumber: Int)

    @Query("DELETE FROM jokes WHERE page_number = :pageNumber AND source_id = :sourceId")
    suspend fun deleteJoke(pageNumber: Int, sourceId: Int)

    @Query(
        """
        UPDATE jokes
        SET text = :text,
            category = :category,
            rating = :rating,
            updated_at = :updatedAt
        WHERE page_number = :pageNumber AND source_id = :sourceId
        """
    )
    suspend fun updateJoke(
        pageNumber: Int,
        sourceId: Int,
        text: String,
        category: String,
        rating: Int,
        updatedAt: Long
    ): Int
}
