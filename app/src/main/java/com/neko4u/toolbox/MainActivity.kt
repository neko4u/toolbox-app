package com.neko4u.toolbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.neko4u.toolbox.ui.theme.ToolboxColors
import com.neko4u.toolbox.ui.theme.ToolboxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ToolboxTheme {
                HomeScreen()
            }
        }
    }
}

@Composable
private fun HomeScreen() {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "小工具盒",
                style = MaterialTheme.typography.headlineSmall,
                color = ToolboxColors.TextPrimary,
            )
            Text(
                text = "工具跑通骨架已就绪",
                style = MaterialTheme.typography.bodyMedium,
                color = ToolboxColors.TextSecondary,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                colors = CardDefaults.cardColors(containerColor = ToolboxColors.BgPrimary),
                border = BorderStroke(1.dp, ToolboxColors.BorderSoft),
            ) {
                Column(
                    modifier = Modifier
                        .background(ToolboxColors.BgPrimary)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "备忘记录",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToolboxColors.TextPrimary,
                    )
                    Text(
                        text = "第一个小工具，即将开始开发",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxColors.TextMuted,
                    )
                }
            }
        }
    }
}
