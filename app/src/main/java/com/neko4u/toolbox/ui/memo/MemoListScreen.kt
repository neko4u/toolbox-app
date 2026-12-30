package com.neko4u.toolbox.ui.memo

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.reminder.ReminderActions
import com.neko4u.toolbox.reminder.ReminderScheduler
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.SelectChip
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.components.parseHexColor
import com.neko4u.toolbox.ui.rememberRepository
import com.neko4u.toolbox.ui.theme.ToolboxColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoListScreen(
    onBack: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenUpcoming: () -> Unit,
    onOpenManage: () -> Unit,
    onNewMemo: () -> Unit,
    onOpenMemo: (Long) -> Unit,
) {
    val repo = rememberRepository()

    LaunchedEffect(Unit) { repo.ensureDefaultCategories() }

    val categories by repo.observeCategories().collectAsStateWithLifecycle(initialValue = emptyList())
    val memos by repo.observeMemos().collectAsStateWithLifecycle(initialValue = emptyList())
    val memoTagNames by repo.observeMemoTagNames().collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedCategory by remember { mutableStateOf<Long?>(null) }
    var query by remember { mutableStateOf("") }
    val toast = LocalToast.current
    val app = LocalContext.current.applicationContext as ToolboxApplication
    val scope = rememberCoroutineScope()
    var menuMemo by remember { mutableStateOf<MemoEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<MemoEntity?>(null) }
    // 当前左滑露出操作按钮的备忘（同一时刻只露一条）
    var revealedId by remember { mutableStateOf<Long?>(null) }
    // 左滑「设置分类」/ 长按菜单「设置分类」的目标
    var categoryTarget by remember { mutableStateOf<MemoEntity?>(null) }
    val sessionInfo by app.syncManager.session.info.collectAsStateWithLifecycle()

    // 进入列表时，如果上次有改动没传上去（网络失败），自动重试一次；仍失败则顶部提示条会显示
    LaunchedEffect(Unit) {
        if (sessionInfo.loggedIn && sessionInfo.pendingPush) app.syncManager.retryPendingPush()
    }

    // 搜索：按空白拆成多个关键词（空格 = 逻辑「+」，全部命中才算命中）；每个词在标题或内容里包含即可（忽略大小写）
    val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val shown = memos.filter { m ->
        (selectedCategory == null || m.categoryId == selectedCategory) &&
            tokens.all { t -> m.title.contains(t, ignoreCase = true) || m.content.contains(t, ignoreCase = true) }
    }
    val categoryById = categories.associateBy { it.id }
    val tagsByMemo = memoTagNames.groupBy({ it.memoId }, { it.name })

    // 标记已处理 / 恢复为待处理（长按菜单、左滑按钮共用）
    fun toggleDone(memo: MemoEntity) {
        val target = !memo.isDone
        scope.launch {
            runCatching { ReminderActions.markDone(app.applicationContext, memo.id, target) }
                .onSuccess {
                    toast.show(if (target) "已标记为已处理" else "已恢复为待处理", ToastType.SUCCESS)
                }
                .onFailure { toast.show("操作失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
        }
    }

    // 快捷设置分类（左滑按钮 / 长按菜单共用）：选完立刻写库并同步
    fun applyCategory(memo: MemoEntity, categoryId: Long?) {
        categoryTarget = null
        if (memo.categoryId == categoryId) return
        scope.launch {
            runCatching { repo.setMemoCategory(memo.id, categoryId) }
                .onSuccess {
                    val name = if (categoryId == null) "未分类" else categoryById[categoryId]?.name ?: ""
                    toast.show("已设置分类：$name", ToastType.SUCCESS)
                    app.syncManager.pushQuietly()
                }
                .onFailure { toast.show("设置分类失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxColors.BgSecondary),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部栏：返回 + 标题 + 月历 / 近期提醒入口
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 6.dp),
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
                    text = "备忘记录",
                    style = MaterialTheme.typography.titleLarge,
                    color = ToolboxColors.TextPrimary,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenManage) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "管理分类/标签",
                        tint = ToolboxColors.Accent,
                    )
                }
                IconButton(onClick = onOpenCalendar) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = "月历",
                        tint = ToolboxColors.Accent,
                    )
                }
                IconButton(onClick = onOpenUpcoming) {
                    Icon(
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = "近期提醒",
                        tint = ToolboxColors.Accent,
                    )
                }
            }

            // 分类筛选
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "all") {
                    SelectChip(
                        label = "全部",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                    )
                }
                items(categories, key = { it.id }) { c ->
                    SelectChip(
                        label = c.name,
                        selected = selectedCategory == c.id,
                        onClick = {
                            selectedCategory = if (selectedCategory == c.id) null else c.id
                        },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 搜索框：输入即时过滤，空格分隔多个关键词
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = {
                    Text("搜索标题或内容", color = ToolboxColors.TextMuted, fontSize = 14.sp)
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "搜索",
                        tint = ToolboxColors.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "清空搜索",
                                tint = ToolboxColors.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = ToolboxColors.TextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ToolboxColors.BgPrimary,
                    unfocusedContainerColor = ToolboxColors.BgPrimary,
                    focusedBorderColor = ToolboxColors.Accent,
                    unfocusedBorderColor = ToolboxColors.BorderSoft,
                    cursorColor = ToolboxColors.Accent,
                ),
            )

            Spacer(Modifier.height(10.dp))

            // 上传失败提示条：登录态下本地改动没传上云端时显示，点一下重试
            if (sessionInfo.loggedIn && sessionInfo.pendingError.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFFFF1E0))
                        .clickable { app.syncManager.retryPendingPush() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = Color(0xFFB26A00),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = sessionInfo.pendingError,
                        fontSize = 13.sp,
                        color = Color(0xFF8A5200),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "重试",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = ToolboxColors.Accent,
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (shown.isEmpty()) {
                    EmptyMemoState(hasFilter = selectedCategory != null, searching = query.isNotBlank())
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(shown, key = { it.id }) { memo ->
                            MemoCard(
                                memo = memo,
                                category = memo.categoryId?.let { categoryById[it] },
                                tags = tagsByMemo[memo.id].orEmpty(),
                                revealed = revealedId == memo.id,
                                onClick = { onOpenMemo(memo.id) },
                                onLongClick = {
                                    revealedId = null
                                    menuMemo = memo
                                },
                                onRevealChange = { open ->
                                    revealedId = if (open) memo.id else if (revealedId == memo.id) null else revealedId
                                },
                                onAction = { toggleDone(memo) },
                                onSetCategory = {
                                    revealedId = null
                                    categoryTarget = memo
                                },
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onNewMemo,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            containerColor = ToolboxColors.Accent,
            contentColor = Color.White,
            shape = CircleShape,
        ) {
            Icon(imageVector = Icons.Filled.Add, contentDescription = "新建备忘")
        }
    }

    // 长按备忘卡片：弹出「编辑 / 删除」子菜单
    menuMemo?.let { memo ->
        ModalBottomSheet(
            onDismissRequest = { menuMemo = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            ) {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = ToolboxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = ToolboxColors.BorderSoft)
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        menuMemo = null
                        toggleDone(memo)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (memo.isDone) "恢复为待处理" else "标记已处理",
                        color = ToolboxColors.TextPrimary,
                        fontSize = 15.sp,
                    )
                }
                if (memo.remindAt != null) {
                    listOf(
                        ReminderActions.SNOOZE_DAYS_SHORT to "延期7天",
                        ReminderActions.SNOOZE_DAYS_LONG to "延期30天",
                    ).forEach { (days, label) ->
                        TextButton(
                            onClick = {
                                menuMemo = null
                                scope.launch {
                                    runCatching { ReminderActions.snooze(app.applicationContext, memo.id, days) }
                                        .onSuccess { newAt ->
                                            if (newAt != null) {
                                                toast.show(
                                                    "已$label，提醒时间改为 ${formatRemind(newAt, memo.allDay)}",
                                                    ToastType.SUCCESS,
                                                )
                                            }
                                        }
                                        .onFailure { toast.show("延期失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(label, color = ToolboxColors.TextPrimary, fontSize = 15.sp)
                        }
                    }
                }
                TextButton(
                    onClick = {
                        menuMemo = null
                        categoryTarget = memo
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("设置分类", color = ToolboxColors.TextPrimary, fontSize = 15.sp)
                }
                TextButton(
                    onClick = {
                        menuMemo = null
                        onOpenMemo(memo.id)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("编辑", color = ToolboxColors.TextPrimary, fontSize = 15.sp)
                }
                TextButton(
                    onClick = {
                        menuMemo = null
                        deleteTarget = memo
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("删除", color = ToolboxColors.Danger, fontSize = 15.sp)
                }
            }
        }
    }

    // 快捷设置分类弹窗
    categoryTarget?.let { memo ->
        AlertDialog(
            onDismissRequest = { categoryTarget = null },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text("设置分类", color = ToolboxColors.TextPrimary) },
            text = {
                Column {
                    Text(
                        text = memo.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    TextButton(
                        onClick = { applyCategory(memo, null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "未分类",
                            color = if (memo.categoryId == null) ToolboxColors.Accent else ToolboxColors.TextPrimary,
                            fontSize = 15.sp,
                        )
                    }
                    categories.forEach { c ->
                        TextButton(
                            onClick = { applyCategory(memo, c.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(c.colorHex)),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = c.name,
                                color = if (memo.categoryId == c.id) ToolboxColors.Accent else ToolboxColors.TextPrimary,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { categoryTarget = null }) {
                    Text("取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }

    // 删除二次确认
    deleteTarget?.let { memo ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text("删除这条备忘？", color = ToolboxColors.TextPrimary) },
            text = {
                Text(
                    "「${memo.title}」删除后不会再出现在列表里，也无法恢复。",
                    color = ToolboxColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        scope.launch {
                            runCatching {
                                repo.deleteMemo(memo.id)
                                ReminderScheduler.cancel(app.applicationContext, memo.id)
                            }
                                .onSuccess {
                                    toast.show("已删除", ToastType.SUCCESS)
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
                TextButton(onClick = { deleteTarget = null }) {
                    Text("取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun EmptyMemoState(hasFilter: Boolean, searching: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(ToolboxColors.AccentLight),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (searching) Icons.Filled.Search else Icons.Filled.Edit,
                contentDescription = null,
                tint = ToolboxColors.Accent,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = when {
                searching -> "没有找到匹配的备忘"
                hasFilter -> "这个分类下还没有备忘"
                else -> "还没有备忘"
            },
            style = MaterialTheme.typography.titleMedium,
            color = ToolboxColors.TextPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                searching -> "换个关键词，或清空搜索框"
                hasFilter -> "切到「全部」看看其他备忘"
                else -> "点右下角「+」记下第一条备忘"
            },
            style = MaterialTheme.typography.bodySmall,
            color = ToolboxColors.TextMuted,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoCard(
    memo: MemoEntity,
    category: CategoryEntity?,
    tags: List<String>,
    revealed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRevealChange: (Boolean) -> Unit,
    onAction: () -> Unit,
    onSetCategory: () -> Unit,
) {
    val now = System.currentTimeMillis()
    // 已过提醒时间且未处理 → 红色指示；全天备忘以当天结束（次日 0 点）为界
    val overdue = !memo.isDone && memo.remindAt != null &&
        (if (memo.allDay) memo.remindAt + DAY_MS <= now else memo.remindAt <= now)
    val doneBg = Color(0xFFF0F2F5)
    val doneBadgeBg = Color(0xFFE2E6EC)

    // 左滑露出右侧操作按钮（主流列表滑动操作）：卡片跟随手指左移，右侧滑出「设置分类 / 已处理」两个按钮；
    // 松手超过一半就停在露出状态，点按钮才真正执行；右滑或点卡片收起。
    val itemWidth = 88.dp
    val actionWidth = itemWidth * 2
    val actionPx = with(LocalDensity.current) { actionWidth.toPx() }
    var offsetX by remember(memo.id) { mutableFloatStateOf(0f) }
    var dragging by remember(memo.id) { mutableStateOf(false) }
    // pointerInput 的协程只在 memo.id 变化时重启，闭包里的 revealed / 回调会停留在首次组合时的旧值；
    // 用 rememberUpdatedState 读取最新值，否则「已露出后再右滑收起」判断不到当前状态（不会收起）。
    val currentRevealed by rememberUpdatedState(revealed)
    val currentOnRevealChange by rememberUpdatedState(onRevealChange)
    LaunchedEffect(revealed, dragging) {
        if (!dragging) {
            val target = if (revealed) -actionPx else 0f
            if (offsetX != target) {
                animate(initialValue = offsetX, targetValue = target, animationSpec = tween(180)) { value, _ ->
                    offsetX = value
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        // 底层操作按钮（靠右，被卡片盖住，左滑后露出）
        Box(
            modifier = Modifier.matchParentSize(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(actionWidth)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                // 设置分类
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(0xFF2F9E63))
                        .clickable {
                            onRevealChange(false)
                            onSetCategory()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "设置分类",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                }
                // 已处理 / 恢复
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (memo.isDone) Color(0xFF8E9AAB) else ToolboxColors.Accent)
                        .clickable {
                            onRevealChange(false)
                            onAction()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (memo.isDone) "恢复" else "已处理",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX }
                .pointerInput(memo.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            offsetX = (offsetX + dragAmount).coerceIn(-actionPx, 0f)
                        },
                        onDragEnd = {
                            dragging = false
                            val open = offsetX < -actionPx / 2f
                            if (open != currentRevealed) currentOnRevealChange(open)
                        },
                        onDragCancel = {
                            dragging = false
                            offsetX = if (currentRevealed) -actionPx else 0f
                        },
                    )
                }
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                    onClick = { if (revealed) onRevealChange(false) else onClick() },
                    onLongClick = onLongClick,
                ),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (memo.isDone) doneBg else ToolboxColors.BgPrimary
            ),
            border = BorderStroke(1.dp, if (memo.isDone) Color(0xFFE4E7EC) else ToolboxColors.BorderSoft),
        ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (memo.isDone) ToolboxColors.TextMuted else ToolboxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (memo.isDone) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "已处理",
                        fontSize = 11.sp,
                        color = ToolboxColors.TextMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(doneBadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (memo.remindAt != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatRemind(memo.remindAt, memo.allDay),
                        fontSize = 12.sp,
                        color = when {
                            memo.isDone -> ToolboxColors.TextMuted
                            overdue -> ToolboxColors.Danger
                            else -> ToolboxColors.Accent
                        },
                    )
                }
            }
            if (memo.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = memo.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (memo.isDone) ToolboxColors.TextMuted else ToolboxColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (category != null || tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (category != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(category.colorHex).copy(alpha = if (memo.isDone) 0.4f else 1f))
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = category.name,
                                fontSize = 12.sp,
                                color = ToolboxColors.TextMuted,
                            )
                        }
                    }
                    tags.take(3).forEach { tag ->
                        Text(
                            text = tag,
                            fontSize = 11.sp,
                            color = if (memo.isDone) ToolboxColors.TextMuted else ToolboxColors.TextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (memo.isDone) doneBadgeBg else ToolboxColors.BgTertiary)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (tags.size > 3) {
                        Text(
                            text = "+${tags.size - 3}",
                            fontSize = 11.sp,
                            color = ToolboxColors.TextMuted,
                        )
                    }
                }
            }
        }
            }
        }
}

private val dateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")
private val dateFormatter = DateTimeFormatter.ofPattern("M月d日")
private val yearDateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm")
private val yearDateFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")
private const val DAY_MS = 86_400_000L

private fun formatRemind(remindAt: Long, allDay: Boolean): String {
    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(remindAt), ZoneId.systemDefault())
    val sameYear = dt.year == LocalDate.now().year
    return if (allDay) {
        "${dt.format(if (sameYear) dateFormatter else yearDateFormatter)} 全天"
    } else {
        dt.format(if (sameYear) dateTimeFormatter else yearDateTimeFormatter)
    }
}
