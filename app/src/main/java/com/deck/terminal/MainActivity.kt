package com.deck.terminal

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.deck.terminal.bootstrap.BootstrapInstaller
import com.deck.terminal.bootstrap.BootstrapState
import com.deck.terminal.service.TerminalSessionService
import com.deck.terminal.ui.TerminalScreen
import com.deck.terminal.ui.theme.DeckTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var bootstrapInstaller: BootstrapInstaller
    private var terminalService by mutableStateOf<TerminalSessionService?>(null)
    private var isServiceBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val localBinder = service as? TerminalSessionService.LocalBinder ?: return
            val boundService = localBinder.getService()
            terminalService = boundService
            boundService.ensureDefaultSession()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            terminalService = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        com.deck.terminal.data.DeckSettingsRepository(applicationContext).load()
        bootstrapInstaller = BootstrapInstaller(applicationContext)

        lifecycleScope.launch {
            bootstrapInstaller.state.collect { state ->
                if (state is BootstrapState.Ready) {
                    startAndBindSessionService()
                }
            }
        }

        lifecycleScope.launch {
            bootstrapInstaller.ensureInstalled()
        }

        setContent {
            DeckTheme {
                TerminalScreen(
                    bootstrapStateFlow = bootstrapInstaller.state,
                    service = terminalService,
                    onRetryBootstrap = {
                        lifecycleScope.launch {
                            bootstrapInstaller.retryInstall()
                        }
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        if (isServiceBound) {
            unbindService(serviceConnection)
            isServiceBound = false
        }
        super.onDestroy()
    }

    private fun startAndBindSessionService() {
        if (isServiceBound) return
        val intent = TerminalSessionService.startServiceIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        isServiceBound = bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }
}
