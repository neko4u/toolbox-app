package com.neko4u.toolbox.ui.memo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.ui.components.SelectChip
import com.neko4u.toolbox.ui.components.parseHexColor
import com.neko4u.toolbox.ui.rememberRepository
import com.neko4u.toolbox.ui.theme.ToolboxColors
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun MemoListScreen(
    onBack: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenUpcoming: () -> Unit,
    onNewMemo: () -> Unit,
    onOpenMemo: (Long) -> Unit,
) {
    val repo = rememberRepository()

    LaunchedEffect(Unit) { repo.ensureDefaultCategories() }

    val categories by repo.observeCategories().collectAsStateWithLifecycle(initialValue = emptyList())
    val memos by repo.observeMemos().collectAsStateWithLifecycle(initialValue = emptyList())
    val memoTagNames by repo.observeMemoTagNames().collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedCategory by remember { mutableStateOf<Long?>(null) }

    val shown = if (selectedCategory == null) memos else memos.filter { it.categoryId == selectedCategory }
    val categoryById = categories.associateBy { it.id }
    val tagsByMemo = memoTagNames.groupBy({ it.memoId }, { it.name })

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
                        dotColor = parseHexColor(c.colorHex),
                        onClick = {
                            selectedCategory = if (selectedCategory == c.id) null else c.id
                        },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (shown.isEmpty()) {
                    EmptyMemoState(hasFilter = selectedCategory != null)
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
                                onClick = { onOpenMemo(memo.id) },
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
}

@Composable
private fun EmptyMemoState(hasFilter: Boolean) {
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
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                tint = ToolboxColors.Accent,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (hasFilter) "这个分类下还没有备忘" else "还没有备忘",
            style = MaterialTheme.typography.titleMedium,
            color = ToolboxColors.TextPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (hasFilter) "切到「全部」看看其他备忘" else "点右下角「+」记下第一条备忘",
            style = MaterialTheme.typography.bodySmall,
            color = ToolboxColors.TextMuted,
        )
    }
}

@Composable
private fun MemoCard(
    memo: MemoEntity,
    category: CategoryEntity?,
    tags: List<String>,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = ToolboxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (memo.remindAt != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatRemind(memo.remindAt, memo.allDay),
                        fontSize = 12.sp,
                        color = ToolboxColors.Accent,
                    )
                }
            }
            if (memo.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = memo.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxColors.TextSecondary,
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
                                    .background(parseHexColor(category.colorHex))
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
                            color = ToolboxColors.TextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ToolboxColors.BgTertiary)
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

private val dateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")
private val dateFormatter = DateTimeFormatter.ofPattern("M月d日")

private fun formatRemind(remindAt: Long, allDay: Boolean): String {
    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(remindAt), ZoneId.systemDefault())
    return if (allDay) "${dt.format(dateFormatter)} 全天" else dt.format(dateTimeFormatter)
}
