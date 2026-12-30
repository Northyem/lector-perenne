package app.lumen.epubreader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import app.lumen.epubreader.bridge.BookCategory
import app.lumen.epubreader.bridge.LibraryBook
import app.lumen.epubreader.bridge.LumenBridge
import app.lumen.epubreader.bridge.ReaderSettings
import app.lumen.epubreader.bridge.ThemeTokens
import app.lumen.epubreader.extensions.ExtensionLibraryStore
import app.lumen.epubreader.extensions.SavedExtensionItem
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory

data class StartupSnapshot(
    val books: List<LibraryBook> = emptyList(),
    val categories: List<BookCategory> = emptyList(),
    val settings: ReaderSettings = ReaderSettings(),
    val themeTokens: ThemeTokens = ThemeTokens(),
    val savedExtensionItems: Map<String, SavedExtensionItem> = emptyMap(),
    val initError: String? = null,
)

class LumenApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        appContext = this
        prewarmStartupAsync()
    }

    /**
     * Arranca la carga crítica fuera del hilo principal en el mismo instante en que
     * nace el proceso: `LumenApplication.onCreate()` termina en <1 ms y cuando
     * `MainActivity` pinta el primer fotograma, el snapshot ya suele estar en RAM.
     */
    private fun prewarmStartupAsync() {
        val app = this
        val dataDir = filesDir.absolutePath + "/lumen_data"
        val deferred = CompletableDeferred<StartupSnapshot>()
        startupSnapshotDeferred = deferred

        startupScope.launch {
            val snapshot = try {
                val savedExtAsync = async { runCatching { ExtensionLibraryStore.ensureLoaded(app) }.getOrDefault(emptyMap()) }
                val initRes = runCatching { LumenBridge.init(dataDir) }.getOrElse { Result.failure(it) }
                if (initRes.isFailure) {
                    StartupSnapshot(
                        savedExtensionItems = savedExtAsync.await(),
                        initError = initRes.exceptionOrNull()?.message ?: "Error al iniciar núcleo nativo",
                    )
                } else {
                    val books = runCatching { LumenBridge.listBooks().getOrDefault(emptyList()) }.getOrDefault(emptyList())
                    val categories = runCatching { LumenBridge.listCategories().getOrDefault(emptyList()) }.getOrDefault(emptyList())
                    val settings = runCatching { LumenBridge.getSettings().getOrDefault(ReaderSettings()) }.getOrDefault(ReaderSettings())
                    val tokens = runCatching { LumenBridge.getThemeTokens().getOrDefault(ThemeTokens()) }.getOrDefault(ThemeTokens())
                    StartupSnapshot(
                        books = books,
                        categories = categories,
                        settings = settings,
                        themeTokens = tokens,
                        savedExtensionItems = savedExtAsync.await(),
                    )
                }
            } catch (t: Throwable) {
                StartupSnapshot(initError = t.message ?: "Error al iniciar núcleo nativo")
            }
            warmSnapshot = snapshot
            deferred.complete(snapshot)
        }

        // Registro de dependencias de extensiones y canal de notificaciones fuera de la ruta crítica
        startupScope.launch {
            runCatching { ensureExtensionDependenciesRegistered(app) }
            runCatching { createPlaybackNotificationChannel(app) }
        }
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "lumen_epub_playback"

        @Volatile
        var appContext: Context? = null
            private set

        @Volatile
        private var depsRegistered: Boolean = false
        private val depsLock = Any()

        @Volatile
        private var warmSnapshot: StartupSnapshot? = null

        @Volatile
        private var startupSnapshotDeferred: CompletableDeferred<StartupSnapshot>? = null

        private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun peekWarmStartupSnapshot(): StartupSnapshot? = warmSnapshot

        suspend fun awaitStartupSnapshot(app: Application): StartupSnapshot {
            warmSnapshot?.let { return it }
            startupSnapshotDeferred?.let { return it.await() }
            val dataDir = app.filesDir.absolutePath + "/lumen_data"
            val initRes = LumenBridge.init(dataDir)
            val savedExt = runCatching { ExtensionLibraryStore.ensureLoaded(app) }.getOrDefault(emptyMap())
            val snap = if (initRes.isFailure) {
                StartupSnapshot(
                    savedExtensionItems = savedExt,
                    initError = initRes.exceptionOrNull()?.message,
                )
            } else {
                StartupSnapshot(
                    books = LumenBridge.listBooks().getOrDefault(emptyList()),
                    categories = LumenBridge.listCategories().getOrDefault(emptyList()),
                    settings = LumenBridge.getSettings().getOrDefault(ReaderSettings()),
                    themeTokens = LumenBridge.getThemeTokens().getOrDefault(ThemeTokens()),
                    savedExtensionItems = savedExt,
                )
            }
            warmSnapshot = snap
            return snap
        }

        fun ensureExtensionDependenciesRegistered(app: Application) {
            if (depsRegistered) return
            synchronized(depsLock) {
                if (depsRegistered) return
                Injekt.addSingleton<Application>(app)
                Injekt.addSingletonFactory<NetworkHelper> { NetworkHelper(app) }
                Injekt.addSingletonFactory<Json> {
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                        coerceInputValues = true
                    }
                }
                depsRegistered = true
            }
        }

        private fun createPlaybackNotificationChannel(app: Application) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    PLAYBACK_CHANNEL_ID,
                    app.getString(R.string.playback_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = app.getString(R.string.playback_channel_description)
                    setShowBadge(false)
                }
                val manager = app.getSystemService(NotificationManager::class.java)
                manager?.createNotificationChannel(channel)
            }
        }
    }
}
