package com.miro.iconname

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

/**
 * HyperOS 的「点击状态栏回到顶部」由 SystemUI 的 StatusBarClickTool 触发。
 * 我们的 ModernHook 在 SystemUI 进程里 Hook 到这个点击后，发送 SCROLL_TOP 广播；
 * 只有本应用在前台时才把 tick 加一，Compose 观察到后滚动当前页面回顶。
 */
object ScrollTopBus {
    var tick by mutableLongStateOf(0L)
}

class ScrollTopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != MainActivity.ACTION_SCROLL_TOP) return
        if (MainActivity.isForeground) {
            ScrollTopBus.tick = System.currentTimeMillis()
        }
    }
}
