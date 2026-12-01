package com.example.jokes.data

import android.content.Context
import androidx.room.withTransaction
import com.example.jokes.data.local.JokeDatabase
import com.example.jokes.data.local.JokeEntity
import com.example.jokes.data.local.JokePageEntity
import com.example.jokes.data.local.JokePageSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class JokeRepository(
    private val database: JokeDatabase,
    private val context: Context
) {
    private val dao = database.jokeDao()
    private val createMutex = Mutex()

    fun observePage(pageNumber: Int): Flow<List<Joke>> =
        dao.observePage(pageNumber).map { entities ->
            entities.map { it.toJoke() }
        }

    fun observePageSources(): Flow<Map<Int, JokePageSource>> =
        dao.observePages().map { pages ->
            pages.associate { it.pageNumber to it.source.toSource() }
        }

    suspend fun hasPage(pageNumber: Int): Boolean = dao.countPage(pageNumber) > 0

    suspend fun pageExists(pageNumber: Int): Boolean = dao.getPage(pageNumber) != null

    suspend fun getPageSource(pageNumber: Int): JokePageSource? =
        dao.getPage(pageNumber)?.source?.toSource()

    suspend fun getStoredJokes(): List<Joke> = dao.getAll().map { it.toJoke() }

    /**
     * Холодный старт: приоритет отдается кэшированной странице; в противном случае - API; в противном случае — локальный резервный вариант.
     */
    suspend fun loadInitialPage(
        pageNumber: Int,
        pageSize: Int = PAGE_SIZE
    ): Result<JokePageSource> {
        if (hasPage(pageNumber)) {
            val source = getPageSource(pageNumber) ?: JokePageSource.API
            return Result.success(source)
        }
        return fetchIntoPage(pageNumber, pageSize, fallbackOnFailure = true)
    }

    /**
     * Обновление: всегда обращается к API и заменяет содержимое страницы (предусмотрен резервный вариант).
     */
    suspend fun refreshPage(
        pageNumber: Int,
        pageSize: Int = PAGE_SIZE
    ): Result<JokePageSource> = fetchIntoPage(pageNumber, pageSize, fallbackOnFailure = false)

    suspend fun createPage(
        pageNumber: Int,
        pageSize: Int = PAGE_SIZE
    ): Result<JokePageSource> {
        return createMutex.withLock {
            if (pageNumber <= 0) {
                return@withLock Result.failure(
                    IllegalArgumentException("Номер подборки должен быть положительным")
                )
            }
            if (pageExists(pageNumber)) {
                return@withLock Result.failure(
                    IllegalStateException("Подборка №$pageNumber уже существует")
                )
            }
            fetchIntoPage(pageNumber, pageSize, fallbackOnFailure = true)
        }
    }

//    suspend fun insertJokes(pageNumber: Int, jokes: List<Joke>) {
//        val entities = jokes.mapIndexed { index, joke ->
//            joke.toEntity(pageNumber, index)
//        }
//        database.withTransaction {
//            dao.insertAll(entities)
//            dao.upsertPage(JokePageEntity(pageNumber, JokePageSource.API.name, System.currentTimeMillis()))
//        }
//    }

//    suspend fun updateJoke(pageNumber: Int, joke: Joke): Boolean {
//        val updatedRows = dao.updateJoke(
//            pageNumber = pageNumber,
//            sourceId = joke.id,
//            text = joke.text,
//            category = joke.category,
//            rating = joke.rating,
//            updatedAt = System.currentTimeMillis()
//        )
//        return updatedRows > 0
//    }

//    suspend fun deleteJoke(pageNumber: Int, jokeId: Int) {
//        dao.deleteJoke(pageNumber, jokeId)
//    }
//
//    suspend fun deletePage(pageNumber: Int) {
//        database.withTransaction {
//            dao.deleteJokesOnPage(pageNumber)
//            dao.deletePageMeta(pageNumber)
//        }
//    }

    private suspend fun fetchIntoPage(
        pageNumber: Int,
        pageSize: Int,
        fallbackOnFailure: Boolean
    ): Result<JokePageSource> {
        val apiResult = JokeApiRepository.loadJokes(context, pageSize)
        val jokes = apiResult.getOrNull()
        if (jokes != null) {
            replacePage(pageNumber, jokes, JokePageSource.API)
            return Result.success(JokePageSource.API)
        }

        val failure = apiResult.exceptionOrNull()
        if (failure is CancellationException) throw failure

        if (fallbackOnFailure || !hasPage(pageNumber)) {
            replacePage(pageNumber, randomLocalJokes(pageSize), JokePageSource.FALLBACK)
            return Result.success(JokePageSource.FALLBACK)
        }

        return Result.failure(failure ?: IllegalStateException("Не удалось обновить подборку"))
    }

    private fun randomLocalJokes(amount: Int): List<Joke> =
        LocalJokes.jokes.shuffled().take(amount)

    private suspend fun replacePage(
        pageNumber: Int,
        jokes: List<Joke>,
        source: JokePageSource
    ) {
        val entities = jokes.mapIndexed { index, joke ->
            joke.toEntity(pageNumber, index)
        }
        database.withTransaction {
            dao.deleteJokesOnPage(pageNumber)
            if (entities.isNotEmpty()) {
                dao.insertAll(entities)
            }
            dao.upsertPage(
                JokePageEntity(
                    pageNumber = pageNumber,
                    source = source.name,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun Joke.toEntity(pageNumber: Int, position: Int) = JokeEntity(
        sourceId = id,
        pageNumber = pageNumber,
        position = position,
        text = text,
        category = category,
        rating = rating,
        updatedAt = System.currentTimeMillis()
    )

    private fun JokeEntity.toJoke() = Joke(
        id = sourceId,
        text = text,
        category = category,
        rating = rating
    )

    private fun String.toSource(): JokePageSource =
        runCatching { JokePageSource.valueOf(this) }.getOrDefault(JokePageSource.API)

    companion object {
        const val DEFAULT_PAGE = 18
        const val PAGE_SIZE = 4
    }
}
