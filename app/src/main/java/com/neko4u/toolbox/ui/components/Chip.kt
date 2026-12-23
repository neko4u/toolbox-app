package com.neko4u.toolbox.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neko4u.toolbox.ui.theme.ToolboxColors

/** 解析 "#RRGGBB" 分类色，非法值回退主色。 */
fun parseHexColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(ToolboxColors.Accent)

/**
 * 胶囊形可选中标签：分类筛选、编辑页分类/标签选择共用。
 * 选中态 = 浅蓝底 + 蓝字 + 蓝描边（不再用前置小圆点，避免圆点色与选中指示色打架）；
 * 长按被消费掉、不做任何交互（防止触发文本选择工具条）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    Surface(
        // 先 clip 再 combinedClickable：让按压水波纹也裁成胶囊形（否则按下瞬间会看到一个方形指示器）
        modifier = modifier
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = {}),
        shape = shape,
        color = if (selected) ToolboxColors.AccentLight else ToolboxColors.BgPrimary,
        border = BorderStroke(1.dp, if (selected) ToolboxColors.AccentLine else ToolboxColors.BorderSoft),
    ) {
        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) ToolboxColors.AccentHover else ToolboxColors.TextSecondary,
            )
        }
    }
}
