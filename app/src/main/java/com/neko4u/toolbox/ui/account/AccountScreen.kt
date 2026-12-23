package com.neko4u.toolbox.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.data.sync.SyncManager
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.theme.ToolboxColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val syncTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/** 「我的」：登录态、云同步状态、立即同步、冲突三选一、退出登录。 */
@Composable
fun AccountScreen(onBack: () -> Unit, onLogin: () -> Unit, onRegister: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as ToolboxApplication
    val sync = app.syncManager
    val info by sync.session.info.collectAsStateWithLifecycle()
    val conflict by sync.conflict.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var dialogBusy by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    // 进入页面（含刚登录成功返回）时自动同步一次
    LaunchedEffect(Unit) {
        if (info.loggedIn) {
            busy = true
            val msg = sync.syncNow()
            busy = false
            if (sync.conflict.value == null) toast.show(msg, ToastType.INFO)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxColors.BgSecondary)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = ToolboxColors.TextPrimary)
            }
            Text("我的", style = MaterialTheme.typography.titleLarge, color = ToolboxColors.TextPrimary)
        }

        if (!info.loggedIn) {
            GuestCard(onLogin = onLogin, onRegister = onRegister)
        } else {
            ProfileCard(
                info = info,
                busy = busy,
                onSync = {
                    scope.launch {
                        busy = true
                        val msg = sync.syncNow()
                        busy = false
                        if (sync.conflict.value == null) toast.show(msg, ToastType.INFO)
                    }
                },
                onLogout = { showLogoutConfirm = true },
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "未登录时所有备忘只保存在本机；登录后保存在云端，并可在多台设备间同步",
            fontSize = 12.sp,
            color = ToolboxColors.TextMuted,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }

    conflict?.let { c ->
        SyncConflictDialog(
            conflict = c,
            busy = dialogBusy,
            onLocal = {
                scope.launch {
                    dialogBusy = true
                    val msg = sync.localWins()
                    dialogBusy = false
                    toast.show(msg, ToastType.SUCCESS)
                }
            },
            onCloud = {
                scope.launch {
                    dialogBusy = true
                    val msg = sync.cloudWins()
                    dialogBusy = false
                    toast.show(msg, ToastType.SUCCESS)
                }
            },
            onLater = { sync.dismissConflict() },
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = ToolboxColors.BgPrimary,
            shape = RoundedCornerShape(14.dp),
            title = { Text("退出登录？", color = ToolboxColors.TextPrimary) },
            text = {
                Text("退出后本机备忘仍保留，但不再自动同步到云端。", color = ToolboxColors.TextSecondary)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        sync.logout()
                        toast.show("已退出登录", ToastType.INFO)
                    },
                ) {
                    Text("退出登录", color = ToolboxColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("取消", color = ToolboxColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun GuestCard(onLogin: () -> Unit, onRegister: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(ToolboxColors.AccentLight),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = ToolboxColors.Accent,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text("未登录", style = MaterialTheme.typography.titleMedium, color = ToolboxColors.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "游客模式：备忘只保存在本机\n登录后自动把本地备忘同步到云端",
                style = MaterialTheme.typography.bodySmall,
                color = ToolboxColors.TextSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToolboxColors.Accent,
                    contentColor = Color.White,
                ),
            ) {
                Text("登录账号", fontSize = 15.sp)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onRegister,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ToolboxColors.AccentLine),
            ) {
                Text("注册新账号", color = ToolboxColors.Accent, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun ProfileCard(info: com.neko4u.toolbox.data.session.SessionInfo, busy: Boolean, onSync: () -> Unit, onLogout: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ToolboxColors.AccentLight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = info.name.ifBlank { info.account }.take(1).uppercase(),
                        color = ToolboxColors.Accent,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(0.dp))
                Column(modifier = Modifier.padding(start = 12.dp)) {                    Text(
                        text = info.name.ifBlank { info.account },
                        style = MaterialTheme.typography.titleMedium,
                        color = ToolboxColors.TextPrimary,
                    )
                    Text(
                        text = "账号：${info.account}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxColors.TextMuted,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = ToolboxColors.BorderSoft)
            Spacer(Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("云同步", style = MaterialTheme.typography.bodyMedium, color = ToolboxColors.TextSecondary)
                Text("已开启", style = MaterialTheme.typography.bodyMedium, color = ToolboxColors.Accent)
            }
            Spacer(Modifier.height(8.dp))
            InfoRow("云端版本", if (info.lastRevision > 0) "r${info.lastRevision}" else "尚未同步")
            InfoRow(
                "上次同步",
                if (info.lastSyncAt > 0) {
                    Instant.ofEpochMilli(info.lastSyncAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
                        .format(syncTimeFormatter)
                } else {
                    "—"
                },
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onSync,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToolboxColors.Accent,
                    contentColor = Color.White,
                ),
            ) {
                if (busy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(0.dp))
                    Text("  同步中…", fontSize = 15.sp)
                } else {
                    Text("立即同步", fontSize = 15.sp)
                }
            }
            TextButton(onClick = onLogout, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("退出登录", color = ToolboxColors.TextSecondary, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ToolboxColors.TextMuted)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = ToolboxColors.TextPrimary)
    }
}

@Composable
private fun SyncConflictDialog(
    conflict: SyncManager.Conflict,
    busy: Boolean,
    onLocal: () -> Unit,
    onCloud: () -> Unit,
    onLater: () -> Unit,
) {
    val cloudText = if (conflict.cloudCount >= 0) "云端 ${conflict.cloudCount} 条备忘" else "云端有新变化"
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = ToolboxColors.BgPrimary,
        shape = RoundedCornerShape(14.dp),
        title = { Text("本地与云端数据不一致", color = ToolboxColors.TextPrimary) },
        text = {
            Column {
                Text(
                    text = "本地 ${conflict.localCount} 条备忘；$cloudText（云端版本 r${conflict.cloudRevision}）。\n请选择保留哪一边的数据：",
                    color = ToolboxColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onLocal, enabled = !busy) {
                    Text("本地覆盖云端", color = ToolboxColors.Accent, fontSize = 15.sp)
                }
                TextButton(onClick = onCloud, enabled = !busy) {
                    Text("云端覆盖本地", color = ToolboxColors.Accent, fontSize = 15.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onLater, enabled = !busy) {
                Text("稍后", color = ToolboxColors.TextSecondary)
            }
        },
    )
}
