package app.lumen.epubreader.translation

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

sealed class GeminiNanoState {
    data object Unknown : GeminiNanoState()
    data object Checking : GeminiNanoState()
    data class Unavailable(val reasonEs: String) : GeminiNanoState()
    data object Downloadable : GeminiNanoState()
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : GeminiNanoState()
    data class Available(val modelName: String) : GeminiNanoState()
}

/**
 * Traductor contextual acelerado por NPU mediante Gemini Nano (Android AICore / ML Kit GenAI Prompt API).
 *
 * - 0 MB de descarga dentro de la app (el modelo lo gestiona Android AICore en el sistema).
 * - Envía un breve fragmento del párrafo anterior como contexto neutro para mantener género,
 *   pronombres y tono literario, validando la longitud de salida para evitar ecos o fusión de párrafos.
 * - Ante falsos positivos de política ([GenAiException.ErrorCode.REQUEST_PROCESSING_ERROR] / ErrorCode 4)
 *   provocados por el contexto previo, reintenta automáticamente con un prompt mínimo sin contexto
 *   antes de delegar ese párrafo concreto al respaldo ML Kit.
 */
object GeminiNanoTranslator {

    private val callMutex = Mutex()
    private val policyFallbackCounter = AtomicInteger(0)

    @Volatile
    private var client: GenerativeModel? = null

    @Volatile
    private var supportsSystemPrompt: Boolean? = null

    private val _state = MutableStateFlow<GeminiNanoState>(GeminiNanoState.Unknown)
    val state: StateFlow<GeminiNanoState> = _state.asStateFlow()

    private val _lastNotice = MutableStateFlow<String?>(null)
    val lastNotice: StateFlow<String?> = _lastNotice.asStateFlow()

    private fun getOrCreateClient(): GenerativeModel {
        client?.let { return it }
        return synchronized(this) {
            client ?: run {
                TranslationManager.ensureMlKitContext()
                Generation.getClient().also { client = it }
            }
        }
    }

    private suspend fun resolveSystemPromptSupport(model: GenerativeModel): Boolean {
        supportsSystemPrompt?.let { return it }
        val supported = runCatching {
            model.getAvailableFeatures().contains(Feature.SYSTEM_PROMPT)
        }.getOrDefault(false)
        supportsSystemPrompt = supported
        return supported
    }

    suspend fun checkAvailability(): GeminiNanoState = withContext(Dispatchers.IO) {
        if (_state.value is GeminiNanoState.Downloading) return@withContext _state.value
        _state.value = GeminiNanoState.Checking
        val resolved = runCatching {
            val model = getOrCreateClient()
            when (model.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    val name = runCatching { model.getBaseModelName() }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gemini Nano"
                    resolveSystemPromptSupport(model)
                    GeminiNanoState.Available(name)
                }
                FeatureStatus.DOWNLOADABLE -> GeminiNanoState.Downloadable
                FeatureStatus.DOWNLOADING -> GeminiNanoState.Downloading(0L, 0L)
                else -> GeminiNanoState.Unavailable(
                    "Android AICore / Gemini Nano no está disponible en este dispositivo o firmware."
                )
            }
        }.getOrElse { err ->
            val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
            GeminiNanoState.Unavailable(
                if (msg != null) "Gemini Nano no disponible: $msg"
                else "Android AICore no está disponible en este dispositivo."
            )
        }
        _state.value = resolved
        resolved
    }

    /**
     * Solicita a Android AICore la descarga de Gemini Nano y precalienta el modelo en la NPU.
     */
    suspend fun ensureReady(): Result<String> = withContext(Dispatchers.IO) {
        val current = checkAvailability()
        when (current) {
            is GeminiNanoState.Available -> {
                runCatching { getOrCreateClient().warmup() }
                return@withContext Result.success(current.modelName)
            }
            is GeminiNanoState.Unavailable -> {
                return@withContext Result.failure(IllegalStateException(current.reasonEs))
            }
            else -> Unit
        }

        try {
            val model = getOrCreateClient()
            var totalBytes = 0L
            var failedError: Exception? = null
            _state.value = GeminiNanoState.Downloading(0L, 0L)

            model.download().collect { status ->
                when (status) {
                    is DownloadStatus.DownloadStarted -> {
                        totalBytes = status.bytesToDownload
                        _state.value = GeminiNanoState.Downloading(0L, totalBytes)
                    }
                    is DownloadStatus.DownloadProgress -> {
                        _state.value = GeminiNanoState.Downloading(status.totalBytesDownloaded, totalBytes)
                    }
                    is DownloadStatus.DownloadCompleted -> {
                        val name = runCatching { model.getBaseModelName() }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Gemini Nano"
                        resolveSystemPromptSupport(model)
                        runCatching { model.warmup() }
                        _state.value = GeminiNanoState.Available(name)
                    }
                    is DownloadStatus.DownloadFailed -> {
                        val ex = status.e
                        failedError = ex
                        val msg = ex.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "No se pudo descargar Gemini Nano desde Android AICore."
                        _state.value = GeminiNanoState.Unavailable(msg)
                    }
                }
            }

            val err = failedError
            if (err != null) {
                Result.failure(err)
            } else {
                val st = checkAvailability()
                if (st is GeminiNanoState.Available) {
                    Result.success(st.modelName)
                } else {
                    Result.failure(IllegalStateException("Gemini Nano no terminó de inicializarse."))
                }
            }
        } catch (e: Exception) {
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Error al inicializar Gemini Nano."
            _state.value = GeminiNanoState.Unavailable(msg)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    /**
     * Traduce un párrafo o línea [text] de [source] a español en la NPU.
     *
     * Protecciones clave:
     * 1. Contexto breve y neutro (solo última oración previa, máx. 160 caracteres) para no arrastrar
     *    falsos positivos de filtro ni fusionar párrafos.
     * 2. Validación de proporción de longitud: si el modelo devolviese también el contexto, se descarta
     *    y se retraduce de forma limpia sin contexto.
     * 3. Si AICore devuelve ErrorCode 4 (policy check) o error de generación con contexto, reintenta
     *    automáticamente una vez con un prompt mínimo sin contexto antes de usar respaldo ML Kit.
     */
    suspend fun translateWithContext(
        text: String,
        source: SourceLanguage,
        contextParagraphs: List<String>,
    ): Result<String> = callMutex.withLock {
        withContext(Dispatchers.IO) {
            val st = _state.value
            if (st !is GeminiNanoState.Available) {
                val refreshed = checkAvailability()
                if (refreshed !is GeminiNanoState.Available) {
                    return@withContext Result.failure(
                        IllegalStateException("Gemini Nano NPU no está listo.")
                    )
                }
            }

            val model = getOrCreateClient()
            val useSystem = resolveSystemPromptSupport(model)
            val briefContext = extractBriefTrailingContext(contextParagraphs)

            // Intento 1: con contexto breve (si hay contexto y el texto no es un título muy corto)
            if (briefContext.isNotBlank() && text.length >= 16) {
                val firstTry = runSingleInference(
                    model = model,
                    useSystem = useSystem,
                    source = source,
                    text = text,
                    briefContext = briefContext,
                )
                val firstText = firstTry.getOrNull()
                if (firstText != null && !looksLikeContextEcho(firstText, text, briefContext)) {
                    return@withContext Result.success(firstText)
                }
                // Si el intento con contexto falló por política/tamaño o incluyó el contexto en la salida,
                // reintentamos de forma limpia SIN contexto.
            }

            // Intento limpio sin contexto previo (prompt mínimo y directo)
            val cleanTry = runSingleInference(
                model = model,
                useSystem = false,
                source = source,
                text = text,
                briefContext = null,
            )
            cleanTry.fold(
                onSuccess = { translated ->
                    if (translated.isBlank()) {
                        Result.failure(IllegalStateException("Respuesta vacía de Gemini Nano."))
                    } else {
                        Result.success(translated)
                    }
                },
                onFailure = { err ->
                    updateFriendlyNotice(err)
                    Result.failure(err)
                },
            )
        }
    }

    private suspend fun runSingleInference(
        model: GenerativeModel,
        useSystem: Boolean,
        source: SourceLanguage,
        text: String,
        briefContext: String?,
    ): Result<String> = runCatching {
        val systemText = buildCleanSystemPrompt(source)
        val userPrompt = if (!briefContext.isNullOrBlank()) {
            buildString {
                if (!useSystem) {
                    append(systemText)
                    append("\n\n")
                }
                append("Contexto anterior (solo referencia, no traducir):\n")
                append(briefContext)
                append("\n\nTraduce al español únicamente este párrafo:\n")
                append(text)
            }
        } else {
            "Traduce del ${source.labelEs} al español natural y fiel (responde solo con la traducción, sin comentarios):\n\n$text"
        }

        // Límite ajustado a la longitud real del párrafo para evitar texto extra o repeticiones
        val estimatedOutputTokens = ((text.length / 2) + 80).coerceIn(96, 800)
        val builder = if (useSystem && !briefContext.isNullOrBlank()) {
            GenerateContentRequest.Builder(
                SystemInstruction(systemText),
                TextPart(userPrompt),
            )
        } else {
            GenerateContentRequest.Builder(TextPart(userPrompt))
        }
        builder.temperature = 0.15f
        builder.topK = 20
        builder.topP = 0.9f
        builder.candidateCount = 1
        builder.maxOutputTokens = estimatedOutputTokens
        builder.enableThinking = false

        val response = model.generateContent(builder.build())
        val raw = response.candidates.firstOrNull()?.text.orEmpty()
        val cleaned = cleanLlmTranslation(raw, originalText = text)
        if (cleaned.isBlank()) {
            throw IllegalStateException("Respuesta vacía de Gemini Nano.")
        }
        cleaned
    }

    private fun extractBriefTrailingContext(contextParagraphs: List<String>): String {
        val lastPara = contextParagraphs
            .asReversed()
            .firstOrNull { it.isNotBlank() }
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?: return ""
        if (lastPara.length <= 160) return lastPara
        // Tomar las últimas ~160 letras respetando inicio de palabra
        val tail = lastPara.takeLast(160)
        val firstSpace = tail.indexOf(' ')
        return if (firstSpace in 1..24) tail.substring(firstSpace + 1).trim() else tail.trim()
    }

    /**
     * Detecta si el modelo compacto incluyó accidentalmente el contexto o etiquetas del prompt
     * en su respuesta (causa principal de párrafos pegados o mal estructurados).
     */
    private fun looksLikeContextEcho(output: String, original: String, briefContext: String): Boolean {
        val lower = output.lowercase()
        if (lower.contains("contexto anterior") ||
            lower.contains("solo referencia") ||
            lower.contains("traduce al español") ||
            lower.contains("texto a traducir")
        ) {
            return true
        }
        // Si la traducción es exageradamente más larga que el original (habiendo pasado contexto),
        // probablemente tradujo también el contexto previo.
        val maxAllowed = max((original.length * 2.05).toInt(), original.length + 140)
        if (briefContext.length >= 30 && output.length > maxAllowed) {
            return true
        }
        return false
    }

    private fun updateFriendlyNotice(err: Throwable) {
        val code = (err as? GenAiException)?.errorCode
        _lastNotice.value = when (code) {
            GenAiException.ErrorCode.REQUEST_PROCESSING_ERROR,
            GenAiException.ErrorCode.RESPONSE_GENERATION_ERROR,
            GenAiException.ErrorCode.RESPONSE_PROCESSING_ERROR -> {
                val n = policyFallbackCounter.incrementAndGet()
                "La política local de AICore filtró $n párrafo(s) con contenido sensible; se usó respaldo ML Kit automáticamente."
            }
            GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED,
            GenAiException.ErrorCode.BUSY -> {
                "AICore alcanzó su límite temporal de uso; usando respaldo ML Kit hasta que se libere."
            }
            GenAiException.ErrorCode.REQUEST_TOO_LARGE -> {
                "Un párrafo excedió el límite de la NPU y se tradujo con respaldo ML Kit."
            }
            else -> {
                "Algunos párrafos usaron respaldo ML Kit temporalmente."
            }
        }
    }

    fun clearNotice() {
        policyFallbackCounter.set(0)
        _lastNotice.value = null
    }

    fun release() {
        synchronized(this) {
            runCatching { client?.close() }
            client = null
        }
    }
}

internal fun buildCleanSystemPrompt(source: SourceLanguage): String =
    "Eres un traductor literario de ${source.labelEs} a español natural y fiel. " +
        "Conserva el tono, género, pronombres y diálogos del autor. " +
        "Devuelve solo la traducción al español del párrafo indicado, sin notas ni formato Markdown."

/**
 * Limpia prefijos conversacionales, Markdown accidental o comillas añadidas,
 * preservando la estructura real de texto y puntuación.
 */
internal fun cleanLlmTranslation(raw: String, originalText: String): String {
    var s = raw.trim()
    if (s.isEmpty()) return ""

    // Eliminar bloques <thought>...</thought> si existieran
    s = s.replace(Regex("<thought>[\\s\\S]*?</thought>", RegexOption.IGNORE_CASE), "").trim()

    // Eliminar cercas markdown ```...```
    if (s.startsWith("```")) {
        s = s.removePrefix("```")
        val firstNewline = s.indexOf('\n')
        if (firstNewline in 0..20) {
            s = s.substring(firstNewline + 1)
        }
        if (s.endsWith("```")) {
            s = s.removeSuffix("```")
        }
        s = s.trim()
    }

    // Quitar prefijos típicos como "Traducción:", "Traducción al español:", "Español:"
    val prefixRegex = Regex("^(?:traducción(?:\\s+al\\s+español)?|español|spanish|translation)\\s*[:\\-–]\\s*", RegexOption.IGNORE_CASE)
    s = s.replace(prefixRegex, "").trim()

    // Quitar negritas/cursivas Markdown accidentales (**texto** o *texto*) si el original no usa asteriscos
    if (!originalText.contains('*')) {
        s = s.replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
        s = s.replace(Regex("(?<!\\w)\\*([^*\n]+)\\*(?!\\w)"), "$1")
    }

    // Quitar viñeta Markdown inicial accidental si el original no tenía viñeta
    val origTrim = originalText.trim()
    if (!origTrim.startsWith("- ") && !origTrim.startsWith("* ") && !origTrim.startsWith("• ")) {
        s = s.replace(Regex("^[-*•]\\s+"), "")
    }

    // Si el original era una sola línea sin saltos, evitar que el LLM inserte saltos de línea extraños
    if (!origTrim.contains('\n')) {
        s = s.replace(Regex("\\s*\\n+\\s*"), " ")
    } else {
        s = s.replace(Regex("\\n{3,}"), "\n\n")
    }

    // Normalizar espacios horizontales múltiples
    s = s.replace(Regex("[ \\t]{2,}"), " ").trim()

    // Preservar comillas originales de diálogo si el modelo las quitó, o quitar las añadidas si no había
    val origCurlyQuoted = origTrim.startsWith("“") && origTrim.endsWith("”")
    val origStraightQuoted = origTrim.startsWith("\"") && origTrim.endsWith("\"")
    val origGuillemetQuoted = origTrim.startsWith("«") && origTrim.endsWith("»")
    val origQuoted = origCurlyQuoted || origStraightQuoted || origGuillemetQuoted
    if (!origQuoted && s.length >= 2) {
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("“") && s.endsWith("”"))) {
            s = s.substring(1, s.length - 1).trim()
        }
    } else if (origQuoted && s.isNotEmpty()) {
        val hasOpeningQuote = s.startsWith("“") || s.startsWith("\"") || s.startsWith("«") || s.startsWith("—")
        if (!hasOpeningQuote) {
            s = when {
                origCurlyQuoted -> "“$s”"
                origGuillemetQuoted -> "«$s»"
                else -> "\"$s\""
            }
        }
    }

    return s
}
