package com.emebesoft.retroemebe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.emebesoft.retroemebe.ui.app.AppRoot
import com.emebesoft.retroemebe.ui.theme.RetroEmebeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RetroEmebeTheme {
                AppRoot()
            }
        }
    }
}
