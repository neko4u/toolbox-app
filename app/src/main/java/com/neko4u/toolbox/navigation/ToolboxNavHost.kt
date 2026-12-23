package com.neko4u.toolbox.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.neko4u.toolbox.ui.common.ComingSoonScreen
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastController
import com.neko4u.toolbox.ui.components.ToastHost
import com.neko4u.toolbox.ui.home.HomeScreen
import com.neko4u.toolbox.ui.memo.MemoListScreen
import com.neko4u.toolbox.ui.theme.ToolboxColors

@Composable
fun ToolboxRoot() {
    val nav = rememberNavController()
    val toastController = remember { ToastController() }

    CompositionLocalProvider(LocalToast provides toastController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxColors.BgSecondary),
        ) {
            NavHost(navController = nav, startDestination = "home") {
                composable("home") {
                    HomeScreen(onOpenMemo = { nav.navigate("memo") })
                }
                composable("memo") {
                    MemoListScreen(
                        onBack = { nav.popBackStack() },
                        onOpenCalendar = { nav.navigate("memo/calendar") },
                        onOpenUpcoming = { nav.navigate("memo/upcoming") },
                        onNewMemo = { nav.navigate("memo/edit") },
                    )
                }
                composable("memo/edit") {
                    ComingSoonScreen(title = "新建备忘", onBack = { nav.popBackStack() })
                }
                composable("memo/calendar") {
                    ComingSoonScreen(title = "月历", onBack = { nav.popBackStack() })
                }
                composable("memo/upcoming") {
                    ComingSoonScreen(title = "近期提醒", onBack = { nav.popBackStack() })
                }
            }

            ToastHost(
                controller = toastController,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = 18.dp, start = 24.dp, end = 24.dp),
            )
        }
    }
}
