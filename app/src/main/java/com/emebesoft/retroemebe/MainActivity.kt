package com.emebesoft.retroemebe

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.emebesoft.retroemebe.ui.app.AppRoot
import com.emebesoft.retroemebe.ui.app.SplashScreen
import com.emebesoft.retroemebe.ui.controllers.GamepadInput
import com.emebesoft.retroemebe.ui.theme.RetroEmebeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RetroEmebeTheme {
                // Saved, so the animation only plays when the app really starts.
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Box(modifier = Modifier.fillMaxSize()) {
                    // The library loads underneath while the splash plays.
                    AppRoot()
                    if (showSplash) SplashScreen(onFinished = { showSplash = false })
                }
            }
        }
    }

    // The controller screens read buttons here, before the focus system moves with them.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        GamepadInput.onKey(event) || super.dispatchKeyEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        GamepadInput.onMotion(event) || super.dispatchGenericMotionEvent(event)
}
