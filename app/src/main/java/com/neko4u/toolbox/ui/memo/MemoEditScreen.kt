package com.neko4u.toolbox.ui.memo

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.reminder.ReminderActions
import com.neko4u.toolbox.reminder.ReminderScheduler
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.SelectChip
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.rememberRepository
import com.neko4u.toolbox.ui.theme.ToolboxColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 新建 / 编辑备忘。
 * memoId <= 0 表示新建；> 0 表示编辑已有备忘（带删除入口）。
 */
@Composable
fun MemoEditScreen(memoId: Long, onBack: () -> Unit) {
    val repo = rememberRepository()
    val toast = LocalToast.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val categories by repo.observeCategories().collectAsStateWithLifecycle(initialValue = emptyList())
    val dbTags by repo.observeTags().collectAsStateWithLifecycle(initialValue = emptyList())

    var loading by remember { mutableStateOf(memoId > 0) }
    var existing by remember { mutableStateOf<MemoEntity?>(null) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var selectedTags by remember { mutableStateOf(listOf<String>()) }
    var newTag by remember { mutableStateOf("") }
    var remindEnabled by remember { mutableStateOf(false) }
    var allDay by remember { mutableStateOf(false) }
    var remindDate by remember { mutableStateOf(LocalDate.now()) }
    var remindTime by remember { mutableStateOf(LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showExactDialog by remember { mutableStateOf(false) }
    var showRecognize by remember { mutableStateOf(false) }
    var isDoneState by remember { mutableStateOf(false) }
    // 本次编辑里已经点过「同步到系统闹钟」的那组（时间|标题）；改时间/标题后会重新允许同步，避免重复点把同一条闹钟建两遍
    var clockSyncedKey by remember { mutableStateOf<String?>(null) }

    val isEditing = existing != null

    LaunchedEffect(memoId) {
        if (memoId > 0) {
            val m = repo.getMemo(memoId)
            if (m == null) {
                toast.show("备忘不存在或已删除", ToastType.ERROR)
                onBack()
            } else {
                existing = m
                title = m.title
                content = m.content
                categoryId = m.categoryId
                selectedTags = repo.tagNamesForMemo(m.id)
                remindEnabled = m.remindAt != null
                allDay = m.allDay
                isDoneState = m.isDone
                m.remindAt?.let { ms ->
                    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
                    remindDate = dt.toLocalDate()
                    remindTime = dt.toLocalTime()
                }
            }
            loading = false
        }
    }

    fun addTag() {
        val n = newTag.trim()
        when {
            n.isEmpty() -> toast.show("请输入标签名", ToastType.INFO)
            selectedTags.any { it.equals(n, ignoreCase = true) } -> toast.show("标签已选中", ToastType.INFO)
            else -> {
                selectedTags = selectedTags + n
                newTag = ""
            }
        }
    }

    fun computeRemindAt(): Long {
        val ldt = if (allDay) remindDate.atStartOfDay()
        else LocalDateTime.of(remindDate, remindTime.withSecond(0).withNano(0))
        return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    /** 编辑已有备忘时，「设置提醒」下方的快捷延期：写入数据库并重排闹钟，同时把表单里的日期/时间同步成新值。 */
    fun snoozeRemind(days: Int) {
        val base = existing ?: return
        if (base.remindAt == null) return
        scope.launch {
            runCatching { ReminderActions.snooze(context.applicationContext, base.id, days) }
                .onSuccess { newAt ->
                    if (newAt == null) {
                        toast.show("这条备忘没有提醒时间", ToastType.ERROR)
                        return@onSuccess
                    }
                    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(newAt), ZoneId.systemDefault())
                    remindDate = dt.toLocalDate()
                    remindTime = dt.toLocalTime().withSecond(0).withNano(0)
                    existing = base.copy(remindAt = newAt)
                    val whenText = if (allDay) "${dt.format(fullDateFormatter)} 全天"
                    else "${dt.format(fullDateFormatter)} ${dt.toLocalTime().format(timeFormatter)}"
                    toast.show("已延期${days}天，提醒时间改为 $whenText", ToastType.SUCCESS)
                }
                .onFailure { toast.show("延期失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
        }
    }

    /** 编辑已有备忘时，切换「已处理 / 待处理」：立即生效（取消/恢复闹钟），并同步到页面状态。 */
    fun toggleDoneInEditor(done: Boolean) {
        val base = existing ?: return
        scope.launch {
            runCatching { ReminderActions.markDone(context.applicationContext, base.id, done) }
                .onSuccess {
                    isDoneState = done
                    existing = base.copy(isDone = done)
                    toast.show(if (done) "已标记为已处理" else "已恢复为待处理", ToastType.SUCCESS)
                }
                .onFailure { toast.show("操作失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
        }
    }

    fun doSave() {
        val t = title.trim()
        if (t.isEmpty()) {
            toast.show("请填写标题", ToastType.ERROR)
            return
        }
        val remindAt = if (remindEnabled) computeRemindAt() else null
        val past = remindAt != null && remindAt <= System.currentTimeMillis()
        val base = existing
        val memo = if (base == null) {
            MemoEntity(
                title = t,
                content = content.trim(),
                remindAt = remindAt,
                allDay = remindEnabled && allDay,
                isDone = isDoneState,
                categoryId = categoryId,
            )
        } else {
            base.copy(
                title = t,
                content = content.trim(),
                remindAt = remindAt,
                allDay = remindEnabled && allDay,
                isDone = isDoneState,
                categoryId = categoryId,
            )
        }
        scope.launch {
            runCatching {
                val savedId = repo.saveMemo(memo, selectedTags)
                val saved = memo.copy(id = savedId)
                if (!saved.isDone && saved.remindAt != null && saved.remindAt > System.currentTimeMillis()) {
                    ReminderScheduler.schedule(
                        context.applicationContext,
                        saved.id,
                        saved.remindAt,
                        saved.title,
                        saved.content,
                    )
                } else {
                    // 删除提醒 / 时间已过：把旧闹钟取消掉，避免残留
                    ReminderScheduler.cancel(context.applicationContext, saved.id)
                }
            }
                .onSuccess {
                    if (past) {
                        toast.show("已保存（提醒时间已过，不会触发提醒）", ToastType.INFO)
                    } else {
                        toast.show("已保存", ToastType.SUCCESS)
                    }
                    (context.applicationContext as? ToolboxApplication)?.syncManager?.pushQuietly()
                    onBack()
                }
                .onFailure { toast.show("保存失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
        }
    }

    fun proceedAfterNotifyPermission() {
        if (remindEnabled && !ReminderScheduler.canScheduleExact(context)) {
            showExactDialog = true
            return
        }
        doSave()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            proceedAfterNotifyPermission()
        } else {
            toast.show("未授予通知权限，无法设置提醒", ToastType.ERROR)
        }
    }

    fun requestSave() {
        if (title.trim().isEmpty()) {
            toast.show("请填写标题", ToastType.ERROR)
            return
        }
        if (!remindEnabled) {
            doSave()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        proceedAfterNotifyPermission()
    }

    fun openDatePicker() {
        DatePickerDialog(
            context,
            { _, year, month, day -> remindDate = LocalDate.of(year, month + 1, day) },
            remindDate.year,
            remindDate.monthValue - 1,
            remindDate.dayOfMonth,
        ).show()
    }

    fun openTimePicker() {
        TimePickerDialog(
            context,
            { _, hour, minute -> remindTime = LocalTime.of(hour, minute) },
            remindTime.hour,
            remindTime.minute,
            true,
        ).show()
    }

    /** 把当前「精确时间」复制到系统时钟：打开时钟的新建闹钟界面并预填（部分 ROM 会直接建好闹钟并打开列表）。 */
    fun syncToSystemClock() {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, remindTime.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, remindTime.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, title.trim().ifBlank { "聚合工具提醒" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val key = "${remindTime.hour}:${remindTime.minute}|${title.trim()}"
        runCatching {
            context.startActivity(intent)
        }.onSuccess {
            clockSyncedKey = key
            toast.show("已同步到系统时钟 ${String.format("%02d:%02d", remindTime.hour, remindTime.minute)}", ToastType.SUCCESS)
        }.onFailure {
            toast.show("没找到系统时钟应用，无法同步闹钟", ToastType.ERROR)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxColors.BgSecondary),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 8.dp, top = 6.dp),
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
                    text = if (isEditing) "编辑备忘" else "新建备忘",
                    style = MaterialTheme.typography.titleLarge,
                    color = ToolboxColors.TextPrimary,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showRecognize = true }) {
                    Text(text = "快速识别", color = ToolboxColors.Accent, fontSize = 14.sp)
                }
                if (isEditing) {
                    TextButton(onClick = { showDeleteConfirm = true }) {
                        Text(text = "删除", color = ToolboxColors.Danger, fontSize = 14.sp)
                    }
                }
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "加载中…", style = MaterialTheme.typography.bodyMedium, color = ToolboxColors.TextMuted)
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("标题", color = ToolboxColors.TextMuted) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = ToolboxColors.TextPrimary),
                        shape = RoundedCornerShape(10.dp),
                        colors = editFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        placeholder = { Text("详情（可选）", color = ToolboxColors.TextMuted) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = ToolboxColors.TextPrimary),
                        shape = RoundedCornerShape(10.dp),
                        colors = editFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                    )

                    SectionLabel("分类")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories, key = { it.id }) { c ->
                            SelectChip(
                                label = c.name,
                                selected = categoryId == c.id,
                                onClick = { categoryId = if (categoryId == c.id) null else c.id },
                            )
                        }
                    }

                    SectionLabel("标签")
                    val tagOptions = remember(selectedTags, dbTags) {
                        (dbTags.map { it.name } + selectedTags).distinctBy { it.lowercase() }
                    }
                    if (tagOptions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(tagOptions, key = { it.lowercase() }) { name ->
                                val on = selectedTags.any { it.equals(name, ignoreCase = true) }
                                SelectChip(
                                    label = name,
                                    selected = on,
                                    onClick = {
                                        selectedTags = if (on) {
                                            selectedTags.filterNot { it.equals(name, ignoreCase = true) }
                                        } else {
                                            selectedTags + name
                                        }
                                    },
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTag,
                            onValueChange = { newTag = it },
                            placeholder = { Text("新增标签，如：采购", color = ToolboxColors.TextMuted) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = ToolboxColors.TextPrimary),
                            shape = RoundedCornerShape(10.dp),
                            colors = editFieldColors(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { addTag() }),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { addTag() }) {
                            Text(text = "添加", color = ToolboxColors.Accent, fontSize = 14.sp)
                        }
                    }

                    if (isEditing) {
                        SectionLabel("状态")
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
                            border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isDoneState) "已处理" else "待处理",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ToolboxColors.TextPrimary,
                                    )
                                    Text(
                                        text = if (isDoneState) "已处理：到点不再提醒，列表里靠后并变灰" else "打开右侧开关可标记为已处理",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxColors.TextMuted,
                                    )
                                }
                                Switch(
                                    checked = isDoneState,
                                    onCheckedChange = { toggleDoneInEditor(it) },
                                    colors = accentSwitchColors(),
                                )
                            }
                        }
                    }

                    SectionLabel("提醒")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
                        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "设置提醒",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ToolboxColors.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = remindEnabled,
                                    onCheckedChange = { remindEnabled = it },
                                    colors = accentSwitchColors(),
                                )
                            }
                            // 已有提醒的备忘：在「设置提醒」下面直接提供延期快捷按钮
                            if (remindEnabled && existing?.remindAt != null && existing?.isDone == false) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    listOf(
                                        ReminderActions.SNOOZE_DAYS_SHORT to "延期7天",
                                        ReminderActions.SNOOZE_DAYS_LONG to "延期30天",
                                    ).forEach { (days, label) ->
                                        OutlinedButton(
                                            onClick = { snoozeRemind(days) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, ToolboxColors.AccentLine),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        ) {
                                            Text(text = label, color = ToolboxColors.Accent, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                            if (remindEnabled) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(color = ToolboxColors.BorderSoft)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 4.dp),
                                ) {
                                    Text(
                                        text = "精确时间",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = ToolboxColors.TextPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = !allDay,
                                        onCheckedChange = { allDay = !it },
                                        colors = accentSwitchColors(),
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { openDatePicker() }
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "日期",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ToolboxColors.TextSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = remindDate.format(fullDateFormatter),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ToolboxColors.TextPrimary,
                                    )
                                }
                                if (!allDay) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { openTimePicker() }
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "时间",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ToolboxColors.TextSecondary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = remindTime.format(timeFormatter),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ToolboxColors.TextPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 底部保存
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Column {
                        // 只有「设置提醒 + 精确时间」都打开时，才允许把这条提醒同步到系统时钟
                        if (remindEnabled && !allDay) {
                            val clockKey = "${remindTime.hour}:${remindTime.minute}|${title.trim()}"
                            val alreadySynced = clockSyncedKey == clockKey
                            OutlinedButton(
                                onClick = { syncToSystemClock() },
                                enabled = !alreadySynced,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ToolboxColors.AccentLine),
                            ) {
                                Text(
                                    text = if (alreadySynced) {
                                        "已同步到系统时钟 ${String.format("%02d:%02d", remindTime.hour, remindTime.minute)}"
                                    } else {
                                        "同步到系统闹钟"
                                    },
                                    color = if (alreadySynced) ToolboxColors.TextMuted else ToolboxColors.Accent,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        Button(
                            onClick = { requestSave() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxColors.Accent,
                                contentColor = Color.White,
                            ),
                        ) {
                            Text(text = "保存", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    if (showRecognize) {
        QuickRecognizeDialog(
            onDismiss = { showRecognize = false },
            onRecognized = { parsed ->
                if (parsed.title.isNotBlank()) title = parsed.title
                if (parsed.content.isNotBlank()) content = parsed.content
                val ms = parsed.remindAt
                if (ms != null) {
                    remindEnabled = true
                    allDay = parsed.allDay
                    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
                    remindDate = dt.toLocalDate()
                    remindTime = dt.toLocalTime()
                } else {
                    toast.show("没识别出提醒时间，已填入标题，请手动设置提醒时间", ToastType.INFO)
                }
                parsed.categoryName?.let { name ->
                    categories.firstOrNull { it.name == name }?.let { categoryId = it.id }
                }
                if (parsed.tags.isNotEmpty()) {
                    selectedTags = (selectedTags + parsed.tags).distinctBy { it.lowercase() }
                }
                showRecognize = false
                if (ms != null) toast.show("已识别并填入，请确认后保存", ToastType.SUCCESS)
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text(text = "删除这条备忘？", color = ToolboxColors.TextPrimary) },
            text = { Text(text = "删除后不会再出现在列表里，也无法恢复。", color = ToolboxColors.TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            runCatching {
                                repo.deleteMemo(memoId)
                                ReminderScheduler.cancel(context.applicationContext, memoId)
                            }
                                .onSuccess {
                                    toast.show("已删除", ToastType.SUCCESS)
                                    (context.applicationContext as? ToolboxApplication)?.syncManager?.pushQuietly()
                                    onBack()
                                }
                                .onFailure { toast.show("删除失败：${it.message ?: "未知错误"}", ToastType.ERROR) }
                        }
                    },
                ) {
                    Text(text = "删除", color = ToolboxColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(text = "取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }

    if (showExactDialog) {
        AlertDialog(
            onDismissRequest = { showExactDialog = false },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text(text = "需要开启「闹钟和提醒」权限", color = ToolboxColors.TextPrimary) },
            text = {
                Text(
                    text = "为了准点弹出提醒，请在系统设置里允许本应用使用闹钟和提醒。不开启也能保存，但提醒可能延迟几分钟。",
                    color = ToolboxColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExactDialog = false
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}"),
                                )
                            )
                        }.onFailure {
                            toast.show("无法打开系统设置，请手动前往设置开启", ToastType.ERROR)
                        }
                    },
                ) {
                    Text(text = "去开启", color = ToolboxColors.Accent)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExactDialog = false
                        doSave()
                    },
                ) {
                    Text(text = "仍然保存", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = ToolboxColors.TextMuted,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun editFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ToolboxColors.Accent,
    unfocusedBorderColor = ToolboxColors.BorderSoft,
    focusedContainerColor = ToolboxColors.BgPrimary,
    unfocusedContainerColor = ToolboxColors.BgPrimary,
    cursorColor = ToolboxColors.Accent,
)

@Composable
private fun accentSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = ToolboxColors.Accent,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = ToolboxColors.Border,
    uncheckedBorderColor = ToolboxColors.Border,
)

private val fullDateFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
