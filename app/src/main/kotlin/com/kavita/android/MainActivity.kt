package com.kavita.android

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.kavita.android.data.KavitaAppContainer
import com.kavita.android.data.local.SessionState
import com.kavita.android.ui.theme.KavitaTheme

object VolumeKeyDispatcher {
    @Volatile
    var onVolumeUp: (() -> Boolean)? = null

    @Volatile
    var onVolumeDown: (() -> Boolean)? = null
}

class MainActivity : ComponentActivity() {
    private lateinit var container: KavitaAppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = (application as KavitaApplication).container
        enableEdgeToEdge()
        setContent {
            val session by container.sessionStore.sessionFlow.collectAsState(initial = SessionState())
            KavitaTheme(themeMode = session.themeMode) {
                KavitaNavigation(container = container)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (VolumeKeyDispatcher.onVolumeUp?.invoke() == true) return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (VolumeKeyDispatcher.onVolumeDown?.invoke() == true) return true
                }
            }
        } else if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP && VolumeKeyDispatcher.onVolumeUp != null) return true
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && VolumeKeyDispatcher.onVolumeDown != null) return true
        }
        return super.dispatchKeyEvent(event)
    }
}
