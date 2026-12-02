package com.khovakrishnapilato.pixelpaper

import android.app.ActivityManager
import android.app.Application
import android.os.StatFs
import android.os.StrictMode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.khovakrishnapilato.pixelpaper.data.Library
import com.khovakrishnapilato.pixelpaper.data.Settings
import com.khovakrishnapilato.pixelpaper.data.db.LibraryDatabase
import com.khovakrishnapilato.pixelpaper.data.edit.DraftStore
import com.khovakrishnapilato.pixelpaper.data.edit.MarkStore
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.files.AndroidImageProbe
import com.khovakrishnapilato.pixelpaper.data.files.FileStore
import com.khovakrishnapilato.pixelpaper.media.Exporter
import com.khovakrishnapilato.pixelpaper.media.Importer
import com.khovakrishnapilato.pixelpaper.media.PdfPages
import com.khovakrishnapilato.pixelpaper.media.Renderer
import com.khovakrishnapilato.pixelpaper.media.Thumbnail
import com.khovakrishnapilato.pixelpaper.media.Thumbnails
import com.khovakrishnapilato.pixelpaper.media.pictureLoader
import com.khovakrishnapilato.pixelpaper.state.Handover
import com.khovakrishnapilato.pixelpaper.state.Messages
import com.khovakrishnapilato.pixelpaper.state.Work
import com.khovakrishnapilato.pixelpaper.stress.StressTest
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What lives as long as the process. Built by hand: it is the whole graph, and it is cheap to start. */
class AppContainer(app: Application) {
    private val io = Dispatchers.IO
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val files = FileStore(
        filesDir = app.filesDir,
        cacheDir = app.cacheDir,
        // Where the Flutter app kept its library: its files are adopted where they are.
        legacyDir = app.getDir("flutter", Application.MODE_PRIVATE),
        io = io,
        // What is free now. The allocatable figure already holds back a reserve: ours would count twice.
        freeSpace = { StatFs(app.filesDir.path).availableBytes },
    )
    val marks = MarkStore(files.marks)
    val drafts = DraftStore(files.drafts)
    val library = Library(LibraryDatabase.open(app), files, marks, drafts, AndroidImageProbe, PdfPages::count, io)
    private val renderer = Renderer(AndroidImageProbe, marks, io) {
        val memory = ActivityManager.MemoryInfo()
        app.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        memory.availMem - memory.threshold
    }

    /** Light, colour and look copied in the editor, ready to be put on other photographs. */
    val copied = MutableStateFlow<Recipe?>(null)
    val settings = Settings(
        PreferenceDataStoreFactory.create { app.preferencesDataStoreFile("settings") },
    )
    val messages = Messages()

    /** False until the first screen has what it shows: until then the splash stays. */
    val ready = MutableStateFlow(false)
    val work = Work(scope, messages)
    val importer = Importer(app.contentResolver, library, files, io)
    val exporter = Exporter(library, files, renderer, io)
    val handover = Handover(app.contentResolver, work, messages, io)
    private val thumbnails = Thumbnails(files, renderer, io)

    private val activities = app.getSystemService(ActivityManager::class.java)

    /** The memory of the phone, at this moment. */
    val memory: ActivityManager.MemoryInfo get() = ActivityManager.MemoryInfo().also(activities::getMemoryInfo)

    suspend fun preview(thumbnail: Thumbnail): File = thumbnails.get(thumbnail)

    /** Only the demo has one. */
    val stress: StressTest? = if (BuildConfig.SAMPLES) StressTest(this, app.assets) else null

    fun pictureLoader(context: PlatformContext): ImageLoader = pictureLoader(context, thumbnails, renderer, io)
}

class PixelPaperApp :
    Application(),
    SingletonImageLoader.Factory {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) enableStrictMode()
        if (BuildConfig.SAMPLES) container.scope.launch { Samples(container, assets).lay() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = container.pictureLoader(context)

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().penaltyDeathOnNetwork().build(),
        )
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build())
    }
}
