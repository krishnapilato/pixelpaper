package com.khovakrishnapilato.pixelpaper

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.khovakrishnapilato.pixelpaper.ui.PixelPaperRoot
import com.khovakrishnapilato.pixelpaper.ui.theme.PixelPaperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        super.onCreate(savedInstanceState)
        val container = (application as PixelPaperApp).container
        setContent {
            PixelPaperTheme { PixelPaperRoot(container) }
        }
    }
}
