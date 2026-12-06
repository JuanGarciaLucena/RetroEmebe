package com.emebesoft.retroemebe.data

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build

/*
 * Android 13 deprecated the PackageManager queries that take int flags, in favour of
 * ResolveInfoFlags, which Android 9 to 12 do not have. These use the right one for each version.
 */

internal fun PackageManager.resolveActivityCompat(intent: Intent, flags: Int = 0): ResolveInfo? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        resolveActivity(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
    } else {
        resolveActivityLegacy(intent, flags)
    }

internal fun PackageManager.queryIntentActivitiesCompat(intent: Intent, flags: Int = 0): List<ResolveInfo> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
    } else {
        queryIntentActivitiesLegacy(intent, flags)
    }

@Suppress("DEPRECATION")
private fun PackageManager.resolveActivityLegacy(intent: Intent, flags: Int): ResolveInfo? =
    resolveActivity(intent, flags)

@Suppress("DEPRECATION")
private fun PackageManager.queryIntentActivitiesLegacy(intent: Intent, flags: Int): List<ResolveInfo> =
    queryIntentActivities(intent, flags)
