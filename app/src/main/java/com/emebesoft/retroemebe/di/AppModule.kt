package com.emebesoft.retroemebe.di

import android.content.Context
import com.emebesoft.retroemebe.LastCrash
import com.emebesoft.retroemebe.LastCrashFile
import com.emebesoft.retroemebe.data.DeviceSettings
import com.emebesoft.retroemebe.data.FolderBrowser
import com.emebesoft.retroemebe.data.GameScanner
import com.emebesoft.retroemebe.data.Gamelists
import com.emebesoft.retroemebe.data.InstalledApps
import com.emebesoft.retroemebe.data.LocalSystemRepository
import com.emebesoft.retroemebe.data.retroarch.RetroArchControls
import com.emebesoft.retroemebe.data.retroarch.RetroArchCores
import com.emebesoft.retroemebe.data.retroarch.RetroArchHistoryCores
import com.emebesoft.retroemebe.data.retroarch.RetroArchLauncher
import com.emebesoft.retroemebe.data.RomFolders
import com.emebesoft.retroemebe.data.ScreenScraperSettings
import com.emebesoft.retroemebe.data.StorageAccess
import com.emebesoft.retroemebe.data.SystemInfoRepository
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.data.pc.PcShareSettings
import com.emebesoft.retroemebe.data.scraper.ScrapeManager
import com.emebesoft.retroemebe.data.scraper.ScraperStore
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

/** The folder where ScreenScraper's answers and images are kept between sessions. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class ScreenScraperCache

/** The dispatcher for blocking work (files, USB). A parameter, so tests can run it at once. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class IoDispatcher

/**
 * The app's shared objects, one of each for the whole app (what AppContainer used to create).
 * The data classes stay free of Hilt: they are built here, so they can still be created by hand
 * (in tests, for example).
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AppModule {
    @Provides @Singleton
    fun systems(@ApplicationContext context: Context): SystemRepository = LocalSystemRepository(context)

    @Provides @Singleton
    fun scanner() = GameScanner()

    @Provides @Singleton
    fun scraperStore(@ApplicationContext context: Context) = ScraperStore(context)

    @Provides @Singleton
    fun screenScraper(@ApplicationContext context: Context) = ScreenScraperSettings(context)

    @Provides @ScreenScraperCache
    fun screenScraperCache(@ApplicationContext context: Context) = File(context.noBackupFilesDir, "screenscraper")

    @Provides @Singleton
    fun scrapeManager(
        store: ScraperStore,
        screenScraper: ScreenScraperSettings,
        @ScreenScraperCache cache: File,
    ) = ScrapeManager(store, screenScraper, cache)

    @Provides @Singleton
    fun controls(@ApplicationContext context: Context) = RetroArchControls(context)

    @Provides @Singleton
    fun launcher(@ApplicationContext context: Context, controls: RetroArchControls) = RetroArchLauncher(context, controls)

    @Provides @Singleton
    fun storage(@ApplicationContext context: Context) = StorageAccess(context)

    @Provides @Singleton
    fun folders(@ApplicationContext context: Context) = FolderBrowser(context)

    @Provides @Singleton
    fun deviceSettings(@ApplicationContext context: Context) = DeviceSettings(context)

    @Provides @Singleton
    fun systemInfo(@ApplicationContext context: Context) = SystemInfoRepository(context)

    @Provides @Singleton
    fun pcShare(@ApplicationContext context: Context) = PcShareSettings(context)

    @Provides @Singleton
    fun romFolders(@ApplicationContext context: Context) = RomFolders(context)

    @Provides @Singleton
    fun retroArchCores(): RetroArchCores = RetroArchHistoryCores()

    @Provides @Singleton
    fun installedApps(@ApplicationContext context: Context) = InstalledApps(context)

    @Provides @Singleton
    fun gamelists() = Gamelists()

    @Provides
    fun lastCrash(file: LastCrashFile): LastCrash = file

    @Provides @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

/** For the few places Hilt cannot inject into, such as RetroEmebeNavHost (a composable, not a ViewModel). */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface AppEntryPoint {
    fun storage(): StorageAccess
    fun installedApps(): InstalledApps
}
