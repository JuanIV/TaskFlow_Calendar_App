package com.example.taskflow.di

import android.content.Context
import androidx.room.Room
import com.example.taskflow.data.daos.EventDao
import com.example.taskflow.data.daos.EventExceptionDao
import com.example.taskflow.data.daos.FocusLogDao
import com.example.taskflow.data.daos.RecordDao
import com.example.taskflow.data.daos.RoutineDao
import com.example.taskflow.data.daos.TaskDao
import com.example.taskflow.data.daos.TaskReminderDao
import com.example.taskflow.data.daos.ProjectDao
import com.example.taskflow.data.daos.ProjectNodeDao
import com.example.taskflow.data.daos.ProjectDependencyDao
import com.example.taskflow.data.db.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(context, AppDatabase::class.java, "taskflow_db")
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11
            )
            .build()
    }

    @Provides
    fun provideEventDao(database: AppDatabase): EventDao = database.eventDao()

    @Provides
    fun provideEventExceptionDao(database: AppDatabase): EventExceptionDao = database.eventExceptionDao()

    @Provides
    fun provideTaskDao(database: AppDatabase): TaskDao = database.taskDao()

    @Provides
    fun provideTaskReminderDao(database: AppDatabase): TaskReminderDao = database.taskReminderDao()

    @Provides
    fun provideRoutineDao(database: AppDatabase): RoutineDao = database.routineDao()

    @Provides
    fun provideRecordDao(database: AppDatabase): RecordDao = database.recordDao()

    @Provides
    fun provideFocusLogDao(database: AppDatabase): FocusLogDao = database.focusLogDao()

    @Provides
    fun provideProjectDao(database: AppDatabase): ProjectDao = database.projectDao()

    @Provides
    fun provideProjectNodeDao(database: AppDatabase): ProjectNodeDao = database.projectNodeDao()

    @Provides
    fun provideProjectDependencyDao(database: AppDatabase): ProjectDependencyDao = database.projectDependencyDao()

    @Provides
    fun provideProjectDailyLogDao(database: AppDatabase): com.example.taskflow.data.daos.ProjectDailyLogDao =
        database.projectDailyLogDao()

    @Provides
    fun provideProjectCellDao(database: AppDatabase): com.example.taskflow.data.daos.ProjectCellDao =
        database.projectCellDao()
}
