package com.neko4u.toolbox.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * 备忘。clientUuid 是本机生成的业务主键，游客阶段生成、登录后同步云端时用于幂等去重。
 * remindAt 用 epoch 毫秒存本地时间；allDay = true 表示只到日，具体时刻忽略。
 */
@Entity(
    tableName = "memo",
    indices = [Index(value = ["clientUuid"], unique = true), Index("categoryId")]
)
data class MemoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientUuid: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String = "",
    val remindAt: Long? = null,
    val allDay: Boolean = false,
    val isDone: Boolean = false,
    val categoryId: Long? = null,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "category", indices = [Index(value = ["clientUuid"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientUuid: String = UUID.randomUUID().toString(),
    val name: String,
    val colorHex: String,
    val sortOrder: Int = 0,
    val isDeleted: Boolean = false,
)

@Entity(tableName = "tag", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 标签自定义排序（管理页拖动排序后写入；小的在前）。 */
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "memo_tag",
    primaryKeys = ["memoId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(
            entity = MemoEntity::class,
            parentColumns = ["id"],
            childColumns = ["memoId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MemoTagCrossRef(
    val memoId: Long,
    val tagId: Long,
)
