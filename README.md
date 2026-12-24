# Grafeno ST — Guía Técnica, Versionado y Compilación

Aplicación Android nativa escrita en Kotlin y Jetpack Compose bajo arquitectura modular (`core`, `domain`, `data`, `ui`) para exploración de catálogo, seguimiento local y en la nube, perfiles comunitarios, estadísticas de reproducción y reproductor híbrido (Media3 ExoPlayer HLS/MP4 y WebView con aislamiento de seguridad).

---

## 1. Requisitos del Entorno para Compilar

| Componente | Requisito / Versión exacta | Origen en el proyecto |
|---|---|---|
| **Sistema Operativo** | Linux, macOS o Windows (x86_64 / ARM64) | — |
| **JDK (Java Development Kit)** | **JDK 11** o superior (`JavaVersion.VERSION_11`; recomendado JDK 17/21) | `app/build.gradle.kts` |
| **Gradle Wrapper** | **Gradle 9.3.1** (`gradle-9.3.1-bin.zip`, `validateDistributionUrl=true`) | `gradle/wrapper/gradle-wrapper.properties` |
| **Android Gradle Plugin (AGP)** | **9.1.1** | `gradle/libs.versions.toml` |
| **Kotlin + Plugins** | **2.4.21** (`kotlin-compose`, `kotlin-serialization`, estilo `official`) | `gradle/libs.versions.toml`, `gradle.properties` |
| **KSP (Symbol Processing)** | **2.3.14** | `gradle/libs.versions.toml` |
| **Android Compile SDK** | **API 36 (minor 1)** (`platforms;android-36.1`) | `app/build.gradle.kts`, `.github/workflows/release-apk.yml` |
| **Android Target SDK** | **API 36** | `app/build.gradle.kts` |
| **Android Min SDK** | **API 24** (Android 7.0 Nougat) | `app/build.gradle.kts` |
| **Secrets Gradle Plugin** | **2.0.1** (lee `.env` o respaldo `.env.example`) | `app/build.gradle.kts` |
| **Google Services Plugin** | **4.5.0** (procesa `app/google-services.json`, `missing.passthrough=true`) | `app/build.gradle.kts`, `gradle.properties` |
| **Node.js + Firebase CLI** *(opcional)* | Para ejecutar pruebas locales de `firestore.rules` contra el emulador | `firebase.json`, `firestore.test.js` |

### Variables de Entorno y Firma

- **`ANDROID_SDK_ROOT`** *(obligatoria)*: Ruta al Android SDK con la plataforma `platforms;android-36.1` y *build-tools* instalados.
  - **Nota**: No crees un archivo `local.properties` si `ANDROID_SDK_ROOT` ya está configurado en el entorno.
- **`JAVA_HOME`**: Ruta a una instalación válida de JDK 11+ (ej. OpenJDK 17 o 21).
- **Firma de Debug**: Se gestiona automáticamente con `debug.keystore` en la raíz del proyecto (`storePassword`/`keyPassword = android`, `keyAlias = androiddebugkey`; decodificable desde `debug.keystore.base64` en CI).
- **Firma de Release** *(requerida para `assembleRelease` / `bundleRelease`)*:
  - `KEYSTORE_PATH`: Ruta al almacén `.jks` (por defecto `${rootDir}/my-upload-key.jks`).
  - `STORE_PASSWORD`: Contraseña del almacén de claves.
  - `KEY_PASSWORD`: Contraseña de la clave (`keyAlias = "upload"`).

### Parámetros de Rendimiento Gradle (`gradle.properties`)

- Heap JVM del daemon: `-Xmx4g -Dfile.encoding=UTF-8`
- Compilación en paralelo (`org.gradle.parallel=true`), caché de configuración (`org.gradle.configuration-cache=true`), build cache activada y máximo `4` workers (`org.gradle.workers.max=4`).
- Compilador Kotlin en proceso (`kotlin.compiler.execution.strategy=in-process`) para mayor estabilidad en contenedores y CI.
- `android.nonTransitiveRClass=true` para reducir el tamaño de la clase `R`.
- `googleServices.missing.passthrough=true` para permitir compilaciones locales/debug sin `google-services.json`.

---

## 2. Versionado Automático de APKs y AABs (`version.properties`)

Grafeno ST incrementa automáticamente la versión de la aplicación en **`+0.1`** con cada compilación exitosa de APK o AAB en **cualquier entorno** (local, Android Studio, línea de comandos, AI Studio o CI/CD).

### Cómo funciona

La versión se almacena en el archivo raíz `version.properties` usando enteros para evitar errores de redondeo en coma flotante:

```properties
versionCode=1
versionTenths=10
```

- **`versionName`** se calcula como `${versionTenths / 10}.${versionTenths % 10}`:
  - `10` → `1.0`
  - `11` → `1.1`
  - `12` → `1.2`
  - …
  - `19` → `1.9`
  - `20` → `2.0`
- **`versionCode`** incrementa en **`+1`** de forma estrictamente monotónica (`1`, `2`, `3`, …) para permitir instalaciones de actualización sobre versiones previas en Android sin desinstalar.
- La lectura en `app/build.gradle.kts` usa `providers.fileContents(...)`, por lo que es compatible con **Gradle Configuration Cache** e invalida la caché automáticamente cuando `version.properties` cambia.

### Cuándo incrementa

La tarea Gradle `:app:bumpAppVersion` se ejecuta únicamente tras finalizar correctamente las tareas de empaquetado:
- `:app:assembleDebug`
- `:app:assembleRelease`
- `:app:bundleDebug`
- `:app:bundleRelease`

No incrementa al ejecutar pruebas unitarias (`testDebugUnitTest`), sincronizar Gradle en el IDE, ejecutar `lintDebug` ni cuando una compilación falla antes del empaquetado. Si se compilan varias variantes en el mismo comando, incrementa una sola vez.

- **Omitir incremento en una ejecución puntual**: añade `-PskipVersionBump=true` al comando `./gradlew`.
- **Rutas de salida intactas**: AGP mantiene las ubicaciones estándar (`app/build/outputs/apk/<variant>/` y `app/build/outputs/bundle/<variant>/`) con `versionCode` y `versionName` incrustados en el manifiesto, `BuildConfig` y `output-metadata.json`.
- **En CI/CD (GitHub Actions)**: los runners son efímeros; si deseas conservar la secuencia incremental entre releases automáticos en GitHub, actualiza y confirma `version.properties` en el repositorio antes de publicar un tag. El workflow lee siempre la versión real incrustada desde `output-metadata.json` para nombrar el artefacto (`Grafeno-ST-v<version>-<variant>.apk`) y el título del release.

---

## 3. Configuración de Firebase y Autenticación

- **Identificador de aplicación (`applicationId`)**: `com.aistudio.applet.lpxvef` (`namespace = "com.example"`).
- **Archivo de configuración**: `app/google-services.json` está versionado en el código fuente y vinculado al proyecto Firebase **`gen-lang-client-0750337466`**, con cliente Android y cliente OAuth Web (`client_type = 3`) para Credential Manager.
- **Base de datos Firestore con nombre**: Configurada en `app/src/main/res/values/firebase_applet_config.xml` (`firestore_database_id = ai-studio-android-platiun-31f4b40f-7cdb-40de-8dd2-c290c2786190`). Todos los repositorios remotos y la clase `Application` (`KoriAnimeApp`) consumen este recurso explícitamente.
- **Validación automática en Release**: La tarea Gradle `:app:verifyReleaseFirebaseConfig` (enlazada antes de `:app:processReleaseGoogleServices`) verifica que `app/google-services.json` exista, no contenga proyectos placeholder y coincida con `applicationId`.
- **Compilación portable sin `google-services.json`**: `GoogleAuthHelper` resuelve `default_web_client_id` dinámicamente en tiempo de ejecución para que el proyecto compile en entornos sin archivo de Google Services (debug/local).
- **Autenticación con Google**: Implementada mediante Jetpack `CredentialManager` (`GetGoogleIdOption` / `GetSignInWithGoogleOption`) y `FirebaseAuth`, permitiendo usar la app en modo local sin cuenta o sincronizar en la nube cuando el usuario inicia sesión.
- **Reglas de Seguridad**: Definidas en `firestore.rules` (esquema documentado en `firebase-blueprint.json`) con denegación por defecto, aislamiento por usuario propietario (`request.auth.uid`), validación estricta de tipos/rangos y control de permisos de administración.
- **Reglas R8 / ProGuard**: Configuradas en `app/proguard-rules.pro` para conservar DTOs de Firestore (`@Keep`), Credential Manager, Google Identity, `kotlinx.serialization` y OkHttp en compilaciones minificadas.

> **Nota sobre firma en Release con Google Sign-In**: `app/google-services.json` incluye actualmente el certificado SHA-1 del keystore de depuración (`debug.keystore`). Si compilas un APK/AAB firmado con un keystore de producción distinto (`my-upload-key.jks`), añade el SHA-1 y SHA-256 de esa llave de firma en **Firebase Console** del proyecto correspondiente para que el inicio de sesión con Google funcione en esa variante.

---

## 4. Dependencias Activas del Proyecto

| Categoría | Artefactos | Versión |
|---|---|---|
| **Núcleo Android** | `androidx.core:core-ktx` | `1.18.0` |
| **Interfaz Jetpack Compose** | `androidx.compose:compose-bom`, `material3`, `ui`, `ui-graphics`, `ui-tooling-preview`, `material-icons-core`, `material-icons-extended`, `activity-compose` | BOM `2024.09.00` / Activity `1.10.1` |
| **Ciclo de Vida y Navegación** | `lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`, `navigation-compose` | Lifecycle `2.8.7` / Navigation `2.8.9` |
| **Firebase y Google Sign-In** | `firebase-bom`, `firebase-firestore`, `firebase-auth`, `credentials`, `credentials-play-services-auth`, `googleid` | Firebase BOM `35.1.0` / Credentials `1.5.0` / GoogleId `1.1.1` |
| **Persistencia Local** | `room-runtime`, `room-ktx`, `room-compiler` (KSP), `datastore-preferences` | Room `2.7.0` / DataStore `1.1.7` |
| **Red, Scraping y Serialización** | `okhttp`, `kotlinx-serialization-json`, `kotlinx-coroutines-core`, `kotlinx-coroutines-android`, `webkit` | OkHttp `4.10.0` / Serialization `1.8.0` / Coroutines `1.10.2` / WebKit `1.14.0` |
| **Imágenes y Reproducción** | `coil-compose`, `coil-gif`, `media3-exoplayer`, `media3-exoplayer-hls`, `media3-datasource-okhttp`, `media3-ui-compose` | Coil `2.7.0` / Media3 `1.11.1` |
| **Pruebas Unitarias y JVM** | `junit`, `robolectric` (SDK 36), `kotlinx-coroutines-test`, `androidx.test:core`, `androidx.test.ext:junit`, `ui-test-junit4` | JUnit `4.13.2` / Robolectric `4.16.1` |

*(Las dependencias comentadas en `app/build.gradle.kts` permanecen inactivas para reducir el tamaño del APK).*

---

## 5. Comandos de Compilación, Pruebas y CI/CD

Ejecuta los comandos desde la raíz del proyecto usando `./gradlew`:

```bash
# 1. Validar configuración de Firebase y generar recursos de Google Services para Release
./gradlew :app:verifyReleaseFirebaseConfig :app:processReleaseGoogleServices

# 2. Ejecutar todas las pruebas unitarias y Robolectric (no incrementa version.properties)
./gradlew :app:testDebugUnitTest

# 3. Compilar APK de depuración (incrementa versión en +0.1 tras empaquetar)
./gradlew :app:assembleDebug

# 4. Compilar APK / App Bundle de producción (requiere KEYSTORE_PATH, STORE_PASSWORD y KEY_PASSWORD)
./gradlew :app:assembleRelease
./gradlew :app:bundleRelease

# 5. Compilar sin incrementar la versión (opcional)
./gradlew :app:assembleDebug -PskipVersionBump=true

# 6. Ejecutar análisis estático Android Lint (opcional)
./gradlew :app:lintDebug
```

> Nota: `FirebaseConfigurationTest` valida que `app/google-services.json` y los recursos de Firebase coincidan con el proyecto configurado para el entorno de compilación actual.

### Pruebas de Reglas Firestore (Emulador Local)

```bash
# Iniciar el emulador de Firestore en 127.0.0.1:8085 (configurado en firebase.json)
firebase emulators:start --only firestore --project demo-no-project

# En otra terminal, ejecutar la suite de pruebas de seguridad
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

### Flujo de Publicación en GitHub Actions

El workflow `.github/workflows/release-apk.yml` compila en tags `v*` o ejecución manual (`workflow_dispatch`):
- Instala explícitamente la plataforma `platforms;android-36.1`.
- Usa `app/google-services.json` del repositorio (o lo sobreescribe temporalmente si se define el secreto `GOOGLE_SERVICES_JSON_BASE64`).
- Si existen `KEYSTORE_BASE64`, `STORE_PASSWORD` y `KEY_PASSWORD` en GitHub Secrets, firma en modo `release` y elimina el keystore temporal al finalizar el job; en caso contrario, compila en modo `debug` con `debug.keystore`.
- Lee `versionName` y `versionCode` reales desde `app/build/outputs/apk/<variant>/output-metadata.json` y publica el artefacto `Grafeno-ST-v<version>-<variant>.apk` junto con un resumen en el job de GitHub Actions.

---

## 6. Arquitectura, Estabilidad y Seguridad

```text
app/src/main/java/com/example/
├── KoriAnimeApp.kt          # Inicialización de FirebaseApp, Firestore, Room, Coil, cachés y AppContainer
├── MainActivity.kt          # Actividad principal edge-to-edge, soporte PiP y autenticación inicial
├── core/
│   ├── concurrency/         # AppDispatchers (pools IO=8 y Compute acotado por núcleos)
│   ├── monitoring/          # RuntimeMetricsMonitor (CPU, Heap JVM/Nativo, hilos activos)
│   └── network/             # AnimeAv1HttpClient (cookie jar y cuerpos HTTP acotados) + UrlSecurity
├── domain/model/            # Modelos de catálogo, filtros, fuentes, perfil, cosméticos y telemetría
├── data/
│   ├── local/               # Room Database (v4, migraciones 1->4), DataStore y procesadores de medios
│   │                        # (AnimatedMediaProcessor, AnimatedWebpEncoder, BannerVideoProcessor,
│   │                        #  ProfileAudioProcessor, ProfileImageProcessor)
│   ├── remote/firebase/     # Repositorios Firestore, sincronización híbrida, perfiles, tienda y moderación
│   ├── scraper/             # AnimeAv1RemoteDataSource y NuxtHtmlParser (regex precompiladas/escapadas)
│   ├── player/              # ServerPrewarmEngine (mutex, estado atómico, sondeo y salud de servidores)
│   └── repository/          # AnimeRepository (fuente única de verdad offline/cloud y limpieza de caché)
└── ui/
    ├── auth/                # GoogleAuthHelper (Credential Manager + FirebaseAuth) y bienvenida
    ├── components/          # Reproductores de banner (audio/video), tarjetas, marcos y controles
    ├── navigation/          # Rutas tipadas (@Serializable) y dock flotante de 5 pestañas
    ├── screens/             # home, search, collection, stats, profile, settings, detail, player, admin
    └── theme/               # Tema Material 3 (Theme.GrafenoST), paletas dinámicas y tipografía local (.ttf)
```

### Controles de Seguridad y Estabilidad Implementados

- **Tráfico HTTPS público estricto**: Las preferencias, el cliente HTTP (`AnimeAv1HttpClient`), el seguimiento de redirecciones, el parser HTML, los reproductores de banners (`OkHttpDataSource` + validación DNS en `MediaMetadataRetriever`), el reproductor embebido y los intents externos exigen `https://` y rechazan hosts locales (`localhost`, `127.0.0.0/8`, `::1`), enlace-local (`169.254.0.0/16`) y rangos privados RFC 1918/ULA.
- **Límites de red y memoria**: `InMemoryCookieJar` con tope por host y cookies, lectura de cuerpos HTTP limitada a `6 MB`, claves de caché con hash SHA-256, limpieza coordinada de `VideoPosterCache` y directorios temporales (`banner_audio`, `banner_video`, `banner_video_transcode`), y orden correcto en `onTrimMemory`.
- **Ciclo de vida multimedia y procesadores**: Liberación explícita de `ExoPlayer` y `TextureView` separada del observer de ciclo de vida, recorte de WebP animado con `startMs`, límites de tiempo/iteraciones y cancelación cooperativa en `MediaCodec`.
- **WebView con aislamiento**: Validación estricta de origen con `HttpUrl`, sin `databaseEnabled` obsoleto, resguardo de `isAttachedToWindow` antes de inyectar gestos, bloqueo de acceso a archivos locales, contenido mixto y esquemas inseguros (`javascript:`, `file:`, `content:`, `intent:`, `http:`, `data:`, `blob:`).
- **Sincronización y respaldos**: `FirestoreSyncCoordinator` evita borrar datos locales ante fallos de red y limpia el historial de búsqueda al cerrar sesión; `data_extraction_rules.xml` declara exclusiones explícitas coherentes con `allowBackup="false"`.
- **Validación de identificadores y reglas Firestore**: Los slugs de catálogo validan el patrón `[a-zA-Z0-9_-]` y las colecciones Firestore aplican reglas estrictas de propiedad, inmutabilidad de marcas de tiempo (`request.time`) y listas explícitas de campos permitidos (`hasOnly`).
