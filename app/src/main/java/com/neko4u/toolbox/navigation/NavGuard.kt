package com.neko4u.toolbox.navigation

import android.os.SystemClock
import androidx.navigation.NavHostController

/**
 * 多级页面跳转防抖。
 *
 * 为什么需要：Compose 的 onClick 在页面跳转动画/重组完成前仍然有效，快速连点两下会执行两次 navigate，
 * 把同一个页面压入两次返回栈（表现就是"点了两下打开两个编辑页，要返回两次才退出"）。
 * 统一规则：所有页面跳转都走 [navigateOnce]，同一路由 600ms 内只放行一次，并配合 launchSingleTop。
 */
object NavGuard {
    private const val WINDOW_MS = 600L
    private var lastRoute: String? = null
    private var lastAt: Long = 0L

    fun allow(route: String): Boolean {
        val now = SystemClock.uptimeMillis()
        if (route == lastRoute && now - lastAt < WINDOW_MS) return false
        lastRoute = route
        lastAt = now
        return true
    }
}

/** 带防抖的跳转：同一路由 600ms 内重复点击只跳一次，且不会叠出两层同页面。 */
fun NavHostController.navigateOnce(route: String) {
    if (NavGuard.allow(route)) {
        navigate(route) { launchSingleTop = true }
    }
}
