package com.example.taskflow.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val testDb = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java.canonicalName,
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrate1To2() {
        var db = helper.createDatabase(testDb, 1)
        db.execSQL("INSERT INTO events (id, title, date, allDay, colorArgb, createdAt) VALUES (1, 'E', 19000, 1, 0, 0)")
        db.execSQL("INSERT INTO tasks (id, title, isCompleted, sortOrder, createdAt) VALUES (1, 'T', 0, 0, 0)")
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 2, true, AppDatabase.MIGRATION_1_2)
        val cursor = db.query("SELECT priority FROM tasks WHERE id = 1")
        cursor.moveToFirst()
        assertEquals(0, cursor.getInt(0))
        cursor.close()
    }

    @Test
    fun migrate2To3() {
        var db = helper.createDatabase(testDb, 2)
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 3, true, AppDatabase.MIGRATION_2_3)
        db.close()
    }

    @Test
    fun migrate3To4() {
        var db = helper.createDatabase(testDb, 3)
        db.execSQL(
            "INSERT INTO events (id, title, date, allDay, colorArgb, createdAt, recurrenceType, recurrenceInterval, recurrenceWeekdaysMask, recurrenceEndType, priority) " +
                "VALUES (1, 'A', 19000, 1, 0, 0, 'NONE', 1, 0, 'NEVER', 'NORMAL')"
        )
        db.execSQL(
            "INSERT INTO events (id, title, date, allDay, colorArgb, createdAt, recurrenceType, recurrenceInterval, recurrenceWeekdaysMask, recurrenceEndType, priority) " +
                "VALUES (2, 'B', 19000, 1, 0, 0, 'NONE', 1, 0, 'NEVER', 'SECONDARY')"
        )
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 4, true, AppDatabase.MIGRATION_3_4)
        val cursor = db.query("SELECT priority FROM events ORDER BY id")
        cursor.moveToFirst()
        assertEquals("IMPORTANT", cursor.getString(0))
        cursor.moveToNext()
        assertEquals("SECONDARY", cursor.getString(0))
        cursor.close()
    }

    @Test
    fun migrate4To5() {
        var db = helper.createDatabase(testDb, 4)
        db.execSQL("INSERT INTO tasks (id, title, isCompleted, sortOrder, createdAt, priority) VALUES (1, 'T', 0, 0, 0, 0)")
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 5, true, AppDatabase.MIGRATION_4_5)
        val cursor = db.query("SELECT recurrenceType, recurrenceInterval FROM tasks WHERE id = 1")
        cursor.moveToFirst()
        assertEquals("NONE", cursor.getString(0))
        assertEquals(1, cursor.getInt(1))
        cursor.close()
    }

    @Test
    fun migrate5To6() {
        var db = helper.createDatabase(testDb, 5)
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 6, true, AppDatabase.MIGRATION_5_6)
        db.close()
    }

    @Test
    fun migrate6To7() {
        var db = helper.createDatabase(testDb, 6)
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 7, true, AppDatabase.MIGRATION_6_7)
        db.close()
    }

    @Test
    fun migrate7To8() {
        var db = helper.createDatabase(testDb, 7)
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 8, true, AppDatabase.MIGRATION_7_8)
        db.close()
    }

    @Test
    fun migrate8To9() {
        var db = helper.createDatabase(testDb, 8)
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 9, true, AppDatabase.MIGRATION_8_9)
        db.close()
    }

    @Test
    fun migrate10To11() {
        var db = helper.createDatabase(testDb, 10)
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 11, true, AppDatabase.MIGRATION_10_11)
        db.close()
    }

    @Test
    fun migrate9To10() {
        var db = helper.createDatabase(testDb, 9)
        db.execSQL(
            "INSERT INTO projects (id, name, colorArgb, startDate, dailyCapacityMinutes, workingDaysMask, status, isTemplate, createdAt) " +
                "VALUES (1, 'P', 0, 19000, 240, 31, 'ACTIVE', 0, 0)"
        )
        db.execSQL(
            "INSERT INTO tasks (id, title, isCompleted, sortOrder, createdAt, priority, recurrenceType, recurrenceInterval, recurrenceWeekdaysMask, recurrenceSpawned) " +
                "VALUES (1, 'T', 0, 0, 0, 0, 'NONE', 1, 0, 0)"
        )
        db.execSQL(
            "INSERT INTO tasks (id, title, isCompleted, sortOrder, createdAt, priority, recurrenceType, recurrenceInterval, recurrenceWeekdaysMask, recurrenceSpawned) " +
                "VALUES (2, 'U', 0, 0, 0, 0, 'NONE', 1, 0, 0)"
        )
        db.close()
        db = helper.runMigrationsAndValidate(testDb, 10, true, AppDatabase.MIGRATION_9_10)
        val project = db.query("SELECT trackingMode FROM projects WHERE id = 1")
        project.moveToFirst()
        assertEquals("DYNAMIC", project.getString(0))
        project.close()
        val task = db.query("SELECT projectId, projectNodeId, projectKey FROM tasks WHERE id = 1")
        task.moveToFirst()
        assertEquals(true, task.isNull(0))
        assertEquals(true, task.isNull(1))
        assertEquals(true, task.isNull(2))
        task.close()
        db.close()
    }
}
