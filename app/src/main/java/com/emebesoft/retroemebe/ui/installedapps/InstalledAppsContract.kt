package com.emebesoft.retroemebe.ui.installedapps

import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.data.InstalledApp

internal data class InstalledAppsState(
    val apps: List<InstalledApp> = emptyList(),
    val loading: Boolean = false,
    val error: UiText? = null,
)

internal sealed interface InstalledAppsIntent {
    data object Open : InstalledAppsIntent
    data class Launch(val app: InstalledApp) : InstalledAppsIntent
    data object Back : InstalledAppsIntent
}

internal sealed interface InstalledAppsEffect {
    data object Closed : InstalledAppsEffect
}
