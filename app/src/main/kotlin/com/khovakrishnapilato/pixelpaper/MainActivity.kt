package com.khovakrishnapilato.pixelpaper

import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.khovakrishnapilato.pixelpaper.ui.PixelPaperRoot
import com.khovakrishnapilato.pixelpaper.ui.theme.PixelPaperTheme
import kotlinx.coroutines.flow.StateFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        super.onCreate(savedInstanceState)
        val container = (application as PixelPaperApp).container
        holdSplash(container.ready)
        splashScreen.setOnExitAnimationListener { splash ->
            splash.animate()
                .alpha(0f)
                .setDuration(SPLASH_FADE_MILLIS)
                .withEndAction(splash::remove)
                .start()
        }
        setContent {
            PixelPaperTheme { PixelPaperRoot(container) }
        }
    }

    /**
     * Keeps the splash until the table has its first rows, so that what appears can be used at once. Never longer
     * than a moment: a library that is slow to open must not look like an app that does not start.
     */
    private fun holdSplash(ready: StateFlow<Boolean>) {
        val content = findViewById<View>(android.R.id.content)
        val giveUp = SystemClock.uptimeMillis() + SPLASH_LIMIT_MILLIS
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val go = ready.value || SystemClock.uptimeMillis() > giveUp
                    if (go) content.viewTreeObserver.removeOnPreDrawListener(this)
                    return go
                }
            },
        )
    }

    private companion object {
        const val SPLASH_LIMIT_MILLIS = 2_500L
        const val SPLASH_FADE_MILLIS = 220L
    }
}
