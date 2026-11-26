package com.chuckerteam.chucker.internal.data.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction

@Database(entities = [HttpTransaction::class], version = 12, exportSchema = false)
internal abstract class ChuckerDatabase : RoomDatabase() {
    abstract fun transactionDao(): HttpTransactionDao

    companion object {
        private const val DB_NAME = "chucker.db"

        // Fork: preserve 4.4.0 records; their capture completeness is unknown.
        internal val MIGRATION_11_12 =
            object : Migration(11, 12) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE transactions ADD COLUMN requestBodyTruncated INTEGER")
                    db.execSQL("ALTER TABLE transactions ADD COLUMN responseBodyTruncated INTEGER")
                }
            }

        fun create(applicationContext: Context): ChuckerDatabase =
            Room
                .databaseBuilder(applicationContext, ChuckerDatabase::class.java, DB_NAME)
                .addMigrations(MIGRATION_11_12)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
