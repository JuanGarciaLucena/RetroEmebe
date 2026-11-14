package com.emebesoft.retroemebe.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Environment
import com.emebesoft.retroemebe.Game
import com.emebesoft.retroemebe.GameSystem
import java.io.File

private const val retroActivity = "com.retroarch.browser.retroactivity.RetroActivityFuture"
private val retroPackages = listOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32")

/** Opens a game in RetroArch with the core configured for its system. */
internal class RetroArchLauncher(context: Context) {
    private val context = context.applicationContext

    /** Returns null when RetroArch was opened, or a message explaining why it could not be. */
    fun launch(system: GameSystem, game: Game): String? {
        if (!game.file.isFile || !game.file.canRead()) {
            return "No se puede leer esta ROM. Revisa la carpeta o vuelve a conectar el USB."
        }

        val manager = context.packageManager
        for (packageName in retroPackages) {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(packageName, retroActivity)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val activity = manager.resolveActivity(intent, 0)?.activityInfo ?: continue
            val config = File(
                Environment.getExternalStorageDirectory(),
                "Android/data/$packageName/files/retroarch.cfg",
            )
            intent.putExtra("ROM", game.file.absolutePath)
            val library = corePath(system.core, packageName, activity.applicationInfo.dataDir.orEmpty())
            intent.putExtra("LIBRETRO", library)
            intent.putExtra("CONFIGFILE", config.path)
            try {
                context.startActivity(intent)
                return null
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                return "Esta instalación de RetroArch no permite abrir juegos desde RetroEmebe."
            }
        }
        return "No se encontró RetroArch. Instálalo y descarga el núcleo ${system.core}."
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
