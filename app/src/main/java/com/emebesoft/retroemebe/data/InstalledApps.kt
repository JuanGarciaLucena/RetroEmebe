package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import java.text.Collator
import java.util.Locale

/** An app that can be opened from the TV's home screen. */
internal data class InstalledApp(
    val packageName: String,
    val activity: String,
    val label: String,
    /** Has a TV banner (a wide image) rather than only a square icon. */
    val hasBanner: Boolean,
)

/** The other apps on the TV, so RetroEmebe can be the home screen and still open them. */
internal class InstalledApps(context: Context) {
    private val context = context.applicationContext
    private val packageManager = this.context.packageManager

    /** TV apps first (LEANBACK_LAUNCHER), then phone-style ones; one entry per app, sorted by name. */
    fun list(): List<InstalledApp> {
        val tv = query(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val phone = query(Intent.CATEGORY_LAUNCHER)
        val seen = mutableSetOf<String>()
        val apps = (tv + phone).mapNotNull { info ->
            val activity = info.activityInfo ?: return@mapNotNull null
            val packageName = activity.packageName
            if (packageName == context.packageName || !seen.add(packageName)) return@mapNotNull null
            InstalledApp(
                packageName = packageName,
                activity = activity.name,
                label = info.loadLabel(packageManager).toString().trim().ifBlank { packageName },
                hasBanner = activity.banner != 0 || activity.applicationInfo.banner != 0,
            )
        }
        val collator = Collator.getInstance(Locale.forLanguageTag("es-ES")).apply { strength = Collator.PRIMARY }
        return apps.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    /** The banner of a TV app, or its icon. Null when the app has gone. */
    fun image(app: InstalledApp): Drawable? = runCatching {
        val info = packageManager.getActivityInfo(ComponentName(app.packageName, app.activity), 0)
        info.loadBanner(packageManager) ?: info.applicationInfo.loadBanner(packageManager)
            ?: info.loadIcon(packageManager)
    }.getOrNull()

    /** Returns null when the app opened, or a message explaining why it could not. */
    fun launch(app: InstalledApp): UiText? {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(app.packageName, app.activity)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return try {
            context.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            UiText.res(R.string.installed_apps_error_missing, app.label)
        } catch (_: SecurityException) {
            UiText.res(R.string.installed_apps_error_blocked, app.label)
        }
    }

    private fun query(category: String): List<ResolveInfo> =
        runCatching {
            packageManager.queryIntentActivitiesCompat(Intent(Intent.ACTION_MAIN).addCategory(category))
        }.getOrDefault(emptyList())
}
