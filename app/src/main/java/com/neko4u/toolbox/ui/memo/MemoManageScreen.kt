package com.neko4u.toolbox.ui.memo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.TagUsage
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.components.parseHexColor
import com.neko4u.toolbox.ui.rememberRepository
import com.neko4u.toolbox.ui.theme.ToolboxColors
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 新增/修改分类时可选的 8 个预设颜色。 */
private val CATEGORY_COLORS = listOf(
    "#2b7de9", "#2f9e63", "#d9822b", "#e5484d",
    "#8b5cf6", "#0ea5e9", "#c99a2e", "#7c8aa0",
)

/**
 * 分类与标签管理：分类可新增 / 改名换色 / 删除（删除后该分类下备忘变为未分类）；
 * 标签可新增 / 改名 / 删除，并支持长按左侧 ≡ 拖动调整顺序（写 tag.sortOrder，编辑页的标签 chips 也按此顺序）。
 * 每次改动后静默 pushQuietly（分类墓碑随快照同步，标签随各备忘的 tags 数组同步）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoManageScreen(onBack: () -> Unit) {
    val repo = rememberRepository()
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val app = LocalContext.current.applicationContext as ToolboxApplication

    val categories by repo.observeCategories().collectAsStateWithLifecycle(initialValue = emptyList())
    val tagUsage by repo.observeTagUsage().collectAsStateWithLifecycle(initialValue = emptyList())
    val memos by repo.observeMemos().collectAsStateWithLifecycle(initialValue = emptyList())

    // 分类新增/修改弹窗
    var showCategoryDialog by remember { mutableStateOf(false) }
    var categoryTarget by remember { mutableStateOf<CategoryEntity?>(null) }
    var categoryName by remember { mutableStateOf("") }
    var categoryColor by remember { mutableStateOf(CATEGORY_COLORS.first()) }
    var deleteCategoryTarget by remember { mutableStateOf<CategoryEntity?>(null) }
    var saving by remember { mutableStateOf(false) }

    // 标签新增/改名弹窗
    var showTagDialog by remember { mutableStateOf(false) }
    var tagTarget by remember { mutableStateOf<TagUsage?>(null) }
    var tagName by remember { mutableStateOf("") }
    var deleteTagTarget by remember { mutableStateOf<TagUsage?>(null) }

    // 标签拖动排序
    val listState = rememberLazyListState()
    var orderedTags by remember { mutableStateOf(tagUsage) }
    var dragTagId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(tagUsage) { if (dragTagId == null) orderedTags = tagUsage }

    fun openCategoryDialog(target: CategoryEntity?) {
        categoryTarget = target
        categoryName = target?.name ?: ""
        categoryColor = target?.colorHex ?: CATEGORY_COLORS.first()
        showCategoryDialog = true
    }

    fun openTagDialog(target: TagUsage?) {
        tagTarget = target
        tagName = target?.name ?: ""
        showTagDialog = true
    }

    fun onTagDragDelta(tagId: Long, dy: Float) {
        val key = "tag-$tagId"
        val info = listState.layoutInfo
        val mine = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        dragOffsetY += dy
        val centerY = mine.offset + mine.size / 2f + dragOffsetY
        val curIdx = orderedTags.indexOfFirst { it.id == tagId }
        if (curIdx < 0) return
        val targetInfo = info.visibleItemsInfo
            .filter { it.key.toString().startsWith("tag-") && it.key != key }
            .minByOrNull { abs(it.offset + it.size / 2f - centerY) }
            ?: return
        val targetId = targetInfo.key.toString().removePrefix("tag-").toLongOrNull() ?: return
        val targetIdx = orderedTags.indexOfFirst { it.id == targetId }
        if (targetIdx < 0 || targetIdx == curIdx) return
        // 拖过目标行中心才换位
        val targetCenter = targetInfo.offset + targetInfo.size / 2f
        val passed = if (targetIdx > curIdx) centerY > targetCenter else centerY < targetCenter
        if (!passed) return
        val delta = mine.offset - targetInfo.offset
        orderedTags = orderedTags.toMutableList().apply { add(targetIdx, removeAt(curIdx)) }
        dragOffsetY += delta
    }

    fun finishTagDrag(cancelled: Boolean) {
        val ids = orderedTags.map { it.id }
        dragTagId = null
        dragOffsetY = 0f
        if (cancelled) {
            orderedTags = tagUsage
            return
        }
        scope.launch {
            runCatching {
                repo.reorderTags(ids)
                app.syncManager.pushQuietly()
            }.onFailure { toast.show("保存排序失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxColors.BgSecondary),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = ToolboxColors.TextPrimary,
                )
            }
            Text(
                text = "分类与标签管理",
                style = MaterialTheme.typography.titleLarge,
                color = ToolboxColors.TextPrimary,
            )
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
        ) {
            // ---------- 分类 ----------
            item(key = "cat-header") {
                ManageSectionLabel("分类")
            }
            item(key = "cat-card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
                    border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
                ) {
                    Column {
                        if (categories.isEmpty()) {
                            Text(
                                text = "还没有分类",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ToolboxColors.TextMuted,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                        categories.forEachIndexed { index, c ->
                            if (index > 0) HorizontalDivider(color = ToolboxColors.BorderSoft)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(c.colorHex)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = c.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = ToolboxColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { openCategoryDialog(c) }) {
                                    Text("修改", color = ToolboxColors.Accent, fontSize = 14.sp)
                                }
                                TextButton(onClick = { deleteCategoryTarget = c }) {
                                    Text("删除", color = ToolboxColors.Danger, fontSize = 14.sp)
                                }
                            }
                        }
                        HorizontalDivider(color = ToolboxColors.BorderSoft)
                        TextButton(
                            onClick = { openCategoryDialog(null) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("＋ 新增分类", color = ToolboxColors.Accent, fontSize = 15.sp)
                        }
                    }
                }
            }

            // ---------- 标签 ----------
            item(key = "tag-header") {
                Spacer(Modifier.height(18.dp))
                ManageSectionLabel("标签")
                Text(
                    text = "长按左边 ≡ 上下拖动可调整标签顺序",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxColors.TextMuted,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            if (orderedTags.isEmpty()) {
                item(key = "tags-empty") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
                        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
                    ) {
                        Text(
                            text = "还没有标签；在编辑备忘时也能直接添加新标签",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ToolboxColors.TextMuted,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            itemsIndexed(orderedTags, key = { _, t -> "tag-${t.id}" }) { _, t ->
                val dragging = dragTagId == t.id
                val dragHandleModifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .pointerInput(t.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragTagId = t.id
                                dragOffsetY = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                onTagDragDelta(t.id, amount.y)
                            },
                            onDragEnd = { finishTagDrag(false) },
                            onDragCancel = { finishTagDrag(true) },
                        )
                    }
                TagRow(
                    tag = t,
                    dragging = dragging,
                    dragHandleModifier = dragHandleModifier,
                    modifier = Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragOffsetY else 0f },
                    onRename = { openTagDialog(t) },
                    onDelete = { deleteTagTarget = t },
                )
            }
            item(key = "tag-add") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
                    border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
                ) {
                    TextButton(
                        onClick = { openTagDialog(null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("＋ 新增标签", color = ToolboxColors.Accent, fontSize = 15.sp)
                    }
                }
            }
        }
    }

    // ---------- 分类 新增/修改 ----------
    if (showCategoryDialog) {
        AlertDialog(
            onDismissRequest = { if (!saving) showCategoryDialog = false },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text(if (categoryTarget == null) "新增分类" else "修改分类", color = ToolboxColors.TextPrimary) },
            text = {
                Column {
                    OutlinedTextField(
                        value = categoryName,
                        onValueChange = { if (it.length <= 16) categoryName = it },
                        placeholder = { Text("分类名称（最多 16 字）", color = ToolboxColors.TextMuted, fontSize = 14.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = ToolboxColors.TextPrimary),
                        colors = manageFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("颜色", style = MaterialTheme.typography.bodySmall, color = ToolboxColors.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CATEGORY_COLORS.forEach { hex ->
                            val selected = categoryColor.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .then(
                                        if (selected) Modifier.border(3.dp, ToolboxColors.TextPrimary, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { categoryColor = hex },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            runCatching {
                                val target = categoryTarget
                                if (target == null) repo.addCategory(categoryName, categoryColor)
                                else repo.updateCategory(target.id, categoryName, categoryColor)
                            }
                                .onSuccess {
                                    showCategoryDialog = false
                                    toast.show(if (categoryTarget == null) "已新增分类" else "已保存修改", ToastType.SUCCESS)
                                    app.syncManager.pushQuietly()
                                }
                                .onFailure { toast.show(it.message ?: "保存失败", ToastType.ERROR) }
                            saving = false
                        }
                    },
                ) {
                    Text("保存", color = ToolboxColors.Accent, fontSize = 15.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!saving) showCategoryDialog = false }) {
                    Text("取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }

    // ---------- 分类 删除确认 ----------
    deleteCategoryTarget?.let { c ->
        val count = memos.count { it.categoryId == c.id }
        AlertDialog(
            onDismissRequest = { deleteCategoryTarget = null },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text("删除分类「${c.name}」？", color = ToolboxColors.TextPrimary) },
            text = {
                Text(
                    text = if (count > 0) "该分类下的 $count 条备忘会变成未分类，备忘本身不会被删除。"
                    else "删除后不能再选这个分类。",
                    color = ToolboxColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteCategoryTarget = null
                        scope.launch {
                            runCatching { repo.deleteCategory(c.id) }
                                .onSuccess {
                                    toast.show("已删除分类", ToastType.SUCCESS)
                                    app.syncManager.pushQuietly()
                                }
                                .onFailure { toast.show("删除失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
                        }
                    },
                ) {
                    Text("删除", color = ToolboxColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCategoryTarget = null }) {
                    Text("取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }

    // ---------- 标签 新增/改名 ----------
    if (showTagDialog) {
        AlertDialog(
            onDismissRequest = { if (!saving) showTagDialog = false },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text(if (tagTarget == null) "新增标签" else "标签改名", color = ToolboxColors.TextPrimary) },
            text = {
                Column {
                    OutlinedTextField(
                        value = tagName,
                        onValueChange = { if (it.length <= 16) tagName = it },
                        placeholder = { Text("标签名称（最多 16 字）", color = ToolboxColors.TextMuted, fontSize = 14.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = ToolboxColors.TextPrimary),
                        colors = manageFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (tagTarget != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "改名后，正在使用它的 ${tagTarget!!.count} 条备忘会一起变成新名字。",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxColors.TextMuted,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            runCatching {
                                val target = tagTarget
                                if (target == null) repo.addTag(tagName)
                                else repo.renameTag(target.id, tagName)
                            }
                                .onSuccess {
                                    showTagDialog = false
                                    toast.show(if (tagTarget == null) "已新增标签" else "已改名", ToastType.SUCCESS)
                                    app.syncManager.pushQuietly()
                                }
                                .onFailure { toast.show(it.message ?: "保存失败", ToastType.ERROR) }
                            saving = false
                        }
                    },
                ) {
                    Text("保存", color = ToolboxColors.Accent, fontSize = 15.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!saving) showTagDialog = false }) {
                    Text("取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }

    // ---------- 标签 删除确认 ----------
    deleteTagTarget?.let { t ->
        AlertDialog(
            onDismissRequest = { deleteTagTarget = null },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text("删除标签「${t.name}」？", color = ToolboxColors.TextPrimary) },
            text = {
                Text(
                    text = if (t.count > 0) "会从 ${t.count} 条备忘上移除这个标签，备忘本身不会被删除。"
                    else "这个标签目前没有备忘在使用。",
                    color = ToolboxColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTagTarget = null
                        scope.launch {
                            runCatching { repo.deleteTag(t.id) }
                                .onSuccess {
                                    toast.show("已删除标签", ToastType.SUCCESS)
                                    app.syncManager.pushQuietly()
                                }
                                .onFailure { toast.show("删除失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
                        }
                    },
                ) {
                    Text("删除", color = ToolboxColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTagTarget = null }) {
                    Text("取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun TagRow(
    tag: TagUsage,
    dragging: Boolean,
    dragHandleModifier: Modifier,
    modifier: Modifier = Modifier,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dragging) ToolboxColors.AccentLight else ToolboxColors.BgPrimary
        ),
        border = BorderStroke(1.dp, if (dragging) ToolboxColors.AccentLine else ToolboxColors.BorderSoft),
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = dragHandleModifier.padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "长按拖动排序",
                    tint = ToolboxColors.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tag.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = ToolboxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${tag.count} 条备忘在用",
                    fontSize = 12.sp,
                    color = ToolboxColors.TextMuted,
                )
            }
            TextButton(onClick = onRename) {
                Text("改名", color = ToolboxColors.Accent, fontSize = 14.sp)
            }
            TextButton(onClick = onDelete) {
                Text("删除", color = ToolboxColors.Danger, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ManageSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = ToolboxColors.TextMuted,
        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
    )
}

@Composable
private fun manageFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ToolboxColors.Accent,
    unfocusedBorderColor = ToolboxColors.BorderSoft,
    focusedContainerColor = ToolboxColors.BgPrimary,
    unfocusedContainerColor = ToolboxColors.BgPrimary,
    cursorColor = ToolboxColors.Accent,
)
