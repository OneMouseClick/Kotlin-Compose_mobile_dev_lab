package com.example.jokes.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [JokeEntity::class, JokePageEntity::class],
    version = 2,
    exportSchema = true
)
abstract class JokeDatabase : RoomDatabase() {

    abstract fun jokeDao(): JokeDao

    companion object {
        private const val DATABASE_NAME = "jokes.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS joke_pages (
                        page_number INTEGER NOT NULL,
                        source TEXT NOT NULL,
                        updated_at INTEGER NOT NULL,
                        PRIMARY KEY(page_number)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO joke_pages(page_number, source, updated_at)
                    SELECT DISTINCT page_number, 'API', MAX(updated_at)
                    FROM jokes
                    GROUP BY page_number
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: JokeDatabase? = null

        fun getInstance(context: Context): JokeDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    JokeDatabase::class.java,
                    DATABASE_NAME
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
