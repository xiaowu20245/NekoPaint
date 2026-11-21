package io.github.xiaowu20245.nekopaint

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaowu20245.nekopaint.core.datastore.ThemeMode
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.navigation.NekoPaintApp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as NekoPaintApplication
        setContent {
            val themeMode by app.container.settingsStore.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val dynamicColor by app.container.settingsStore.dynamicColor
                .collectAsStateWithLifecycle(initialValue = false)
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // 随应用内主题切换同步状态栏与系统导航栏图标对比度及底色，避免深色模式黑字黑底或纯白底栏。
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
                onDispose {}
            }
            NekoPaintTheme(
                darkTheme = darkTheme,
                dynamicColor = dynamicColor,
            ) {
                NekoPaintApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as NekoPaintApplication).container.taskManager.setForeground(true)
    }

    override fun onStop() {
        super.onStop()
        val taskManager = (application as NekoPaintApplication).container.taskManager
        // 页面不可见时暂停 WebSocket 重连；已在线连接保留，后台仍可收到完成通知。
        taskManager.setForeground(false)
        taskManager.flushPending()
    }
}
