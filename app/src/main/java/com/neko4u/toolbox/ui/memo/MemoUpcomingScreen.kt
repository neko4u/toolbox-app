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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.ui.rememberRepository
import com.neko4u.toolbox.ui.theme.ToolboxColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val upcomingDateFormatter = DateTimeFormatter.ofPattern("M月d日")
private val upcomingTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun upcomingDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "今天"
    today.plusDays(1) -> "明天"
    else -> date.format(upcomingDateFormatter)
}

/**
 * 近期提醒：所有未到期的提醒按时间升序排列（只含设置了提醒时间且时间晚于当前的备忘）。
 */
@Composable
fun MemoUpcomingScreen(onBack: () -> Unit, onOpenMemo: (Long) -> Unit) {
    val repo = rememberRepository()
    val memos by repo.observeMemos().collectAsStateWithLifecycle(initialValue = emptyList())
    val now = remember { System.currentTimeMillis() }
    val today = remember { LocalDate.now() }

    val upcoming = memos.filter { it.remindAt != null && it.remindAt >= now && !it.isDone }.sortedBy { it.remindAt }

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
                text = "近期提醒",
                style = MaterialTheme.typography.titleLarge,
                color = ToolboxColors.TextPrimary,
            )
            Spacer(Modifier.weight(1f))
            if (upcoming.isNotEmpty()) {
                Text(
                    text = "共 ${upcoming.size} 条",
                    fontSize = 12.sp,
                    color = ToolboxColors.TextMuted,
                )
            }
        }

        if (upcoming.isEmpty()) {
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
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = null,
                        tint = ToolboxColors.Accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "近期没有提醒",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToolboxColors.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "在备忘里打开「设置提醒」就会出现在这里",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxColors.TextMuted,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(upcoming, key = { it.id }) { memo ->
                    UpcomingCard(
                        memo = memo,
                        today = today,
                        onClick = { onOpenMemo(memo.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingCard(memo: MemoEntity, today: LocalDate, onClick: () -> Unit) {
    val ms = memo.remindAt ?: return
    val dt = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val date = dt.toLocalDate()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.width(64.dp)) {
                Text(
                    text = upcomingDayLabel(date, today),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ToolboxColors.TextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (memo.allDay) "全天" else dt.toLocalTime().format(upcomingTimeFormatter),
                    fontSize = 12.sp,
                    color = ToolboxColors.Accent,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = ToolboxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (memo.content.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = memo.content,
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
