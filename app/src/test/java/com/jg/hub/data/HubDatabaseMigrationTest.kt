package com.jg.hub.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class HubDatabaseMigrationTest {
    private lateinit var context: Context
    private lateinit var databaseName: String
    private var database: HubDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        databaseName = "jg_hub_migration_test_${System.currentTimeMillis()}.db"
        context.deleteDatabase(databaseName)

        val legacyDatabase = object : SQLiteOpenHelper(context, databaseName, null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE projects (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        objective TEXT NOT NULL,
                        status TEXT NOT NULL,
                        githubUrl TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO projects
                    (id, name, description, objective, status, githubUrl, createdAt, updatedAt)
                    VALUES (41, 'Proyecto conservado', 'Descripción', 'Objetivo',
                            'Activo', '', 1000, 1000)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        legacyDatabase.writableDatabase
        legacyDatabase.close()
    }

    @After
    fun tearDown() {
        database?.close()
        database = null
        context.deleteDatabase(databaseName)
    }

    @Test
    fun migratesVersionOneToFiveWithoutLosingProjectsAndKeepsAttachmentCascade() = runBlocking {
        val migrated = Room.databaseBuilder(
            context,
            HubDatabase::class.java,
            databaseName
        ).addMigrations(*HubDatabase.ALL_MIGRATIONS).build()
        database = migrated

        val projects = migrated.projectDao().observeAll().first()
        assertEquals(1, projects.size)
        assertEquals(41L, projects.single().id)
        assertEquals("Proyecto conservado", projects.single().name)

        assertTrue(migrated.taskDao().observeAll().first().isEmpty())
        assertTrue(migrated.foundIssueDao().observeAll().first().isEmpty())
        assertTrue(migrated.technicalRecordDao().observeAll().first().isEmpty())
        assertTrue(migrated.projectNoteDao().observeAll().first().isEmpty())

        val noteId = migrated.projectNoteDao().insert(
            ProjectNoteEntity(projectId = 41L, title = "Nota de prueba")
        )
        migrated.projectAttachmentDao().insert(
            ProjectAttachmentEntity(
                noteId = noteId,
                displayName = "archivo.txt",
                mimeType = "text/plain",
                uri = "content://test/attachment"
            )
        )
        assertEquals(1, migrated.projectAttachmentDao().getAllOnce().size)

        migrated.projectNoteDao().deleteById(noteId)
        assertTrue(migrated.projectAttachmentDao().getAllOnce().isEmpty())
        assertEquals(1, migrated.projectDao().count())
    }
}
