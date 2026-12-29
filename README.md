# Lector Perenne

**Lector Perenne** es una aplicación de lectura para Android enfocada en privacidad, personalización profunda y transparencia total del código fuente. Combina un núcleo nativo en **Rust** (`lumen-core` + `lumen-jni`) con una interfaz **Material Design 3 translúcida** en Jetpack Compose.

## Descarga e instalación (Android)

- **APK oficial listo para instalar:** [**Descargar Lector Perenne 0.1.8.apk**](https://github.com/Northyem/lector-perenne/raw/apk/Lector%20Perenne%200.1.8.apk) (`82 MB`, Android 8.0+, `arm64-v8a` / `x86_64`, páginas de 16 KB).
- **Verificación de integridad (SHA-256):** [`SHA256SUMS.txt`](https://github.com/Northyem/lector-perenne/blob/apk/SHA256SUMS.txt) (`1ff1460122e888ac258fd6320f95420be285e644356825d2f9b2a5d5fb2df424`).
- También disponible en la sección de [**Releases**](https://github.com/Northyem/lector-perenne/releases/tag/v0.1.8).

---

## Transparencia, Uso Libre y Sin Fines de Lucro

Este repositorio publica **íntegramente todo el código fuente y todos los cambios de la aplicación** para que cualquier persona pueda inspeccionarlo, auditarlo y compilarlo directamente desde cero:

- **Uso libre y gratuito:** la aplicación y su código fuente se ofrecen de manera libre para lectura, estudio, aprendizaje, auditoría y uso personal o comunitario.
- **Estrictamente sin fines de lucro:** este proyecto **no tiene fines comerciales ni ánimo de lucro**. No contiene publicidad, suscripciones, muros de pago, rastreadores, telemetría ni servidores propios.
- **Privacidad local por diseño:** tu biblioteca, progreso de lectura, marcadores, configuraciones, traducciones en caché y portadas se almacenan exclusivamente de forma local en tu dispositivo.
- **Compilación verificable:** la rama `main` contiene exclusivamente código fuente auditable (sin `.apk` ni `.so` opacos); el APK instalable se distribuye separado en la rama [`apk`](https://github.com/Northyem/lector-perenne/tree/apk) junto con su suma SHA-256 para que cualquiera pueda verificarlo o compilarlo desde cero.

### Licencia: CC BY-NC-SA 4.0

Este proyecto se distribuye bajo la licencia **Creative Commons Atribución-NoComercial-CompartirIgual 4.0 Internacional (CC BY-NC-SA 4.0)**. Consulta el texto legal completo en [LICENSE](LICENSE).

En resumen:
- **Atribución (BY):** debes dar crédito adecuado al proyecto original e indicar si realizaste cambios.
- **NoComercial (NC):** **no puedes utilizar el código ni la aplicación con fines comerciales o de lucro**.
- **CompartirIgual (SA):** si modificas o creas obras derivadas y las distribuyes, debes hacerlo bajo esta misma licencia **CC BY-NC-SA 4.0**.

---

## Características principales (v0.1.8)

### 1. Motor nativo en Rust (`crates/lumen-core` y `crates/lumen-jni`)
- **Formatos locales compatibles:** **EPUB 2 / EPUB 3**, **PDF**, **CBZ** y **CBR**.
- **Analizador XHTML y contenido estructurado:** encabezados, párrafos, citas, listas ordenadas y no ordenadas, bloques preformateados, imágenes, separadores y estilos en línea (`negrita`, `cursiva`, `subrayado`, `código`, super/subíndice).
- **EPUB 3 Media Overlays (`.smil`):** análisis de sincronización de audio embebido y planificación unificada de reproducción con respaldo automático a lectura en voz alta (TTS).
- **Búsqueda de texto completo** en todo el libro con fragmentos resaltados y salto exacto al bloque correspondiente.
- **Persistencia atómica local:** `library.json`, `settings.json`, categorías, favoritos, marcadores y progreso de lectura.
- **Compatibilidad con páginas de memoria de 16 KB** (`-Wl,-z,max-page-size=16384`) para dispositivos Android modernos.

### 2. Interfaz Material Design 3 translúcida
- Ventana translúcida de borde a borde con compatibilidad con el fondo de pantalla del sistema y desenfoque por hardware en Android 12+.
- Selector personalizado de color hexadecimal (**Elige tu color**, color base `#0B4674`) y ajustes independientes de cristal, menús, tipografía, interlineado, márgenes, sangría y ancho máximo de lectura.
- **Modos de lectura guardados por archivo:**
  - EPUB y PDF: desplazamiento vertical continuo por defecto.
  - CBZ y CBR: paginación horizontal de derecha a izquierda por defecto.
  - Elementos de repositorio: paginación horizontal de izquierda a derecha por defecto.
- Zonas táctiles configurables (inversión automática al activar derecha a izquierda y toque central para alternar los menús).

### 3. Traducción local y gratuita sobre la marcha (→ Español)
- **100% en el dispositivo y sin APIs de pago**, orientada principalmente a **Inglés → Español** (y otros idiomas de origen):
  - **Rápido (`MKL` — Google ML Kit):** paquete offline ligero (~30 MB), instantáneo y de muy bajo consumo.
  - **NPU (`NPU` — Gemini Nano vía Android AICore):** acelerado por NPU del sistema (0 MB extra en la app), con contexto breve y respaldo automático por párrafo a ML Kit si AICore filtra o limita temporalmente una solicitud.
- **Preservación de la estructura original:** conserva saltos de línea, líneas en blanco, sangría por línea, estilos de bloque/línea y comillas de diálogo para reflejar fielmente la maquetación original del EPUB.
- **OCR local integrado** para traducir páginas de PDF, cómics e imágenes directamente en el dispositivo.
- **Límite configurable de párrafos traducidos:** valor predeterminado de **10 párrafos**, editable en cualquier momento desde el lector (pulsación larga en el botón `MKL`/`NPU`), desde la hoja OCR o desde *Personalización → Traducción*.

### 4. Reproducción en voz alta (EPUB)
- Soporte para **Media Overlays (SMIL)** mediante `MediaPlayer` y **lectura en voz alta (TTS)** mediante `TextToSpeech` (inicializado bajo demanda para no retrasar el arranque de la app).
- Resaltado sincronizado del bloque activo, avance automático de capítulo, velocidad, tono, selector de voces offline, temporizador de apagado y servicio multimedia en primer plano (`PlaybackService`).

### 5. Biblioteca, catálogos y extensiones
- Biblioteca unificada con categorías personalizadas, favoritos, títulos en una sola línea, portadas con caché y decodificación eficiente.
- Soporte para catálogos externos y extensiones compatibles (`extensionLib 1.6`), sin URLs de repositorios preconfiguradas ni contenido incluido en la app.
- Menú de **Actualizaciones** (icono con indicador discreto que se actualiza al abrir la app), temporizador estimado para el próximo episodio, edición de título y portada local por pulsación larga, marcado múltiple de capítulos por arrastre y gestión de descargas por capítulo.

---

## Transparencia de permisos (Android)

Cada permiso declarado en [`AndroidManifest.xml`](android/app/src/main/AndroidManifest.xml) tiene un propósito concreto y verificable en el código:

| Permiso / Consulta | Uso exacto en la aplicación |
| --- | --- |
| `INTERNET` | Descargar modelos de idioma offline de ML Kit cuando el usuario lo solicita y consultar catálogos/extensiones externas añadidas manualmente por el usuario. |
| `FOREGROUND_SERVICE` y `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Mantener activa la reproducción en voz alta (TTS / Media Overlays) con controles en notificación cuando la pantalla está apagada o en segundo plano. |
| `POST_NOTIFICATIONS` | Mostrar los controles multimedia durante la lectura en voz alta en Android 13+. |
| `WAKE_LOCK` | Evitar interrupciones durante la reproducción de audio en segundo plano. |
| `TTS_SERVICE` (`<queries>`) | Descubrir el motor de síntesis de voz instalado en el dispositivo cuando el usuario usa la lectura en voz alta. |
| `com.google.android.aicore` (añadido por ML Kit GenAI Prompt) | Comunicarse localmente con la NPU del sistema (Android AICore / Gemini Nano) únicamente cuando el usuario elige el modo **NPU**. |

---

## Estructura del repositorio

```text
lector-perenne/
├── Cargo.toml                         # Workspace de Rust
├── Cargo.lock                         # Versiones exactas de dependencias Rust
├── LICENSE                            # Licencia CC BY-NC-SA 4.0
├── README.md                          # Documentación y declaración de transparencia
├── crates/
│   ├── lumen-core/                    # Motor puro en Rust (EPUB, PDF, CBZ/CBR, SMIL, búsqueda, temas) + tests
│   └── lumen-jni/                     # Puente JNI -> liblumen_jni.so
├── scripts/
│   └── build-rust.sh                  # Compilación cruzada Rust -> Android NDK (arm64-v8a y x86_64, 16 KB)
└── android/                           # Aplicación Android (Jetpack Compose + Material Design 3)
    └── app/src/main/java/
        ├── app/lumen/epubreader/
        │   ├── bridge/                # Envoltorio JNI y modelos Kotlin
        │   ├── extensions/            # Gestor y almacenamiento local de extensiones y actualizaciones
        │   ├── media/                 # Renderizador PDF y cliente de recursos web
        │   ├── playback/              # PlaybackController (SMIL + TTS diferido) y PlaybackService
        │   ├── settings/              # Preferencias de modo de página por archivo
        │   ├── translation/           # TranslationManager (MKL / NPU), GeminiNanoTranslator y UI
        │   └── ui/                    # Biblioteca, lectores, personalización, TOC y extensiones
        └── eu/kanade/tachiyomi/       # Capa de compatibilidad para extensiones externas
```

---

## Compilación desde código fuente

### Requisitos
- **Rust** con targets `aarch64-linux-android` y `x86_64-linux-android`
- **Android SDK** (API 35) y **Android NDK** (`ANDROID_NDK_HOME`)
- **JDK 17** y **Gradle 8.8+**

### 1. Ejecutar pruebas del núcleo Rust
```bash
cargo test -p lumen-core
```

### 2. Compilar librerías nativas (`liblumen_jni.so`)
```bash
./scripts/build-rust.sh
```
Genera `liblumen_jni.so` con alineación ELF de 16 KB en `android/app/src/main/jniLibs/{arm64-v8a,x86_64}/`.

### 3. Compilar el APK de Android
```bash
gradle -p android :app:assembleDebug
```
El APK generado se guarda en:
`android/app/build/outputs/apk/debug/LectorPerenne-v0.1.8-debug.apk`

---

## Historial reciente de versiones

- **v0.1.8:** Arranque en frío optimizado (inicio en dos fases, ML Kit y TTS diferidos, carga paralela de extensiones y caché de portadas escaladas), fidelidad 1 a 1 en la estructura y comillas de traducciones EPUB, distintivo `MKL` para ML Kit y límite configurable de párrafos traducidos (predeterminado: 10, editable en cualquier momento).
- **v0.1.7:** Simplificación a dos motores locales (`ML Kit` y `NPU Gemini Nano`), manejo robusto de filtros/errores de AICore con respaldo automático por párrafo, corrección de resaltado TTS y superposición del HUD superior.
- **v0.1.6:** Integración de traducción contextual acelerada por NPU (Gemini Nano vía Android AICore) y actualización de AGP/Kotlin.
- **v0.1.5:** Traducción local gratuita sobre la marcha (ML Kit Translate + OCR local para PDF/cómics), caché en dos niveles y pestaña *Traducción*.
- **v0.1.0 – v0.1.4:** Menú de actualizaciones, temporizador de próximo episodio, ícono propio de la app, edición de título/portada por pulsación larga, selección múltiple por arrastre, selector de color hexadecimal, mejoras de calidad de imagen y aceleración de carga de capítulos.
