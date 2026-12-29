package app.lumen.epubreader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import app.lumen.epubreader.bridge.LumenBridge
import app.lumen.epubreader.extensions.ExtensionLibraryStore
import app.lumen.epubreader.extensions.ExtensionUpdatesStore
import app.lumen.epubreader.settings.PerFilePageModeStore
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory

class LumenApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        appContext = this
        registerExtensionDependencies()
        prewarmStartupAsync()
    }

    private fun registerExtensionDependencies() {
        Injekt.addSingleton<Application>(this)
        Injekt.addSingletonFactory<NetworkHelper> { NetworkHelper(this) }
        Injekt.addSingletonFactory<Json> {
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
                coerceInputValues = true
            }
        }
    }

    /**
     * Precarga en paralelo (fuera del hilo principal) la librería nativa, el catálogo local
     * y los stores ligeros mientras Android infla MainActivity y el primer fotograma de Compose.
     */
    private fun prewarmStartupAsync() {
        val ctx = this
        val dataDir = filesDir.absolutePath + "/lumen_data"
        startupScope.launch {
            runCatching { LumenBridge.init(dataDir) }
        }
        startupScope.launch {
            runCatching { ExtensionLibraryStore.ensureLoaded(ctx) }
            runCatching { PerFilePageModeStore.ensureLoaded(ctx) }
            runCatching { ExtensionUpdatesStore.ensureLoaded(ctx) }
            runCatching { createPlaybackNotificationChannel() }
        }
    }

    private fun createPlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.playback_channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "lumen_epub_playback"

        @Volatile
        var appContext: Context? = null
            private set

        private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
