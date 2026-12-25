package com.neko4u.toolbox.ui.memo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.ui.components.SelectChip
import com.neko4u.toolbox.ui.rememberRepository
import com.neko4u.toolbox.ui.theme.ToolboxColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class CalendarMode { MONTH, YEAR }

private val headDateFormatter = DateTimeFormatter.ofPattern("M月d日")
private val hmFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun dateOf(ms: Long): LocalDate =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

private fun hmOf(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime().format(hmFormatter)

/**
 * 月历 / 年历。只统计设置了提醒时间的备忘（按 remindAt 的本地日期归到每一天）。
 */
@Composable
fun MemoCalendarScreen(onBack: () -> Unit, onOpenMemo: (Long) -> Unit) {
    val repo = rememberRepository()
    val memos by repo.observeMemos().collectAsStateWithLifecycle(initialValue = emptyList())

    var mode by remember { mutableStateOf(CalendarMode.MONTH) }
    var yearMonth by remember { mutableStateOf(YearMonth.now()) }
    var year by remember { mutableStateOf(LocalDate.now().year) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }

    val countsByDate = remember(memos) {
        memos.mapNotNull { m -> m.remindAt?.let { dateOf(it) } }
            .groupingBy { it }
            .eachCount()
    }
    val monthCounts = remember(memos, year) {
        countsByDate.filterKeys { it.year == year }
            .entries.groupBy { it.key.monthValue }
            .mapValues { e -> e.value.sumOf { it.value } }
    }
    val dayMemos = remember(memos, selectedDate) {
        memos.filter { it.remindAt != null && dateOf(it.remindAt!!) == selectedDate }
            .sortedBy { it.remindAt }
    }
    val today = LocalDate.now()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxColors.BgSecondary),
    ) {
        // 顶部栏：返回 + 标题 + 月历/年历切换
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
                text = "月历",
                style = MaterialTheme.typography.titleLarge,
                color = ToolboxColors.TextPrimary,
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip(
                    label = "月历",
                    selected = mode == CalendarMode.MONTH,
                    onClick = { mode = CalendarMode.MONTH },
                )
                SelectChip(
                    label = "年历",
                    selected = mode == CalendarMode.YEAR,
                    onClick = {
                        year = yearMonth.year
                        mode = CalendarMode.YEAR
                    },
                )
            }
        }

        if (mode == CalendarMode.MONTH) {
            MonthView(
                yearMonth = yearMonth,
                selectedDate = selectedDate,
                today = today,
                countsByDate = countsByDate,
                dayMemos = dayMemos,
                onPrevMonth = { yearMonth = yearMonth.minusMonths(1) },
                onNextMonth = { yearMonth = yearMonth.plusMonths(1) },
                onToday = {
                    yearMonth = YearMonth.now()
                    selectedDate = today
                },
                onSelectDate = { selectedDate = it },
                onOpenMemo = onOpenMemo,
            )
        } else {
            YearView(
                year = year,
                today = today,
                monthCounts = monthCounts,
                onPrevYear = { year -= 1 },
                onNextYear = { year += 1 },
                onThisYear = { year = LocalDate.now().year },
                onPickMonth = { month ->
                    yearMonth = YearMonth.of(year, month)
                    val first = yearMonth.atDay(1)
                    selectedDate = if (yearMonth == YearMonth.now()) today else first
                    mode = CalendarMode.MONTH
                },
            )
        }
    }
}

@Composable
private fun MonthView(
    yearMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    countsByDate: Map<LocalDate, Int>,
    dayMemos: List<MemoEntity>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenMemo: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        // 月份切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevMonth) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "上个月", tint = ToolboxColors.TextSecondary)
            }
            Text(
                text = "${yearMonth.year}年${yearMonth.monthValue}月",
                style = MaterialTheme.typography.titleMedium,
                color = ToolboxColors.TextPrimary,
            )
            IconButton(onClick = onNextMonth) {
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "下个月", tint = ToolboxColors.TextSecondary)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onToday) {
                Text("今天", color = ToolboxColors.Accent, fontSize = 13.sp)
            }
        }

        // 星期表头（周一为一周开始）
        Row(modifier = Modifier.padding(horizontal = 12.dp)) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
                Text(
                    text = w,
                    fontSize = 12.sp,
                    color = ToolboxColors.TextMuted,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        // 日期网格
        val firstDay = yearMonth.atDay(1)
        val offset = firstDay.dayOfWeek.value - 1 // 周一=0
        val daysInMonth = yearMonth.lengthOfMonth()
        val rows = (offset + daysInMonth + 6) / 7
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (c in 0..6) {
                        val idx = r * 7 + c
                        val dayNum = idx - offset + 1
                        Box(modifier = Modifier.weight(1f)) {
                            if (dayNum in 1..daysInMonth) {
                                val date = yearMonth.atDay(dayNum)
                                DayCell(
                                    date = date,
                                    count = countsByDate[date] ?: 0,
                                    selected = date == selectedDate,
                                    isToday = date == today,
                                    onClick = { onSelectDate(date) },
                                )
                            } else {
                                Spacer(Modifier.height(52.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 选中日期的备忘
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 · ${dayMemos.size} 条",
                style = MaterialTheme.typography.titleMedium,
                color = ToolboxColors.TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            if (dayMemos.isEmpty()) {
                Text(
                    text = "当天没有备忘",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxColors.TextMuted,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    dayMemos.forEach { memo ->
                        DayMemoRow(memo = memo, onClick = { onOpenMemo(memo.id) })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "仅统计设置了提醒的备忘",
                fontSize = 11.sp,
                color = ToolboxColors.TextMuted,
            )
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    count: Int,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ToolboxColors.AccentLight else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            fontSize = 15.sp,
            color = when {
                selected -> ToolboxColors.AccentHover
                isToday -> ToolboxColors.Accent
                else -> ToolboxColors.TextPrimary
            },
            fontWeight = if (selected || isToday) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (count > 0) {
            Text(
                text = "$count 条",
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = ToolboxColors.Accent,
            )
        }
    }
}

@Composable
private fun DayMemoRow(memo: MemoEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (memo.allDay) "全天" else hmOf(memo.remindAt ?: 0L),
                fontSize = 13.sp,
                color = ToolboxColors.Accent,
                modifier = Modifier.width(56.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = ToolboxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (memo.content.isNotBlank()) {
                    Text(
                        text = memo.content,
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun YearView(
    year: Int,
    today: LocalDate,
    monthCounts: Map<Int, Int>,
    onPrevYear: () -> Unit,
    onNextYear: () -> Unit,
    onThisYear: () -> Unit,
    onPickMonth: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevYear) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "上一年", tint = ToolboxColors.TextSecondary)
            }
            Text(
                text = "${year}年",
                style = MaterialTheme.typography.titleMedium,
                color = ToolboxColors.TextPrimary,
            )
            IconButton(onClick = onNextYear) {
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "下一年", tint = ToolboxColors.TextSecondary)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onThisYear) {
                Text("今年", color = ToolboxColors.Accent, fontSize = 13.sp)
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (row in 0 until 4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (col in 0 until 3) {
                        val month = row * 3 + col + 1
                        val count = monthCounts[month] ?: 0
                        val isCurrentMonth = year == today.year && month == today.monthValue
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onPickMonth(month) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrentMonth) ToolboxColors.AccentLight else ToolboxColors.BgPrimary,
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isCurrentMonth) ToolboxColors.AccentLine else ToolboxColors.BorderSoft,
                            ),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
                                Text(
                                    text = "${month}月",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrentMonth) ToolboxColors.AccentHover else ToolboxColors.TextPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (count > 0) "$count 条备忘" else "无提醒",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (count > 0) ToolboxColors.Accent else ToolboxColors.TextMuted,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = "仅统计设置了提醒的备忘；点月份可进入该月月历",
                fontSize = 11.sp,
                color = ToolboxColors.TextMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
