package com.neko4u.toolbox.data

import com.neko4u.toolbox.data.db.AppDatabase
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.MemoEntity
import kotlinx.coroutines.flow.Flow

class ToolboxRepository(db: AppDatabase) {
    private val memoDao = db.memoDao()
    private val categoryDao = db.categoryDao()

    fun observeMemos(): Flow<List<MemoEntity>> = memoDao.observeAll()

    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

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
