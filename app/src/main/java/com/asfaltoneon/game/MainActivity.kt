package com.asfaltoneon.game

import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.asfaltoneon.game.data.SaveManager
import com.asfaltoneon.game.engine.GameRenderer
import com.asfaltoneon.game.engine.InputState
import com.asfaltoneon.game.ui.GameHudOverlay

class MainActivity : ComponentActivity() {
    private lateinit var glView: GLSurfaceView
    private val inputState = InputState()
    private val renderer = GameRenderer(inputState)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderer.saveManager = SaveManager(this)
        enableEdgeToEdge()
        hideSystemBars()

        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { glView },
                        modifier = Modifier.fillMaxSize()
                    )
                    GameHudOverlay(renderer = renderer)
                }
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
        renderer.audio.start()
    }

    override fun onPause() {
        super.onPause()
        glView.onPause()
        renderer.audio.stop()
    }
}
