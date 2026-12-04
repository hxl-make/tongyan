package com.tongyan.app

import android.os.Bundle
import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import com.tongyan.app.data.DormRepository
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.AppNav
import com.tongyan.app.ui.theme.TongyanTheme

class DormViewModel(application: Application) : AndroidViewModel(application) {
    val repo = DormRepository(application)
    val syncManager = LanSyncManager(repo, application.getSharedPreferences("guest_reconnect", Context.MODE_PRIVATE))

    override fun onCleared() = syncManager.shutdown()
}

class MainActivity : ComponentActivity() {
    private val dorm: DormViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = dorm.repo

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
                AppNav(state = state, repo = repo, syncManager = dorm.syncManager, isDark = dark)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        dorm.syncManager.setClientVisible(true)
    }

    override fun onStop() {
        dorm.syncManager.setClientVisible(false)
        super.onStop()
    }
}
