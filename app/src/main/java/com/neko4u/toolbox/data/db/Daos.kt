package com.neko4u.toolbox.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

    // 列表页展示用：某条备忘挂了哪些标签名。
data class MemoTagName(val memoId: Long, val name: String)

/** 标签管理页展示用：标签 + 正在使用它的未删除备忘数。 */
data class TagUsage(val id: Long, val name: String, val count: Int)

@Dao
interface MemoDao {
    // 未处理的在前、已处理的靠后；有提醒的按提醒时间升序，没有提醒的排后面；同时间按创建时间倒序
    @Query(
        """
        SELECT * FROM memo WHERE isDeleted = 0
        ORDER BY isDone ASC,
                 CASE WHEN remindAt IS NULL THEN 1 ELSE 0 END,
                 remindAt ASC, createdAt DESC
        """
    )
    fun observeAll(): Flow<List<MemoEntity>>

    @Query("SELECT * FROM memo WHERE id = :id AND isDeleted = 0")
    suspend fun getById(id: Long): MemoEntity?

    @Query("SELECT * FROM memo WHERE isDeleted = 0 AND isDone = 0 AND remindAt IS NOT NULL")
    suspend fun activeWithRemind(): List<MemoEntity>

    @Query("SELECT COUNT(*) FROM memo WHERE isDeleted = 0")
    suspend fun countActive(): Int

    /** 同步用：包含软删墓碑的全部行。 */
    @Query("SELECT * FROM memo ORDER BY id ASC")
    suspend fun allIncludingDeleted(): List<MemoEntity>

    @Insert
    suspend fun insert(memo: MemoEntity): Long

    @Insert
    suspend fun insertAll(memos: List<MemoEntity>): List<Long>

    @Update
    suspend fun update(memo: MemoEntity)

    @Query("UPDATE memo SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDelete(id: Long, now: Long)

    @Query("UPDATE memo SET isDone = :done, updatedAt = :now WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean, now: Long)

    @Query("UPDATE memo SET remindAt = :remindAt, updatedAt = :now WHERE id = :id")
    suspend fun setRemindAt(id: Long, remindAt: Long, now: Long)

    @Query("UPDATE memo SET categoryId = :categoryId, updatedAt = :now WHERE id = :id")
    suspend fun setCategory(id: Long, categoryId: Long?, now: Long)

    /** 删除分类时：该分类下的备忘变为「未分类」。 */
    @Query("UPDATE memo SET categoryId = NULL, updatedAt = :now WHERE categoryId = :categoryId")
    suspend fun clearCategory(categoryId: Long, now: Long)

    @Query("DELETE FROM memo")
    suspend fun deleteAll()
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tag ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT id FROM tag WHERE name = :name LIMIT 1")
    suspend fun findIdByName(name: String): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: TagEntity): Long

    @Query("SELECT * FROM tag WHERE id = :id")
    suspend fun getById(id: Long): TagEntity?

    @Query("UPDATE tag SET name = :newName WHERE id = :id")
    suspend fun rename(id: Long, newName: String)

    @Query("DELETE FROM tag WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM tag")
    suspend fun maxSortOrder(): Int

    @Query("UPDATE tag SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    /** 标签 + 正在使用它的未删除备忘数（标签改名/删除时给用户看影响面）。 */
    @Query(
        """
        SELECT t.id AS id, t.name AS name,
               (SELECT COUNT(*) FROM memo_tag mt INNER JOIN memo m ON m.id = mt.memoId
                WHERE mt.tagId = t.id AND m.isDeleted = 0) AS count
        FROM tag t ORDER BY t.sortOrder ASC, t.name ASC
        """
    )
    fun observeUsage(): Flow<List<TagUsage>>

    @Query("DELETE FROM tag")
    suspend fun deleteAll()
}

@Dao
interface MemoTagDao {
    @Query("DELETE FROM memo_tag WHERE memoId = :memoId")
    suspend fun clearForMemo(memoId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(refs: List<MemoTagCrossRef>)

    @Query("SELECT t.name FROM memo_tag mt INNER JOIN tag t ON t.id = mt.tagId WHERE mt.memoId = :memoId ORDER BY t.sortOrder ASC, t.name ASC")
    suspend fun namesForMemo(memoId: Long): List<String>

    @Query("SELECT mt.memoId AS memoId, t.name AS name FROM memo_tag mt INNER JOIN tag t ON t.id = mt.tagId ORDER BY t.sortOrder ASC, t.name ASC")
    fun observeMemoTagNames(): Flow<List<MemoTagName>>

    @Query("DELETE FROM memo_tag")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category WHERE isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT COUNT(*) FROM category WHERE isDeleted = 0")
    suspend fun countActive(): Int

    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Insert
    suspend fun insertOne(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("UPDATE category SET isDeleted = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)

    @Query("SELECT COUNT(*) FROM category WHERE isDeleted = 0 AND name = :name")
    suspend fun countActiveByName(name: String): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM category")
    suspend fun maxSortOrder(): Int

    @Query("UPDATE category SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    /** 同步用：包含软删墓碑的全部分类。 */
    @Query("SELECT * FROM category ORDER BY sortOrder ASC, id ASC")
    suspend fun allIncludingDeleted(): List<CategoryEntity>

    @Query("DELETE FROM category")
    suspend fun deleteAll()
}
