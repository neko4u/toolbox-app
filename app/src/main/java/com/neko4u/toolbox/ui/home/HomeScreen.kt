package com.neko4u.toolbox.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neko4u.toolbox.R
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.theme.ToolboxColors

@Composable
fun HomeScreen(onOpenMemo: () -> Unit, onOpenAccount: () -> Unit) {
    val toast = LocalToast.current
    val app = LocalContext.current.applicationContext as ToolboxApplication
    val info by app.syncManager.session.info.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxColors.BgSecondary)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 20.dp, bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "聚合工具",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ToolboxColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "常用小工具，一个入口",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxColors.TextSecondary,
                )
            }
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = ToolboxColors.BgPrimary,
                border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
            ) {
                if (info.loggedIn) {
                    // 登录后右上角显示账号头像，点击进入「我的」
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenAccount)
                            .padding(3.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_avatar),
                            contentDescription = "我的",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .clickable(onClick = onOpenAccount)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = ToolboxColors.TextSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "登录",
                            fontSize = 13.sp,
                            color = ToolboxColors.TextPrimary,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = "全部工具",
            style = MaterialTheme.typography.bodySmall,
            color = ToolboxColors.TextMuted,
        )
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolCard(
                modifier = Modifier.weight(1f),
                title = "备忘记录",
                desc = "记下提醒，不怕忘",
                icon = Icons.Filled.Edit,
                enabled = true,
                onClick = onOpenMemo,
            )
            ToolCard(
                modifier = Modifier.weight(1f),
                title = "更多工具",
                desc = "敬请期待",
                icon = Icons.Filled.Add,
                enabled = false,
                onClick = { toast.show("更多工具正在路上", ToastType.INFO) },
            )
        }

        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(ToolboxColors.TextMuted)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (info.loggedIn) "已登录 ${info.account} · 云同步已开启" else "游客模式 · 数据保存在本机",
                fontSize = 12.sp,
                color = ToolboxColors.TextMuted,
            )
        }
    }
}

@Composable
private fun ToolCard(
    modifier: Modifier = Modifier,
    title: String,
    desc: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = ToolboxColors.BgPrimary,
        border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ToolboxColors.AccentLight),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) ToolboxColors.Accent else ToolboxColors.TextMuted,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) ToolboxColors.TextPrimary else ToolboxColors.TextSecondary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = ToolboxColors.TextMuted,
            )
        }
    }
}
