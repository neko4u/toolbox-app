package com.neko4u.toolbox.data

import androidx.room.withTransaction
import com.neko4u.toolbox.data.db.AppDatabase
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.data.db.MemoTagCrossRef
import com.neko4u.toolbox.data.db.MemoTagName
import com.neko4u.toolbox.data.db.TagEntity
import com.neko4u.toolbox.data.db.TagUsage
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

    /** 快捷设置/清除单条备忘的分类（categoryId = null 表示未分类）。 */
    suspend fun setMemoCategory(id: Long, categoryId: Long?) {
        memoDao.setCategory(id, categoryId, System.currentTimeMillis())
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

    // ---------------- 分类 / 标签管理 ----------------

    suspend fun addCategory(name: String, colorHex: String): Long {
        val n = validateName(name, "分类")
        if (categoryDao.countActiveByName(n) > 0) throw IllegalArgumentException("已有同名分类")
        return categoryDao.insertOne(
            CategoryEntity(name = n, colorHex = colorHex, sortOrder = categoryDao.maxSortOrder() + 1)
        )
    }

    suspend fun updateCategory(id: Long, name: String, colorHex: String) {
        val cur = categoryDao.getById(id) ?: throw IllegalArgumentException("分类不存在")
        val n = validateName(name, "分类")
        if (n != cur.name && categoryDao.countActiveByName(n) > 0) throw IllegalArgumentException("已有同名分类")
        categoryDao.update(cur.copy(name = n, colorHex = colorHex))
    }

    /** 删除分类（软删，参与云同步）；该分类下的备忘变成未分类，备忘本身不删。 */
    suspend fun deleteCategory(id: Long) {
        db.withTransaction {
            categoryDao.softDelete(id)
            memoDao.clearCategory(id, System.currentTimeMillis())
        }
    }

    /** 分类拖动排序：按传入顺序写 sortOrder（小的在前，列表 chips 与编辑页都按此顺序）。 */
    suspend fun reorderCategories(orderedIds: List<Long>) {
        db.withTransaction {
            orderedIds.forEachIndexed { index, id -> categoryDao.setSortOrder(id, index + 1) }
        }
    }

    fun observeTagUsage(): Flow<List<TagUsage>> = tagDao.observeUsage()

    suspend fun addTag(name: String): Long {
        val n = validateName(name, "标签")
        if (tagDao.findIdByName(n) != null) throw IllegalArgumentException("已有同名标签")
        return tagDao.insert(TagEntity(name = n, sortOrder = tagDao.maxSortOrder() + 1))
    }

    /** 标签拖动排序：按传入顺序写 sortOrder。 */
    suspend fun reorderTags(orderedIds: List<Long>) {
        db.withTransaction {
            orderedIds.forEachIndexed { index, id -> tagDao.setSortOrder(id, index) }
        }
    }

    /** 标签改名：memo_tag 按 tagId 关联，所以所有用到它的备忘自动变成新名字。 */
    suspend fun renameTag(id: Long, newName: String) {
        val cur = tagDao.getById(id) ?: throw IllegalArgumentException("标签不存在")
        val n = validateName(newName, "标签")
        if (n == cur.name) return
        val other = tagDao.findIdByName(n)
        if (other != null && other != id) throw IllegalArgumentException("已有同名标签")
        tagDao.rename(id, n)
    }

    /** 删除标签：memo_tag 外键级联删除，关联的备忘自动摘掉这个标签。 */
    suspend fun deleteTag(id: Long) {
        tagDao.deleteById(id)
    }

    private fun validateName(raw: String, what: String): String {
        val n = raw.trim()
        if (n.isEmpty()) throw IllegalArgumentException("${what}名不能为空")
        if (n.length > 16) throw IllegalArgumentException("${what}名最多 16 个字")
        return n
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
