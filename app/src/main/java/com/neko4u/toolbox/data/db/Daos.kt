package com.neko4u.toolbox.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoDao {
    // 有提醒的按提醒时间升序在前，没有提醒的排后面；同时间按创建时间倒序
    @Query(
        """
        SELECT * FROM memo WHERE isDeleted = 0
        ORDER BY CASE WHEN remindAt IS NULL THEN 1 ELSE 0 END, remindAt ASC, createdAt DESC
        """
    )
    fun observeAll(): Flow<List<MemoEntity>>

    @Query("SELECT COUNT(*) FROM memo WHERE isDeleted = 0")
    suspend fun countActive(): Int

    @Insert
    suspend fun insert(memo: MemoEntity): Long

    @Update
    suspend fun update(memo: MemoEntity)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category WHERE isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT COUNT(*) FROM category WHERE isDeleted = 0")
    suspend fun countActive(): Int

    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>)
}
