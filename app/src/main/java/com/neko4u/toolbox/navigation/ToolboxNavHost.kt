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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastController
import com.neko4u.toolbox.ui.components.ToastHost
import com.neko4u.toolbox.ui.home.HomeScreen
import com.neko4u.toolbox.ui.memo.MemoCalendarScreen
import com.neko4u.toolbox.ui.memo.MemoEditScreen
import com.neko4u.toolbox.ui.memo.MemoListScreen
import com.neko4u.toolbox.ui.memo.MemoUpcomingScreen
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
                        onNewMemo = { nav.navigate("memo/edit?memoId=-1") },
                        onOpenMemo = { id -> nav.navigate("memo/edit?memoId=$id") },
                    )
                }
                composable(
                    route = "memo/edit?memoId={memoId}",
                    arguments = listOf(
                        navArgument("memoId") {
                            type = NavType.LongType
                            defaultValue = -1L
                        }
                    ),
                ) { entry ->
                    val memoId = entry.arguments?.getLong("memoId") ?: -1L
                    MemoEditScreen(memoId = memoId, onBack = { nav.popBackStack() })
                }
                composable("memo/calendar") {
                    MemoCalendarScreen(
                        onBack = { nav.popBackStack() },
                        onOpenMemo = { id -> nav.navigate("memo/edit?memoId=$id") },
                    )
                }
                composable("memo/upcoming") {
                    MemoUpcomingScreen(
                        onBack = { nav.popBackStack() },
                        onOpenMemo = { id -> nav.navigate("memo/edit?memoId=$id") },
                    )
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
