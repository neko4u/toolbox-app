package com.neko4u.toolbox.data

import androidx.room.withTransaction
import com.neko4u.toolbox.data.db.AppDatabase
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.data.db.MemoTagCrossRef
import com.neko4u.toolbox.data.db.MemoTagName
import com.neko4u.toolbox.data.db.TagEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 云端快照里的一条备忘：本地行 + 分类业务键 + 标签名列表。 */
data class CloudMemo(val memo: MemoEntity, val categoryUuid: String?, val tags: List<String>)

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

    /** 标记/取消「已处理」。 */
    suspend fun setMemoDone(id: Long, done: Boolean) {
        memoDao.setDone(id, done, System.currentTimeMillis())
    }

    /**
     * 延期提醒：从原提醒时间顺延 days 天；若已过期，则从今天起往后 days 天的同一时刻（保留原来的时:分）。
     * 返回新的提醒时间；没有提醒时间或备忘不存在返回 null。
     */
    suspend fun postponeMemoRemind(id: Long, days: Int, now: Long = System.currentTimeMillis()): Long? {
        val m = memoDao.getById(id) ?: return null
        val old = m.remindAt ?: return null
        val zone = ZoneId.systemDefault()
        val newAt = if (old > now) {
            Instant.ofEpochMilli(old).atZone(zone).plusDays(days.toLong()).toInstant().toEpochMilli()
        } else {
            val origTime = Instant.ofEpochMilli(old).atZone(zone).toLocalTime()
            LocalDate.now(zone).plusDays(days.toLong()).atTime(origTime)
                .atZone(zone).toInstant().toEpochMilli()
        }
        memoDao.setRemindAt(id, newAt, now)
        return newAt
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

    // ---------------- 云同步数据访问 ----------------

    suspend fun countActiveMemos(): Int = memoDao.countActive()

    /** 同步上传用：包含软删墓碑。 */
    suspend fun allCategoriesIncludingDeleted(): List<CategoryEntity> = categoryDao.allIncludingDeleted()

    /** 同步上传用：包含软删墓碑。 */
    suspend fun allMemosIncludingDeleted(): List<MemoEntity> = memoDao.allIncludingDeleted()

    /** 云端覆盖本地：清空四张表后按云端快照重建，同一事务；返回写入的备忘数。 */
    suspend fun replaceAllFromCloud(categories: List<CategoryEntity>, memos: List<CloudMemo>): Int {
        var inserted = 0
        db.withTransaction {
            memoTagDao.deleteAll()
            memoDao.deleteAll()
            categoryDao.deleteAll()
            tagDao.deleteAll()
            val catIds = if (categories.isEmpty()) emptyList() else categoryDao.insertAll(categories)
            val idByUuid = categories.mapIndexed { i, c -> c.clientUuid to catIds[i] }.toMap()
            val toInsert = memos.map { cm ->
                cm.memo.copy(id = 0, categoryId = cm.categoryUuid?.let { idByUuid[it] })
            }
            val memoIds = if (toInsert.isEmpty()) emptyList() else memoDao.insertAll(toInsert)
            inserted = memoIds.size
            val tagIdCache = mutableMapOf<String, Long>()
            memos.forEachIndexed { i, cm ->
                val refs = cm.tags.mapNotNull { rawName ->
                    val name = rawName.trim()
                    if (name.isEmpty()) return@mapNotNull null
                    val tagId = tagIdCache.getOrPut(name) {
                        tagDao.findIdByName(name) ?: run {
                            tagDao.insert(TagEntity(name = name))
                            tagDao.findIdByName(name) ?: 0L
                        }
                    }
                    if (tagId == 0L) null else MemoTagCrossRef(memoIds[i], tagId)
                }
                if (refs.isNotEmpty()) memoTagDao.insertAll(refs)
            }
        }
        return inserted
    }
}
