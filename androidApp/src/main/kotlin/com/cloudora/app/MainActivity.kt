package com.cloudora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import com.cloudora.app.data.AndroidSessionStore
import com.cloudora.app.ui.CloudoraApp
import com.cloudora.app.ui.theme.CloudoraTheme
import com.cloudora.app.viewmodel.CloudoraViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: CloudoraViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sessionStore = AndroidSessionStore(applicationContext)
        val factory = CloudoraViewModel.Factory(sessionStore = sessionStore)
        viewModel = ViewModelProvider(this, factory)[CloudoraViewModel::class.java]

        setContent {
            var themeConfig by remember { mutableStateOf(sessionStore.themeConfig) }
            CloudoraTheme(config = themeConfig) {
                CloudoraApp(
                    viewModel = viewModel,
                    themeConfig = themeConfig,
                    onThemeConfigChange = { updated ->
                        themeConfig = updated
                        sessionStore.themeConfig = updated
                    },
                    onExitApp = { finishAffinity() },
                )
            }
        }
    }
}
