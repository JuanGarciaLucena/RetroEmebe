package com.emebesoft.retroemebe

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.emebesoft.retroemebe.data.resolveActivityCompat
import com.emebesoft.retroemebe.ui.navigation.RetroEmebeNavHost
import com.emebesoft.retroemebe.ui.navigation.HomeButton
import com.emebesoft.retroemebe.ui.splash.SplashScreen
import com.emebesoft.retroemebe.ui.controllers.GamepadInput
import com.emebesoft.retroemebe.ui.theme.RetroEmebeTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Back on the systems screen: as the home screen there is nothing to go back to.
        // Screens with their own Back handling take it first.
        onBackPressedDispatcher.addCallback(this) {
            if (!isHomeScreen()) finish()
        }
        setContent {
            RetroEmebeTheme {
                // Saved, so the animation only plays when the app really starts.
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Box(modifier = Modifier.fillMaxSize()) {
                    // The library loads underneath while the splash plays.
                    RetroEmebeNavHost()
                    if (showSplash) SplashScreen(onFinished = { showSplash = false })
                }
            }
        }
    }

    /** The Home button opens this activity again: go back to the systems screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) HomeButton.pressed()
    }

    /** Whether the TV uses RetroEmebe as its home screen. */
    private fun isHomeScreen(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivityCompat(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
    }

    // The controller screens read buttons here, before the focus system moves with them.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        GamepadInput.onKey(event) || super.dispatchKeyEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        GamepadInput.onMotion(event) || super.dispatchGenericMotionEvent(event)
}
