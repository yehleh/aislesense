package com.yehleh.aislesense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yehleh.aislesense.nav.AppNavHost
import com.yehleh.aislesense.ui.theme.AisleSenseTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AisleSenseTheme {
                AppNavHost()
            }
        }
    }
}
