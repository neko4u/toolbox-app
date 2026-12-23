package com.neko4u.toolbox.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.data.ToolboxRepository

@Composable
fun rememberRepository(): ToolboxRepository {
    val app = LocalContext.current.applicationContext as ToolboxApplication
    return app.repository
}
