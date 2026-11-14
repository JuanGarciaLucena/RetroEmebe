package com.emebesoft.retroemebe

import android.app.Application
import android.content.Context
import com.emebesoft.retroemebe.data.DeviceSettings
import com.emebesoft.retroemebe.data.FolderBrowser
import com.emebesoft.retroemebe.data.GameScanner
import com.emebesoft.retroemebe.data.RomFolders
import com.emebesoft.retroemebe.data.pc.PcShareSettings
import com.emebesoft.retroemebe.data.RetroArchControls
import com.emebesoft.retroemebe.data.RetroArchCores
import com.emebesoft.retroemebe.data.RetroArchLauncher
import com.emebesoft.retroemebe.data.StorageAccess
import com.emebesoft.retroemebe.data.SystemInfoRepository
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.scraper.ScrapeManager
import com.emebesoft.retroemebe.scraper.ScraperStore

class RetroEmebeApp : Application() {
    internal val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        installCrashLog(this)
    }
}

/** Creates the app's dependencies once and shares them with every screen. */
internal class AppContainer(context: Context) {
    val systems = SystemRepository(context)
    val scanner = GameScanner()
    val scraperStore = ScraperStore(context)
    val scrapeManager = ScrapeManager(scraperStore)
    val controls = RetroArchControls(context)
    val launcher = RetroArchLauncher(context, controls)
    val storage = StorageAccess(context)
    val folders = FolderBrowser(context)
    val deviceSettings = DeviceSettings(context)
    val systemInfo = SystemInfoRepository(context)
    val pcShare = PcShareSettings(context)
    val romFolders = RomFolders(context)
    val retroArchCores = RetroArchCores()
}
