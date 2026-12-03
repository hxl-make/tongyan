package com.tongyan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.tongyan.app.data.DormRepository
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.AppNav
import com.tongyan.app.ui.theme.TongyanTheme

class MainActivity : ComponentActivity() {

    private lateinit var repo: DormRepository
    private lateinit var syncManager: LanSyncManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repo = DormRepository(applicationContext)
        syncManager = LanSyncManager(repo)

        setContent {
            val state by repo.state.collectAsState()
            val dark = state.darkMode ?: isSystemInDarkTheme()
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            TongyanTheme(darkOverride = state.darkMode) {
                AppNav(state = state, repo = repo, syncManager = syncManager, isDark = dark)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::syncManager.isInitialized) {
            syncManager.shutdown()
        }
    }
}
