package com.neko4u.toolbox.data

import androidx.room.withTransaction
import com.neko4u.toolbox.data.db.AppDatabase
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.data.db.MemoTagCrossRef
import com.neko4u.toolbox.data.db.MemoTagName
import com.neko4u.toolbox.data.db.TagEntity
import kotlinx.coroutines.flow.Flow

class ToolboxRepository(private val db: AppDatabase) {
    private val memoDao = db.memoDao()
    private val categoryDao = db.categoryDao()
    private val tagDao = db.tagDao()
    private val memoTagDao = db.memoTagDao()

    fun observeMemos(): Flow<List<MemoEntity>> = memoDao.observeAll()

    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

    fun observeTags(): Flow<List<TagEntity>> = tagDao.observeAll()

    fun observeMemoTagNames(): Flow<List<MemoTagName>> = memoTagDao.observeMemoTagNames()

    suspend fun getMemo(id: Long): MemoEntity? = memoDao.getById(id)

    suspend fun tagNamesForMemo(memoId: Long): List<String> = memoTagDao.namesForMemo(memoId)

    /**
     * 新建或更新一条备忘，并把标签按名字落库（不存在则新建），重建该备忘的 memo_tag 关联。
     * 整个过程在同一事务内，避免出现「备忘存了但标签没存」。返回备忘 id。
     */
    suspend fun saveMemo(memo: MemoEntity, tagNames: List<String>): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val savedId: Long
        val existing = if (memo.id != 0L) memoDao.getById(memo.id) else null
        if (existing == null) {
            savedId = memoDao.insert(memo.copy(id = 0, createdAt = now, updatedAt = now))
        } else {
            memoDao.update(
                memo.copy(
                    clientUuid = existing.clientUuid,
                    createdAt = existing.createdAt,
                    updatedAt = now,
                )
            )
            savedId = existing.id
        }

        memoTagDao.clearForMemo(savedId)
        val cleaned = tagNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isNotEmpty()) {
            val tagIds = cleaned.mapNotNull { name ->
                tagDao.findIdByName(name) ?: run {
                    tagDao.insert(TagEntity(name = name))
                    tagDao.findIdByName(name)
                }
            }
            if (tagIds.isNotEmpty()) {
                memoTagDao.insertAll(tagIds.map { MemoTagCrossRef(savedId, it) })
            }
        }
        savedId
    }

    suspend fun deleteMemo(id: Long) {
        memoDao.softDelete(id, System.currentTimeMillis())
    }

    /** 首次启动（本地一条分类都没有时）预置 4 个分类，用户可改名/删除。 */
    suspend fun ensureDefaultCategories() {
        if (categoryDao.countActive() == 0) {
            categoryDao.insertAll(
                listOf(
                    CategoryEntity(name = "工作", colorHex = "#2b7de9", sortOrder = 1),
                    CategoryEntity(name = "生活", colorHex = "#2f9e63", sortOrder = 2),
                    CategoryEntity(name = "学习", colorHex = "#d9822b", sortOrder = 3),
                    CategoryEntity(name = "其他", colorHex = "#7c8aa0", sortOrder = 99),
                )
            )
        }
    }
}
