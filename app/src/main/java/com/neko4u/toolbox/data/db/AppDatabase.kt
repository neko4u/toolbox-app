package com.neko4u.toolbox.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MemoEntity::class, CategoryEntity::class, TagEntity::class, MemoTagCrossRef::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun memoDao(): MemoDao
    abstract fun categoryDao(): CategoryDao
    abstract fun tagDao(): TagDao
    abstract fun memoTagDao(): MemoTagDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** v1→v2：category 增加 clientUuid（同步业务主键），已有行补随机 uuid。 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE category ADD COLUMN clientUuid TEXT NOT NULL DEFAULT ''")
                database.execSQL("UPDATE category SET clientUuid = lower(hex(randomblob(16))) WHERE clientUuid = ''")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_category_clientUuid ON category (clientUuid)")
            }
        }

        /** v2→v3：tag 增加 sortOrder（标签拖动排序）。 */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE tag ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "toolbox.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build().also { INSTANCE = it }
            }
    }
}
