package com.jg.hub.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ProjectEntity::class, TechnicalRecordEntity::class],
    version = 2,
    exportSchema = true
)
abstract class HubDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun technicalRecordDao(): TechnicalRecordDao

    companion object {
        @Volatile
        private var INSTANCE: HubDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS technical_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        projectId INTEGER,
                        category TEXT NOT NULL,
                        title TEXT NOT NULL,
                        device TEXT NOT NULL,
                        command TEXT NOT NULL,
                        result TEXT NOT NULL,
                        interpretation TEXT NOT NULL,
                        conclusion TEXT NOT NULL,
                        evidenceType TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): HubDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HubDatabase::class.java,
                    "jg_hub.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
