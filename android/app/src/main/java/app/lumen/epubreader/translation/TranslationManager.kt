package app.lumen.epubreader.translation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.LruCache
import app.lumen.epubreader.LumenApplication
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Motores de traducción locales disponibles en Lector Perenne:
 * - ML Kit (~30 MB, instantáneo)
 * - NPU (Gemini Nano vía Android AICore, contextual y sin descargas pesadas)
 */
enum class TranslationEngineMode(
    val wire: String,
    val labelEs: String,
    val shortBadge: String,
    val descriptionEs: String,
) {
    FAST_MLKIT(
        wire = "mlkit",
        labelEs = "Rápido (ML Kit)",
        shortBadge = "MKL",
        descriptionEs = "Instantáneo (~30 MB), ideal para lectura fluida y mínimo consumo de batería.",
    ),
    NPU_GEMINI_NANO(
        wire = "gemini_nano",
        labelEs = "NPU (Gemini Nano)",
        shortBadge = "NPU",
        descriptionEs = "Acelerado por NPU vía Android AICore (0 MB extra) con mayor naturalidad y contexto.",
    );

    companion object {
        fun fromWire(wire: String?): TranslationEngineMode =
            entries.firstOrNull { it.wire == wire } ?: FAST_MLKIT
    }
}

/**
 * Idiomas de origen soportados para traducción local hacia español.
 * Inglés → Español es el par principal y predeterminado.
 */
enum class SourceLanguage(
    val mlKitCode: String,
    val labelEs: String,
    val shortCode: String,
) {
    ENGLISH(TranslateLanguage.ENGLISH, "Inglés", "EN"),
    FRENCH(TranslateLanguage.FRENCH, "Francés", "FR"),
    PORTUGUESE(TranslateLanguage.PORTUGUESE, "Portugués", "PT"),
    GERMAN(TranslateLanguage.GERMAN, "Alemán", "DE"),
    ITALIAN(TranslateLanguage.ITALIAN, "Italiano", "IT"),
    JAPANESE(TranslateLanguage.JAPANESE, "Japonés", "JA"),
    KOREAN(TranslateLanguage.KOREAN, "Coreano", "KO");

    companion object {
        fun fromCode(code: String?): SourceLanguage =
            entries.firstOrNull { it.mlKitCode == code } ?: ENGLISH
    }
}

enum class TranslationDisplayMode(
    val wire: String,
    val labelEs: String,
    val descriptionEs: String,
) {
    TRANSLATION_ONLY(
        wire = "only",
        labelEs = "Solo traducción",
        descriptionEs = "Muestra el texto traducido al español con tu tipografía actual",
    ),
    BILINGUAL(
        wire = "bilingual",
        labelEs = "Bilingüe",
        descriptionEs = "Muestra la traducción al español y debajo el texto original en menor tamaño",
    );

    companion object {
        fun fromWire(wire: String?): TranslationDisplayMode =
            entries.firstOrNull { it.wire == wire } ?: TRANSLATION_ONLY
    }
}

sealed class TranslationModelStatus {
    data object Unknown : TranslationModelStatus()
    data object NotDownloaded : TranslationModelStatus()
    data object Downloading : TranslationModelStatus()
    data object Ready : TranslationModelStatus()
    data class Error(val message: String) : TranslationModelStatus()
}

data class TranslationPrefs(
    val engineMode: TranslationEngineMode = TranslationEngineMode.FAST_MLKIT,
    val sourceLanguage: SourceLanguage = SourceLanguage.ENGLISH,
    val displayMode: TranslationDisplayMode = TranslationDisplayMode.TRANSLATION_ONLY,
    val wifiOnlyDownload: Boolean = false,
    val skipAlreadySpanish: Boolean = true,
    val fallbackToMlKit: Boolean = true,
    /** Límite de párrafos traducidos simultáneamente desde la posición actual (0 = sin límite, predeterminado = 10). */
    val translatedParagraphLimit: Int = TranslationManager.DEFAULT_PARAGRAPH_LIMIT,
    val enabledBookIds: Set<String> = emptySet(),
) {
    fun isEnabledForBook(bookId: String): Boolean = bookId in enabledBookIds

    // Prefijos v3/v2 para refrescar entradas antiguas con preservación exacta de estructura y comillas
    fun engineCacheTag(): String = when (engineMode) {
        TranslationEngineMode.FAST_MLKIT -> "mlkit2"
        TranslationEngineMode.NPU_GEMINI_NANO -> "nano3"
    }
}

data class TranslatedParagraph(
    val original: String,
    val translated: String,
)

data class PageOcrTranslationResult(
    val pageIndex: Int,
    val sourceLanguage: SourceLanguage,
    val engineTag: String,
    val paragraphs: List<TranslatedParagraph>,
    val errorMessage: String? = null,
    val totalExtractedParagraphs: Int = paragraphs.size,
    val appliedParagraphLimit: Int = 0,
)

/**
 * Orquestador de traducción local en 2 modos (100% gratis, sin APIs de pago):
 * 1. **Rápido (ML Kit)**: paquete ~30 MB, instantáneo (~30 ms/párrafo).
 * 2. **NPU (Gemini Nano vía AICore)**: 0 MB en la app, acelerado por NPU con contexto breve,
 *    preservación estricta de saltos de línea/párrafo y respaldo automático a ML Kit por párrafo.
 */
object TranslationManager {

    const val DEFAULT_PARAGRAPH_LIMIT = 10
    const val MAX_PARAGRAPH_LIMIT = 100

    private const val PREFS_FILE = "translation_prefs.json"
    private const val CACHE_DIR = "translation_cache"
    private const val MAX_MEMORY_ENTRIES = 3_000
    private const val MAX_DISK_ENTRIES = 8_000
    private const val MAX_OCR_PAGES_IN_MEMORY = 48
    private const val MAX_MLKIT_CHUNK_CHARS = 850
    private const val MAX_NANO_CHUNK_CHARS = 720
    private const val MAX_OCR_BITMAP_DIM = 2_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initLock = Any()
    private val mlKitInitLock = Any()
    private val prefsLock = Any()
    private val diskLock = Any()
    private val downloadMutex = Mutex()
    private val translateSemaphore = Semaphore(4)
    private val ocrSemaphore = Semaphore(2)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    @Volatile
    private var mlKitContextInitialized = false

    private val _prefs = MutableStateFlow(TranslationPrefs())
    val prefs: StateFlow<TranslationPrefs> = _prefs.asStateFlow()

    private val _modelStatus = MutableStateFlow<TranslationModelStatus>(TranslationModelStatus.Unknown)
    val modelStatus: StateFlow<TranslationModelStatus> = _modelStatus.asStateFlow()

    private val _cachedEntriesCount = MutableStateFlow(0)
    val cachedEntriesCount: StateFlow<Int> = _cachedEntriesCount.asStateFlow()

    private val translators = ConcurrentHashMap<SourceLanguage, Translator>()
    private val inFlightTranslations = ConcurrentHashMap<String, Deferred<String>>()
    private val inFlightOcrPages = ConcurrentHashMap<String, Deferred<PageOcrTranslationResult>>()

    @Volatile
    private var textRecognizer: TextRecognizer? = null

    private val memoryCache = object : LruCache<String, String>(MAX_MEMORY_ENTRIES) {}

    private val diskCacheMap = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > MAX_DISK_ENTRIES
        }
    }

    private val pageOcrCache = object : LruCache<String, PageOcrTranslationResult>(MAX_OCR_PAGES_IN_MEMORY) {}

    @Volatile
    private var flushJob: Job? = null

    @Volatile
    private var prefetchJob: Job? = null

    private val sentenceBoundaryRegex = Regex("(?<=[.!?…][\"”’\\)\\]]?)\\s+")
    private val multiSpaceRegex = Regex("\\s+")
    private val wordRegex = Regex("[\\p{L}]+")

    private val spanishStopwords = setOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "que",
        "en", "por", "para", "con", "sin", "sobre", "entre", "hacia", "desde", "pero",
        "como", "más", "también", "porque", "cuando", "donde", "está", "están", "estaba",
        "había", "tenía", "dijo", "entonces", "mientras", "después", "antes", "muy",
        "todo", "todos", "toda", "todas", "este", "esta", "estos", "estas", "ese", "esa",
        "ella", "ellos", "ellas", "nosotros", "usted", "ustedes", "quien", "quienes",
        "aunque", "siempre", "nunca", "ahora", "aquí", "allí", "solo", "sólo", "puede",
        "pueden", "hacer", "hecho", "sido", "eran", "fueron", "será", "tiene", "tienen",
    )

    private val englishStopwords = setOf(
        "the", "and", "that", "with", "from", "this", "have", "they", "were", "their",
        "would", "there", "which", "about", "could", "should", "into", "your", "what",
        "when", "where", "been", "said", "she", "his", "her", "you", "not", "are", "was",
        "for", "but", "had", "has", "will", "just", "than", "then", "them", "these",
        "those", "through", "before", "after", "while", "because", "between", "under",
        "over", "again", "still", "never", "always", "something", "nothing", "everything",
        "without", "within", "though", "although", "however", "around", "against",
    )

    /**
     * Inicializa MlKitContext bajo demanda fuera del arranque en frío (reemplaza a MlKitInitProvider).
     */
    fun ensureMlKitContext(context: Context? = null) {
        if (mlKitContextInitialized) return
        val ctx = (context ?: appContext ?: LumenApplication.appContext)?.applicationContext ?: return
        appContext = ctx
        synchronized(mlKitInitLock) {
            if (mlKitContextInitialized) return
            runCatching { MlKitContext.initializeIfNeeded(ctx) }
            mlKitContextInitialized = true
        }
    }

    /**
     * Inicializa preferencias, caché en disco y consulta estado de ML Kit y Gemini Nano (NPU).
     */
    fun ensureInitialized(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            loadPrefsLocked(ctx)
            initialized = true
        }
        scope.launch {
            loadDiskCache(ctx)
            ensureMlKitContext(ctx)
            // Limpiar posibles archivos antiguos de versiones previas
            runCatching { File(ctx.filesDir, "litert_models").deleteRecursively() }
            refreshModelStatus()
            GeminiNanoTranslator.checkAvailability()
        }
    }

    private fun getOrCreateTranslator(source: SourceLanguage): Translator {
        ensureMlKitContext()
        return translators.getOrPut(source) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(source.mlKitCode)
                .setTargetLanguage(TranslateLanguage.SPANISH)
                .build()
            Translation.getClient(options)
        }
    }

    private fun getOrCreateTextRecognizer(): TextRecognizer {
        textRecognizer?.let { return it }
        synchronized(this) {
            textRecognizer?.let { return it }
            ensureMlKitContext()
            return TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also {
                textRecognizer = it
            }
        }
    }

    // -------------------------------------------------------------------------
    // Preferencias persistentes
    // -------------------------------------------------------------------------

    fun setEngineMode(context: Context, mode: TranslationEngineMode) {
        ensureInitialized(context)
        _prefs.update { it.copy(engineMode = mode) }
        persistPrefs(context.applicationContext)
        if (mode == TranslationEngineMode.NPU_GEMINI_NANO) {
            GeminiNanoTranslator.clearNotice()
            scope.launch { GeminiNanoTranslator.checkAvailability() }
        }
    }

    fun setFallbackToMlKit(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        _prefs.update { it.copy(fallbackToMlKit = enabled) }
        persistPrefs(context.applicationContext)
    }

    fun setTranslatedParagraphLimit(context: Context, limit: Int) {
        ensureInitialized(context)
        val clamped = limit.coerceIn(0, MAX_PARAGRAPH_LIMIT)
        if (_prefs.value.translatedParagraphLimit == clamped) return
        _prefs.update { it.copy(translatedParagraphLimit = clamped) }
        persistPrefs(context.applicationContext)
    }

    fun setBookTranslationEnabled(context: Context, bookId: String, enabled: Boolean) {
        ensureInitialized(context)
        _prefs.update { cur ->
            val updated = if (enabled) cur.enabledBookIds + bookId else cur.enabledBookIds - bookId
            cur.copy(enabledBookIds = updated)
        }
        persistPrefs(context.applicationContext)
    }

    fun setDisplayMode(context: Context, mode: TranslationDisplayMode) {
        ensureInitialized(context)
        _prefs.update { it.copy(displayMode = mode) }
        persistPrefs(context.applicationContext)
    }

    fun setWifiOnlyDownload(context: Context, wifiOnly: Boolean) {
        ensureInitialized(context)
        _prefs.update { it.copy(wifiOnlyDownload = wifiOnly) }
        persistPrefs(context.applicationContext)
    }

    fun setSkipAlreadySpanish(context: Context, skip: Boolean) {
        ensureInitialized(context)
        _prefs.update { it.copy(skipAlreadySpanish = skip) }
        persistPrefs(context.applicationContext)
    }

    fun setSourceLanguage(context: Context, source: SourceLanguage) {
        ensureInitialized(context)
        val changed = _prefs.value.sourceLanguage != source
        _prefs.update { it.copy(sourceLanguage = source) }
        persistPrefs(context.applicationContext)
        if (changed) {
            scope.launch { refreshModelStatus(source) }
        }
    }

    fun isActiveEngineReadyNow(
        prefs: TranslationPrefs = _prefs.value,
        mlKitStatus: TranslationModelStatus = _modelStatus.value,
        nanoState: GeminiNanoState = GeminiNanoTranslator.state.value,
    ): Boolean = when (prefs.engineMode) {
        TranslationEngineMode.FAST_MLKIT -> mlKitStatus is TranslationModelStatus.Ready
        TranslationEngineMode.NPU_GEMINI_NANO -> nanoState is GeminiNanoState.Available
    }

    suspend fun checkActiveEngineReady(context: Context): Boolean {
        ensureInitialized(context)
        val cur = _prefs.value
        return when (cur.engineMode) {
            TranslationEngineMode.FAST_MLKIT -> {
                refreshModelStatus(cur.sourceLanguage) is TranslationModelStatus.Ready
            }
            TranslationEngineMode.NPU_GEMINI_NANO -> {
                GeminiNanoTranslator.checkAvailability() is GeminiNanoState.Available
            }
        }
    }

    // -------------------------------------------------------------------------
    // Gestión del modelo rápido ML Kit (~30 MB)
    // -------------------------------------------------------------------------

    suspend fun refreshModelStatus(source: SourceLanguage = _prefs.value.sourceLanguage): TranslationModelStatus {
        return withContext(Dispatchers.IO) {
            runCatching {
                ensureMlKitContext()
                val manager = RemoteModelManager.getInstance()
                val esModel = TranslateRemoteModel.Builder(TranslateLanguage.SPANISH).build()
                val esReady = manager.isModelDownloaded(esModel).await()
                val ready = if (source == SourceLanguage.ENGLISH) {
                    esReady
                } else {
                    val srcModel = TranslateRemoteModel.Builder(source.mlKitCode).build()
                    esReady && manager.isModelDownloaded(srcModel).await()
                }
                val status = if (ready) TranslationModelStatus.Ready else TranslationModelStatus.NotDownloaded
                if (_prefs.value.sourceLanguage == source && _modelStatus.value !is TranslationModelStatus.Downloading) {
                    _modelStatus.value = status
                }
                status
            }.getOrElse {
                val fallback = TranslationModelStatus.NotDownloaded
                if (_prefs.value.sourceLanguage == source && _modelStatus.value !is TranslationModelStatus.Downloading) {
                    _modelStatus.value = fallback
                }
                fallback
            }
        }
    }

    suspend fun ensureModelDownloaded(
        source: SourceLanguage = _prefs.value.sourceLanguage,
        wifiOnly: Boolean = _prefs.value.wifiOnlyDownload,
    ): Result<Unit> = downloadMutex.withLock {
        withContext(Dispatchers.IO) {
            if (_prefs.value.sourceLanguage == source) {
                _modelStatus.value = TranslationModelStatus.Downloading
            }
            try {
                val translator = getOrCreateTranslator(source)
                val conditionsBuilder = DownloadConditions.Builder()
                if (wifiOnly) {
                    conditionsBuilder.requireWifi()
                }
                translator.downloadModelIfNeeded(conditionsBuilder.build()).await()
                if (_prefs.value.sourceLanguage == source) {
                    _modelStatus.value = TranslationModelStatus.Ready
                }
                Result.success(Unit)
            } catch (e: Exception) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Error desconocido"
                val friendly = when {
                    raw.contains("network", ignoreCase = true) ||
                        raw.contains("wifi", ignoreCase = true) ||
                        raw.contains("internet", ignoreCase = true) ->
                        "No se pudo descargar el modelo. Verifica tu conexión${if (wifiOnly) " Wi-Fi" else ""}."
                    else -> "Error al descargar el modelo: $raw"
                }
                if (_prefs.value.sourceLanguage == source) {
                    _modelStatus.value = TranslationModelStatus.Error(friendly)
                }
                Result.failure(IllegalStateException(friendly, e))
            }
        }
    }

    suspend fun deleteDownloadedModel(source: SourceLanguage = _prefs.value.sourceLanguage): Result<Unit> =
        downloadMutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    ensureMlKitContext()
                    val manager = RemoteModelManager.getInstance()
                    if (source != SourceLanguage.ENGLISH) {
                        val srcModel = TranslateRemoteModel.Builder(source.mlKitCode).build()
                        runCatching { manager.deleteDownloadedModel(srcModel).await() }
                    }
                    val esModel = TranslateRemoteModel.Builder(TranslateLanguage.SPANISH).build()
                    runCatching { manager.deleteDownloadedModel(esModel).await() }
                    translators.remove(source)?.close()
                    if (_prefs.value.sourceLanguage == source) {
                        _modelStatus.value = TranslationModelStatus.NotDownloaded
                    }
                }
            }
        }

    fun clearTranslationCache(context: Context) {
        ensureInitialized(context)
        memoryCache.evictAll()
        pageOcrCache.evictAll()
        synchronized(diskLock) {
            diskCacheMap.clear()
            _cachedEntriesCount.value = 0
        }
        scope.launch {
            runCatching {
                cacheFile(context.applicationContext).delete()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Traducción contextual de texto (preservando saltos de línea y párrafos)
    // -------------------------------------------------------------------------

    fun getCachedTranslation(
        text: String,
        source: SourceLanguage = _prefs.value.sourceLanguage,
        engineTag: String = _prefs.value.engineCacheTag(),
    ): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return text
        if (!hasTranslatableLetters(trimmed)) return text
        if (_prefs.value.skipAlreadySpanish && source == SourceLanguage.ENGLISH && looksAlreadySpanish(trimmed)) {
            return text
        }
        return memoryCache.get(cacheKey(engineTag, source, trimmed))
    }

    suspend fun translate(
        text: String,
        source: SourceLanguage = _prefs.value.sourceLanguage,
        contextParagraphs: List<String> = emptyList(),
    ): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return text
        if (!hasTranslatableLetters(trimmed)) return text
        val snapshot = _prefs.value
        if (snapshot.skipAlreadySpanish && source == SourceLanguage.ENGLISH && looksAlreadySpanish(trimmed)) {
            return text
        }

        val engineTag = snapshot.engineCacheTag()
        val key = cacheKey(engineTag, source, trimmed)
        memoryCache.get(key)?.let { return it }

        synchronized(diskLock) {
            diskCacheMap[key]
        }?.let { hit ->
            memoryCache.put(key, hit)
            return hit
        }

        val existing = inFlightTranslations[key]
        if (existing != null) {
            return runCatching { existing.await() }.getOrDefault(text)
        }

        val deferred = scope.async {
            try {
                val (resultText, shouldCacheUnderPrimary) = when (snapshot.engineMode) {
                    TranslationEngineMode.FAST_MLKIT -> {
                        val ml = translateWithMlKit(trimmed, source)
                        (ml ?: text) to (ml != null)
                    }

                    TranslationEngineMode.NPU_GEMINI_NANO -> {
                        val nanoRes = translatePreservingStructureNano(
                            text = trimmed,
                            source = source,
                            contextParagraphs = contextParagraphs,
                            allowMlKitFallbackPerLine = snapshot.fallbackToMlKit,
                        )
                        if (nanoRes != null) {
                            nanoRes.text to nanoRes.allFromNano
                        } else if (snapshot.fallbackToMlKit) {
                            val fb = translateWithMlKit(trimmed, source)
                            (fb ?: text) to false
                        } else {
                            text to false
                        }
                    }
                }

                if (shouldCacheUnderPrimary && resultText.isNotBlank()) {
                    putInCaches(key, resultText)
                }
                resultText
            } catch (_: Exception) {
                text
            } finally {
                inFlightTranslations.remove(key)
            }
        }

        val raced = inFlightTranslations.putIfAbsent(key, deferred)
        return if (raced != null) {
            deferred.cancel()
            runCatching { raced.await() }.getOrDefault(text)
        } else {
            runCatching { deferred.await() }.getOrDefault(text)
        }
    }

    /**
     * Precarga cancelable en segundo plano los próximos párrafos con su contexto previo,
     * respetando el límite configurable de párrafos traducidos (predeterminado: 10).
     */
    fun prefetchParagraphsWithContext(
        items: List<Pair<String, List<String>>>,
        source: SourceLanguage = _prefs.value.sourceLanguage,
    ) {
        if (items.isEmpty()) return
        val snapshot = _prefs.value
        when (snapshot.engineMode) {
            TranslationEngineMode.FAST_MLKIT -> {
                if (_modelStatus.value !is TranslationModelStatus.Ready) return
            }
            TranslationEngineMode.NPU_GEMINI_NANO -> {
                if (GeminiNanoTranslator.state.value !is GeminiNanoState.Available) return
            }
        }
        val userLimit = snapshot.translatedParagraphLimit
        val budget = if (userLimit > 0) {
            userLimit
        } else {
            when (snapshot.engineMode) {
                TranslationEngineMode.FAST_MLKIT -> 24
                TranslationEngineMode.NPU_GEMINI_NANO -> 10
            }
        }

        val engineTag = snapshot.engineCacheTag()
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            var count = 0
            for ((rawText, ctxParas) in items) {
                if (count >= budget) break
                val trimmed = rawText.trim()
                if (trimmed.isEmpty() || !hasTranslatableLetters(trimmed)) continue
                val key = cacheKey(engineTag, source, trimmed)
                if (memoryCache.get(key) != null) continue
                translate(trimmed, source, ctxParas)
                count += countTextParagraphLines(trimmed)
            }
        }
    }

    internal fun countTextParagraphLines(text: String): Int {
        if (!text.contains('\n')) return 1
        val nonEmpty = text.split('\n').count { it.isNotBlank() }
        return nonEmpty.coerceAtLeast(1)
    }

    private fun restoreLineQuotesIfDropped(translated: String, originalClean: String): String {
        var s = translated.replace(Regex("\\s*\\n+\\s*"), " ").trim()
        if (s.isEmpty()) return s
        val origCurly = originalClean.startsWith("“") && originalClean.endsWith("”")
        val origStraight = originalClean.startsWith("\"") && originalClean.endsWith("\"")
        val origGuillemet = originalClean.startsWith("«") && originalClean.endsWith("»")
        if (origCurly || origStraight || origGuillemet) {
            val hasOpeningQuote = s.startsWith("“") || s.startsWith("\"") || s.startsWith("«") || s.startsWith("—")
            if (!hasOpeningQuote) {
                s = when {
                    origCurly -> "“$s”"
                    origGuillemet -> "«$s»"
                    else -> "\"$s\""
                }
            }
        }
        return s
    }

    private data class NanoTranslationOutcome(
        val text: String,
        val allFromNano: Boolean,
    )

    /**
     * Traduce vía Gemini Nano preservando EXACTAMENTE cada salto de línea (`\n`, `\n\n`),
     * la sangría/espacios iniciales y finales por línea, y las comillas de diálogo.
     */
    private suspend fun translatePreservingStructureNano(
        text: String,
        source: SourceLanguage,
        contextParagraphs: List<String>,
        allowMlKitFallbackPerLine: Boolean,
    ): NanoTranslationOutcome? {
        if (text.contains('\n')) {
            val lines = text.split('\n')
            val outLines = ArrayList<String>(lines.size)
            var allNano = true
            var rollingCtx = contextParagraphs

            for (rawLine in lines) {
                val leadWs = rawLine.takeWhile { it.isWhitespace() }
                val trailWs = if (leadWs.length >= rawLine.length) "" else rawLine.takeLastWhile { it.isWhitespace() }
                val cleanLine = rawLine.trim()
                if (cleanLine.isEmpty() || !hasTranslatableLetters(cleanLine)) {
                    outLines.add(rawLine)
                    continue
                }
                val lineOutcome = translateChunkedParagraphNano(cleanLine, source, rollingCtx, allowMlKitFallbackPerLine)
                    ?: return null
                val preserved = restoreLineQuotesIfDropped(lineOutcome.text, cleanLine)
                outLines.add(leadWs + preserved + trailWs)
                if (!lineOutcome.allFromNano) allNano = false
                rollingCtx = listOf(cleanLine)
            }
            return NanoTranslationOutcome(outLines.joinToString("\n"), allNano)
        }
        val single = translateChunkedParagraphNano(text, source, contextParagraphs, allowMlKitFallbackPerLine) ?: return null
        return single.copy(text = restoreLineQuotesIfDropped(single.text, text))
    }

    private suspend fun translateChunkedParagraphNano(
        paragraph: String,
        source: SourceLanguage,
        contextParagraphs: List<String>,
        allowMlKitFallbackPerChunk: Boolean,
    ): NanoTranslationOutcome? {
        if (paragraph.length <= MAX_NANO_CHUNK_CHARS) {
            val nano = GeminiNanoTranslator.translateWithContext(paragraph, source, contextParagraphs).getOrNull()
            if (!nano.isNullOrBlank()) return NanoTranslationOutcome(nano, true)
            if (allowMlKitFallbackPerChunk) {
                val fb = translateWithMlKit(paragraph, source)
                if (!fb.isNullOrBlank()) return NanoTranslationOutcome(fb, false)
            }
            return null
        }

        val chunks = splitIntoSentenceChunks(paragraph, MAX_NANO_CHUNK_CHARS)
        val translatedChunks = ArrayList<String>(chunks.size)
        var allNano = true
        var rollingCtx = contextParagraphs

        for (chunk in chunks) {
            val nano = GeminiNanoTranslator.translateWithContext(chunk, source, rollingCtx).getOrNull()
            if (!nano.isNullOrBlank()) {
                translatedChunks.add(nano)
            } else if (allowMlKitFallbackPerChunk) {
                val fb = translateWithMlKit(chunk, source) ?: return null
                translatedChunks.add(fb)
                allNano = false
            } else {
                return null
            }
            rollingCtx = listOf(chunk)
        }
        return NanoTranslationOutcome(translatedChunks.joinToString(" "), allNano)
    }

    private suspend fun translateWithMlKit(
        trimmed: String,
        source: SourceLanguage,
    ): String? {
        if (_modelStatus.value !is TranslationModelStatus.Ready) {
            val status = refreshModelStatus(source)
            if (status !is TranslationModelStatus.Ready) return null
        }
        return runCatching {
            translatePreservingStructureMlKit(trimmed, source).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private suspend fun translatePreservingStructureMlKit(
        text: String,
        source: SourceLanguage,
    ): String {
        val translator = getOrCreateTranslator(source)
        if (text.contains('\n')) {
            val lines = text.split('\n')
            val translatedLines = lines.map { rawLine ->
                val leadWs = rawLine.takeWhile { it.isWhitespace() }
                val trailWs = if (leadWs.length >= rawLine.length) "" else rawLine.takeLastWhile { it.isWhitespace() }
                val clean = rawLine.trim()
                if (clean.isEmpty() || !hasTranslatableLetters(clean)) {
                    rawLine
                } else {
                    val out = translateChunkedParagraphMlKit(translator, clean)
                    leadWs + restoreLineQuotesIfDropped(out, clean) + trailWs
                }
            }
            return translatedLines.joinToString("\n")
        }
        val out = translateChunkedParagraphMlKit(translator, text)
        return restoreLineQuotesIfDropped(out, text)
    }

    private suspend fun translateChunkedParagraphMlKit(
        translator: Translator,
        paragraph: String,
    ): String {
        if (paragraph.length <= MAX_MLKIT_CHUNK_CHARS) {
            return translateSemaphore.withPermit {
                translator.translate(paragraph).await()
            }
        }
        val chunks = splitIntoSentenceChunks(paragraph, MAX_MLKIT_CHUNK_CHARS)
        val translatedChunks = coroutineScope {
            chunks.map { chunk ->
                async(Dispatchers.Default) {
                    translateSemaphore.withPermit {
                        translator.translate(chunk).await()
                    }
                }
            }.awaitAll()
        }
        return translatedChunks.joinToString(" ")
    }

    private fun splitIntoSentenceChunks(text: String, maxChars: Int): List<String> {
        val sentences = sentenceBoundaryRegex.split(text).filter { it.isNotBlank() }
        if (sentences.size <= 1) {
            return splitByWordLimit(text, maxChars)
        }
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (sentence in sentences) {
            if (sentence.length > maxChars) {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current.clear()
                }
                chunks.addAll(splitByWordLimit(sentence, maxChars))
            } else if (current.isNotEmpty() && current.length + 1 + sentence.length > maxChars) {
                chunks.add(current.toString().trim())
                current.clear()
                current.append(sentence)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    private fun splitByWordLimit(text: String, maxChars: Int): List<String> {
        val words = text.split(multiSpaceRegex)
        val result = mutableListOf<String>()
        val current = StringBuilder()
        for (w in words) {
            if (current.isNotEmpty() && current.length + 1 + w.length > maxChars) {
                result.add(current.toString())
                current.clear()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(w)
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    // -------------------------------------------------------------------------
    // OCR + Traducción para PDFs y páginas basadas en imagen
    // -------------------------------------------------------------------------

    fun getCachedPageOcrTranslation(
        documentKey: String,
        pageIndex: Int,
        source: SourceLanguage = _prefs.value.sourceLanguage,
        engineTag: String = _prefs.value.engineCacheTag(),
        paragraphLimit: Int = _prefs.value.translatedParagraphLimit,
    ): PageOcrTranslationResult? = pageOcrCache.get(pageOcrKey(documentKey, pageIndex, source, engineTag, paragraphLimit))

    suspend fun ocrAndTranslatePage(
        documentKey: String,
        pageIndex: Int,
        bitmaps: List<Bitmap>,
        source: SourceLanguage = _prefs.value.sourceLanguage,
        forceRefresh: Boolean = false,
    ): PageOcrTranslationResult {
        val snapshot = _prefs.value
        val engineTag = snapshot.engineCacheTag()
        val paragraphLimit = snapshot.translatedParagraphLimit
        val cacheKey = pageOcrKey(documentKey, pageIndex, source, engineTag, paragraphLimit)
        if (!forceRefresh) {
            pageOcrCache.get(cacheKey)?.let { return it }
        }

        val existing = if (!forceRefresh) inFlightOcrPages[cacheKey] else null
        if (existing != null) {
            return runCatching { existing.await() }.getOrElse {
                PageOcrTranslationResult(pageIndex, source, engineTag, emptyList(), "Error al procesar la página.")
            }
        }

        val deferred = scope.async {
            try {
                if (bitmaps.isEmpty()) {
                    return@async PageOcrTranslationResult(
                        pageIndex = pageIndex,
                        sourceLanguage = source,
                        engineTag = engineTag,
                        paragraphs = emptyList(),
                        errorMessage = "No se pudo renderizar la página para leer su texto.",
                    )
                }

                val ctx = appContext
                val ready = if (ctx != null) checkActiveEngineReady(ctx) else false
                if (!ready) {
                    val hint = when (snapshot.engineMode) {
                        TranslationEngineMode.FAST_MLKIT ->
                            "Descarga primero el paquete rápido ML Kit (${source.shortCode} → ES)."
                        TranslationEngineMode.NPU_GEMINI_NANO ->
                            "Gemini Nano NPU no está listo todavía. Actívalo o cambia a ML Kit en Traducción."
                    }
                    return@async PageOcrTranslationResult(
                        pageIndex = pageIndex,
                        sourceLanguage = source,
                        engineTag = engineTag,
                        paragraphs = emptyList(),
                        errorMessage = hint,
                    )
                }

                val extractedBlocks = extractOrderedParagraphsFromBitmaps(bitmaps)
                if (extractedBlocks.isEmpty()) {
                    val emptyRes = PageOcrTranslationResult(
                        pageIndex = pageIndex,
                        sourceLanguage = source,
                        engineTag = engineTag,
                        paragraphs = emptyList(),
                        errorMessage = null,
                        totalExtractedParagraphs = 0,
                        appliedParagraphLimit = paragraphLimit,
                    )
                    pageOcrCache.put(cacheKey, emptyRes)
                    return@async emptyRes
                }

                val limitedBlocks = if (paragraphLimit > 0 && extractedBlocks.size > paragraphLimit) {
                    extractedBlocks.take(paragraphLimit)
                } else {
                    extractedBlocks
                }

                val translated = if (snapshot.engineMode == TranslationEngineMode.FAST_MLKIT) {
                    coroutineScope {
                        limitedBlocks.map { original ->
                            async(Dispatchers.Default) {
                                val es = translate(original, source, emptyList())
                                TranslatedParagraph(original = original, translated = es)
                            }
                        }.awaitAll()
                    }
                } else {
                    limitedBlocks.mapIndexed { idx, original ->
                        val prevContext = if (idx > 0) listOf(limitedBlocks[idx - 1]) else emptyList()
                        val es = translate(original, source, prevContext)
                        TranslatedParagraph(original = original, translated = es)
                    }
                }

                val result = PageOcrTranslationResult(
                    pageIndex = pageIndex,
                    sourceLanguage = source,
                    engineTag = engineTag,
                    paragraphs = translated,
                    errorMessage = null,
                    totalExtractedParagraphs = extractedBlocks.size,
                    appliedParagraphLimit = paragraphLimit,
                )
                pageOcrCache.put(cacheKey, result)
                result
            } catch (e: Exception) {
                PageOcrTranslationResult(
                    pageIndex = pageIndex,
                    sourceLanguage = source,
                    engineTag = engineTag,
                    paragraphs = emptyList(),
                    errorMessage = e.localizedMessage ?: "No se pudo traducir la página.",
                )
            } finally {
                inFlightOcrPages.remove(cacheKey)
            }
        }

        val raced = inFlightOcrPages.putIfAbsent(cacheKey, deferred)
        return if (raced != null) {
            deferred.cancel()
            runCatching { raced.await() }.getOrElse {
                PageOcrTranslationResult(pageIndex, source, engineTag, emptyList(), "Error al traducir la página.")
            }
        } else {
            runCatching { deferred.await() }.getOrElse {
                PageOcrTranslationResult(pageIndex, source, engineTag, emptyList(), "Error al traducir la página.")
            }
        }
    }

    fun prefetchOcrPage(
        documentKey: String,
        pageIndex: Int,
        source: SourceLanguage = _prefs.value.sourceLanguage,
        loadBitmaps: suspend () -> List<Bitmap>,
    ) {
        if (pageIndex < 0) return
        val snapshot = _prefs.value
        if (snapshot.engineMode == TranslationEngineMode.NPU_GEMINI_NANO) return
        val engineTag = snapshot.engineCacheTag()
        if (!isActiveEngineReadyNow(snapshot)) return
        val key = pageOcrKey(documentKey, pageIndex, source, engineTag, snapshot.translatedParagraphLimit)
        if (pageOcrCache.get(key) != null || inFlightOcrPages.containsKey(key)) return
        scope.launch {
            runCatching {
                val bmps = loadBitmaps()
                if (bmps.isNotEmpty()) {
                    ocrAndTranslatePage(documentKey, pageIndex, bmps, source)
                }
            }
        }
    }

    private data class PositionedBlock(
        val text: String,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val avgLineHeight: Float,
    ) {
        val width: Float get() = (right - left).coerceAtLeast(1f)
        val centerX: Float get() = (left + right) * 0.5f
    }

    private suspend fun extractOrderedParagraphsFromBitmaps(bitmaps: List<Bitmap>): List<String> {
        val recognizer = getOrCreateTextRecognizer()
        val allBlocks = mutableListOf<PositionedBlock>()
        var yOffset = 0f
        var pageWidth = 1000f

        for (rawBmp in bitmaps) {
            if (rawBmp.isRecycled) continue
            val origW = rawBmp.width.coerceAtLeast(1)
            val origH = rawBmp.height.coerceAtLeast(1)
            pageWidth = max(pageWidth, origW.toFloat())

            val maxDim = max(origW, origH)
            val scale = if (maxDim > MAX_OCR_BITMAP_DIM) {
                MAX_OCR_BITMAP_DIM.toFloat() / maxDim.toFloat()
            } else 1f

            var tempScaled: Bitmap? = null
            val targetBmp = if (scale < 0.98f) {
                val sw = (origW * scale).roundToInt().coerceAtLeast(1)
                val sh = (origH * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rawBmp, sw, sh, true).also { tempScaled = it }
            } else {
                rawBmp
            }

            val visionText: Text? = try {
                ocrSemaphore.withPermit {
                    recognizer.process(InputImage.fromBitmap(targetBmp, 0)).await()
                }
            } catch (_: Exception) {
                null
            } finally {
                tempScaled?.recycle()
            }

            if (visionText != null) {
                val invScale = 1f / scale
                for (tb in visionText.textBlocks) {
                    val cleaned = reconstructBlockParagraph(tb)
                    if (cleaned.isBlank() || !hasTranslatableLetters(cleaned)) continue
                    val box: Rect = tb.boundingBox ?: Rect(0, 0, origW, 24)
                    val lineHeights = tb.lines.mapNotNull { it.boundingBox?.height()?.toFloat() }
                    val avgLineH = if (lineHeights.isNotEmpty()) {
                        (lineHeights.average().toFloat() * invScale).coerceAtLeast(12f)
                    } else 24f

                    allBlocks.add(
                        PositionedBlock(
                            text = cleaned,
                            left = box.left * invScale,
                            top = yOffset + box.top * invScale,
                            right = box.right * invScale,
                            bottom = yOffset + box.bottom * invScale,
                            avgLineHeight = avgLineH,
                        )
                    )
                }
            }
            yOffset += origH.toFloat()
        }

        if (allBlocks.isEmpty()) return emptyList()
        val ordered = sortBlocksInReadingOrder(allBlocks, pageWidth)
        return mergeContinuationBlocks(ordered)
    }

    private fun reconstructBlockParagraph(block: Text.TextBlock): String {
        val lines = block.lines
        if (lines.isEmpty()) {
            return block.text.replace('\n', ' ').replace(multiSpaceRegex, " ").trim()
        }
        val sb = StringBuilder()
        for (line in lines) {
            val part = line.text.trim()
            if (part.isEmpty()) continue
            if (sb.isEmpty()) {
                sb.append(part)
            } else {
                val lastChar = sb[sb.length - 1]
                val prevIsHyphen = (lastChar == '-' || lastChar == '\u2010') &&
                    sb.length >= 2 && sb[sb.length - 2].isLetter()
                if (prevIsHyphen && part.first().isLowerCase()) {
                    sb.deleteCharAt(sb.length - 1)
                    sb.append(part)
                } else {
                    sb.append(' ')
                    sb.append(part)
                }
            }
        }
        return sb.toString().replace(multiSpaceRegex, " ").trim()
    }

    private fun sortBlocksInReadingOrder(
        blocks: List<PositionedBlock>,
        pageWidth: Float,
    ): List<PositionedBlock> {
        if (blocks.size <= 1) return blocks
        val midX = pageWidth * 0.5f
        val leftCol = blocks.filter { it.width < pageWidth * 0.52f && it.right <= midX + pageWidth * 0.06f }
        val rightCol = blocks.filter { it.width < pageWidth * 0.52f && it.left >= midX - pageWidth * 0.06f }

        val hasTwoColumns = leftCol.size >= 2 && rightCol.size >= 2 && run {
            val leftMinY = leftCol.minOf { it.top }
            val leftMaxY = leftCol.maxOf { it.bottom }
            val rightMinY = rightCol.minOf { it.top }
            val rightMaxY = rightCol.maxOf { it.bottom }
            val overlap = min(leftMaxY, rightMaxY) - max(leftMinY, rightMinY)
            overlap > 60f
        }

        if (!hasTwoColumns) {
            return blocks.sortedWith(
                Comparator { a, b ->
                    val rowTol = min(a.avgLineHeight, b.avgLineHeight) * 0.55f
                    if (abs(a.top - b.top) <= rowTol) a.left.compareTo(b.left)
                    else a.top.compareTo(b.top)
                }
            )
        }

        val colTop = min(leftCol.minOf { it.top }, rightCol.minOf { it.top })
        val colBottom = max(leftCol.maxOf { it.bottom }, rightCol.maxOf { it.bottom })
        val headers = mutableListOf<PositionedBlock>()
        val left = mutableListOf<PositionedBlock>()
        val right = mutableListOf<PositionedBlock>()
        val footers = mutableListOf<PositionedBlock>()

        for (b in blocks) {
            val isNarrow = b.width < pageWidth * 0.54f
            when {
                !isNarrow && b.bottom <= colTop + b.avgLineHeight -> headers.add(b)
                !isNarrow && b.top >= colBottom - b.avgLineHeight -> footers.add(b)
                b.centerX < midX -> left.add(b)
                else -> right.add(b)
            }
        }
        val byY = compareBy<PositionedBlock>({ it.top }, { it.left })
        return headers.sortedWith(byY) +
            left.sortedWith(byY) +
            right.sortedWith(byY) +
            footers.sortedWith(byY)
    }

    private fun mergeContinuationBlocks(blocks: List<PositionedBlock>): List<String> {
        if (blocks.isEmpty()) return emptyList()
        val merged = mutableListOf<String>()
        var curText = StringBuilder(blocks[0].text)
        var prev = blocks[0]

        for (i in 1 until blocks.size) {
            val next = blocks[i]
            val gap = next.top - prev.bottom
            val alignedX = abs(next.left - prev.left) <= prev.avgLineHeight * 2.2f
            val smallGap = gap >= -prev.avgLineHeight * 0.5f && gap <= prev.avgLineHeight * 0.85f
            val prevLast = curText.lastOrNull()
            val prevEndsSentence = prevLast == '.' || prevLast == '!' || prevLast == '?' ||
                prevLast == ':' || prevLast == '"' || prevLast == '”' || prevLast == '»'
            val nextStartsLower = next.text.firstOrNull()?.isLowerCase() == true

            if (alignedX && smallGap && !prevEndsSentence && nextStartsLower) {
                val endsHyphen = (prevLast == '-' || prevLast == '\u2010') &&
                    curText.length >= 2 && curText[curText.length - 2].isLetter()
                if (endsHyphen) {
                    curText.deleteCharAt(curText.length - 1)
                    curText.append(next.text)
                } else {
                    curText.append(' ')
                    curText.append(next.text)
                }
            } else {
                merged.add(curText.toString())
                curText = StringBuilder(next.text)
            }
            prev = next
        }
        merged.add(curText.toString())
        return merged
    }

    // -------------------------------------------------------------------------
    // Heurísticas de detección y utilidades de caché
    // -------------------------------------------------------------------------

    private fun hasTranslatableLetters(text: String): Boolean = text.any { it.isLetter() }

    internal fun looksAlreadySpanish(text: String): Boolean {
        if (text.length < 4) return false
        val hasOpeningPunct = text.contains('¿') || text.contains('¡')
        val hasSpanishChars = hasOpeningPunct ||
            text.any { it == 'ñ' || it == 'Ñ' || it == 'á' || it == 'é' || it == 'í' || it == 'ó' || it == 'ú' || it == 'ü' }

        var esHits = 0
        var enHits = 0
        var wordCount = 0
        for (match in wordRegex.findAll(text)) {
            val w = match.value.lowercase(Locale.ROOT)
            wordCount++
            if (w in spanishStopwords) esHits++
            if (w in englishStopwords) enHits++
            if (wordCount >= 40) break
        }

        if (wordCount == 0) return false
        if (hasOpeningPunct && enHits == 0) return true
        if (hasSpanishChars && esHits >= 2 && enHits == 0) return true
        if (esHits >= 4 && enHits == 0) return true
        if (wordCount >= 10 && esHits >= 5 && esHits >= enHits * 3) return true
        return false
    }

    private fun cacheKey(engineTag: String, source: SourceLanguage, normalizedText: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(normalizedText.toByteArray(Charsets.UTF_8))
        val hex = buildString(digest.size * 2) {
            for (b in digest) {
                val v = b.toInt() and 0xFF
                append("0123456789abcdef"[v ushr 4])
                append("0123456789abcdef"[v and 0x0F])
            }
        }
        return "${engineTag}_${source.mlKitCode}_es_$hex"
    }

    private fun pageOcrKey(
        docKey: String,
        pageIndex: Int,
        source: SourceLanguage,
        engineTag: String,
        paragraphLimit: Int,
    ): String = "$docKey::$pageIndex::${source.mlKitCode}::$engineTag::lim$paragraphLimit"

    private fun putInCaches(key: String, translated: String) {
        memoryCache.put(key, translated)
        synchronized(diskLock) {
            diskCacheMap[key] = translated
            _cachedEntriesCount.value = diskCacheMap.size
        }
        scheduleDiskFlush()
    }

    private fun scheduleDiskFlush() {
        val ctx = appContext ?: return
        flushJob?.cancel()
        flushJob = scope.launch {
            delay(2_000)
            saveDiskCache(ctx)
        }
    }

    private fun prefsFile(context: Context): File = File(context.filesDir, PREFS_FILE)

    private fun cacheFile(context: Context): File {
        val dir = File(context.filesDir, CACHE_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "cache_es.json")
    }

    private fun loadPrefsLocked(context: Context) {
        val file = prefsFile(context)
        if (!file.exists()) return
        runCatching {
            val obj = JSONObject(file.readText())
            val enabledSet = mutableSetOf<String>()
            val arr = obj.optJSONArray("enabledBookIds")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { enabledSet.add(it) }
                }
            }
            val savedLimit = obj.optInt("translatedParagraphLimit", DEFAULT_PARAGRAPH_LIMIT)
                .coerceIn(0, MAX_PARAGRAPH_LIMIT)
            _prefs.value = TranslationPrefs(
                engineMode = TranslationEngineMode.fromWire(obj.optString("engineMode")),
                sourceLanguage = SourceLanguage.fromCode(obj.optString("sourceLanguage")),
                displayMode = TranslationDisplayMode.fromWire(obj.optString("displayMode")),
                wifiOnlyDownload = obj.optBoolean("wifiOnlyDownload", false),
                skipAlreadySpanish = obj.optBoolean("skipAlreadySpanish", true),
                fallbackToMlKit = obj.optBoolean("fallbackToMlKit", true),
                translatedParagraphLimit = savedLimit,
                enabledBookIds = enabledSet,
            )
        }
    }

    private fun persistPrefs(context: Context) {
        val snapshot = _prefs.value
        scope.launch {
            synchronized(prefsLock) {
                runCatching {
                    val obj = JSONObject().apply {
                        put("engineMode", snapshot.engineMode.wire)
                        put("sourceLanguage", snapshot.sourceLanguage.mlKitCode)
                        put("displayMode", snapshot.displayMode.wire)
                        put("wifiOnlyDownload", snapshot.wifiOnlyDownload)
                        put("skipAlreadySpanish", snapshot.skipAlreadySpanish)
                        put("fallbackToMlKit", snapshot.fallbackToMlKit)
                        put("translatedParagraphLimit", snapshot.translatedParagraphLimit)
                        put("enabledBookIds", JSONArray(snapshot.enabledBookIds.toList()))
                    }
                    val target = prefsFile(context)
                    val tmp = File(target.parentFile, "$PREFS_FILE.tmp")
                    tmp.writeText(obj.toString())
                    if (!tmp.renameTo(target)) {
                        target.writeText(obj.toString())
                        tmp.delete()
                    }
                }
            }
        }
    }

    private fun loadDiskCache(context: Context) {
        val file = cacheFile(context)
        if (!file.exists()) return
        runCatching {
            val obj = JSONObject(file.readText())
            val keys = obj.keys()
            synchronized(diskLock) {
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (v.isNotEmpty()) {
                        diskCacheMap[k] = v
                        memoryCache.put(k, v)
                    }
                }
                _cachedEntriesCount.value = diskCacheMap.size
            }
        }
    }

    private fun saveDiskCache(context: Context) {
        val snapshot: Map<String, String> = synchronized(diskLock) {
            LinkedHashMap(diskCacheMap)
        }
        runCatching {
            val obj = JSONObject()
            for ((k, v) in snapshot) {
                obj.put(k, v)
            }
            val target = cacheFile(context)
            val tmp = File(target.parentFile, "cache_es.json.tmp")
            tmp.writeText(obj.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(obj.toString())
                tmp.delete()
            }
        }
    }
}
