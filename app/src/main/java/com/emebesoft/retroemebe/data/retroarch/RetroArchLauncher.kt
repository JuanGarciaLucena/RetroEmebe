package com.emebesoft.retroemebe.data.retroarch

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.data.resolveActivityCompat
import com.emebesoft.retroemebe.data.sharedStorage
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem
import java.io.File

private const val retroActivity = "com.retroarch.browser.retroactivity.RetroActivityFuture"
/** RetroArch builds, in the order they are tried. */
internal val retroPackages = listOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32")

/** Opens a game in RetroArch with the core configured for its system. */
internal class RetroArchLauncher(context: Context, private val controls: RetroArchControls) {
    private val context = context.applicationContext

    /**
     * Opens [game] with [core] (the system's one unless another was detected).
     * Returns null when RetroArch was opened, or a message explaining why it could not be.
     */
    fun launch(system: GameSystem, game: Game, core: String = system.core): UiText? {
        if (!game.file.isFile || !game.file.canRead()) {
            return UiText.res(R.string.launch_error_unreadable)
        }

        val manager = context.packageManager
        for (packageName in retroPackages) {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(packageName, retroActivity)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val activity = manager.resolveActivityCompat(intent)?.activityInfo ?: continue
            val config = File(
                sharedStorage(),
                "Android/data/$packageName/files/retroarch.cfg",
            )
            intent.putExtra("ROM", game.file.absolutePath)
            val library = corePath(core, packageName, activity.applicationInfo.dataDir.orEmpty())
            intent.putExtra("LIBRETRO", library)
            intent.putExtra("CONFIGFILE", config.path)
            // RetroArch rewrites its config when it closes: put the controller settings back.
            controls.applyBeforeLaunch(packageName)
            try {
                context.startActivity(intent)
                return null
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                return UiText.res(R.string.launch_error_not_allowed)
            }
        }
        return UiText.res(R.string.launch_error_not_found, core)
    }
}

private fun corePath(core: String, launcherPackage: String, dataDir: String): String {
    if (core.startsWith('/')) return core

    val suffix = "_libretro_android.so"
    val fileName = when {
        core.endsWith(".so") -> core
        core.endsWith("_libretro") -> "${core}_android.so"
        else -> core + suffix
    }
    return File(dataDir.ifBlank { "/data/data/$launcherPackage" }, "cores/$fileName").path
}
