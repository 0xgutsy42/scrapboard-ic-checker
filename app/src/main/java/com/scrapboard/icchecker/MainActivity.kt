package com.scrapboard.icchecker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.scrapboard.icchecker.ui.ICCheckerTheme
import com.scrapboard.icchecker.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ICCheckerTheme {
                MainScreen()
            }
        }
    }
}
