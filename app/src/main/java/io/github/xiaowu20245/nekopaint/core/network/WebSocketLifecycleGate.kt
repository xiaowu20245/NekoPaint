package io.github.xiaowu20245.nekopaint.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * 前后台连接闸门。
 *
 * 退后台后不再发起新的 WebSocket 连接或重连；已经建立的连接保持不动，
 * 这样后台仍能收到任务完成事件和通知。回前台后 [awaitForeground] 立即放行。
 */
internal class WebSocketLifecycleGate(initialForeground: Boolean = true) {

    private val _foreground = MutableStateFlow(initialForeground)

    val isForeground: Boolean
        get() = _foreground.value

    fun update(foreground: Boolean) {
        _foreground.value = foreground
    }

    /** 前台时立即返回；后台时挂起，直到宿主回到前台或协程被取消。 */
    suspend fun awaitForeground() {
        _foreground.first { it }
    }
}
