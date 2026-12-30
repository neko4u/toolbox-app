package com.neko4u.toolbox.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.ui.account.AccountScreen
import com.neko4u.toolbox.ui.account.LoginScreen
import com.neko4u.toolbox.ui.account.RegisterScreen
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastController
import com.neko4u.toolbox.ui.components.ToastHost
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.home.HomeScreen
import com.neko4u.toolbox.ui.memo.MemoCalendarScreen
import com.neko4u.toolbox.ui.memo.MemoEditScreen
import com.neko4u.toolbox.ui.memo.MemoListScreen
import com.neko4u.toolbox.ui.memo.MemoManageScreen
import com.neko4u.toolbox.ui.memo.MemoUpcomingScreen
import com.neko4u.toolbox.ui.theme.ToolboxColors

@Composable
fun ToolboxRoot() {
    val nav = rememberNavController()
    val toastController = remember { ToastController() }
    val app = LocalContext.current.applicationContext as ToolboxApplication

    // 同步模块的异步提示（如「云端数据有变化」）统一走全局 toast
    LaunchedEffect(Unit) {
        app.syncManager.messages.collect { m ->
            toastController.show(m.text, if (m.isError) ToastType.ERROR else ToastType.INFO)
        }
    }

    CompositionLocalProvider(LocalToast provides toastController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxColors.BgSecondary),
        ) {
            NavHost(navController = nav, startDestination = "home") {
                composable("home") {
                    HomeScreen(
                        onOpenMemo = { nav.navigateOnce("memo") },
                        onOpenAccount = { nav.navigateOnce("account") },
                    )
                }
                composable("memo") {
                    MemoListScreen(
                        onBack = { nav.popBackStack() },
                        onOpenCalendar = { nav.navigateOnce("memo/calendar") },
                        onOpenUpcoming = { nav.navigateOnce("memo/upcoming") },
                        onOpenManage = { nav.navigateOnce("memo/manage") },
                        onNewMemo = { nav.navigateOnce("memo/edit?memoId=-1") },
                        onOpenMemo = { id -> nav.navigateOnce("memo/edit?memoId=$id") },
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
                        onOpenMemo = { id -> nav.navigateOnce("memo/edit?memoId=$id") },
                    )
                }
                composable("memo/upcoming") {
                    MemoUpcomingScreen(
                        onBack = { nav.popBackStack() },
                        onOpenMemo = { id -> nav.navigateOnce("memo/edit?memoId=$id") },
                    )
                }
                composable("memo/manage") {
                    MemoManageScreen(onBack = { nav.popBackStack() })
                }
                composable("account") {
                    AccountScreen(
                        onBack = { nav.popBackStack() },
                        onLogin = { nav.navigateOnce("login") },
                        onRegister = { nav.navigateOnce("register") },
                    )
                }
                composable("login") {
                    LoginScreen(
                        onBack = { nav.popBackStack() },
                        onGoRegister = { nav.navigateOnce("register") },
                        onDone = { nav.popBackStack("account", inclusive = false) },
                    )
                }
                composable("register") {
                    RegisterScreen(
                        onBack = { nav.popBackStack() },
                        onDone = { nav.popBackStack("account", inclusive = false) },
                    )
                }
            }

            ToastHost(
                controller = toastController,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 120.dp),
            )
        }
    }
}
