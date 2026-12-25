import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties
import groovy.json.JsonSlurper

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val versionPropsFile = rootProject.layout.projectDirectory.file("version.properties")
val rawVersionProps = providers.fileContents(versionPropsFile).asText.orNull.orEmpty()
val versionProps = Properties().apply {
  if (rawVersionProps.isNotBlank()) {
    rawVersionProps.reader().use { load(it) }
  }
}
val currentVersionCode = versionProps.getProperty("versionCode")?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 1
val currentVersionTenths = versionProps.getProperty("versionTenths")?.trim()?.toIntOrNull()?.coerceAtLeast(10) ?: 10
val currentVersionName = "${currentVersionTenths / 10}.${currentVersionTenths % 10}"
val skipVersionBump = providers.gradleProperty("skipVersionBump")
  .map { it.equals("true", ignoreCase = true) }
  .orElse(false)
val localProperties = Properties().apply {
  val localPropertiesFile = rootProject.layout.projectDirectory.file("local.properties").asFile
  if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { load(it) }
  }
}
fun localOrEnvironment(name: String): String? =
  localProperties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
    ?: System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }
val keystorePath = localOrEnvironment("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
val signingStorePassword = localOrEnvironment("STORE_PASSWORD")
val signingKeyPassword = localOrEnvironment("KEY_PASSWORD") ?: signingStorePassword

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.applet.lpxvef"
    minSdk = 24
    targetSdk = 36
    versionCode = currentVersionCode
    versionName = currentVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      storeFile = file(keystorePath)
      storePassword = signingStorePassword
      keyAlias = "upload"
      keyPassword = signingKeyPassword
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

val verifyReleaseFirebaseConfig by tasks.registering {
  val gsFile = layout.projectDirectory.file("google-services.json").asFile
  val expectedAppId = android.defaultConfig.applicationId ?: android.namespace
  doLast {
    if (!gsFile.exists()) {
      throw GradleException(
          "Falta app/google-services.json para compilar en release. Copia tu google-services.json válido en app/google-services.json."
      )
    }
    val raw = gsFile.readText(Charsets.UTF_8)
    if (raw.contains("remixed-project-id")) {
      throw GradleException(
          "app/google-services.json sigue usando el proyecto placeholder 'remixed-project-id'. Reemplázalo con el google-services.json real de tu proyecto Firebase."
      )
    }
    val pkgMatches = Regex(""""package_name"\s*:\s*"([^"]+)"""").findAll(raw).map { it.groupValues[1] }.toSet()
    if (expectedAppId != null && expectedAppId !in pkgMatches) {
      throw GradleException(
          "package_name en app/google-services.json ($pkgMatches) no coincide con applicationId ('$expectedAppId'). Registra '$expectedAppId' en Firebase y descarga un nuevo google-services.json."
      )
    }
    val parsed = JsonSlurper().parseText(raw) as Map<*, *>
    val clients = parsed["client"] as? List<*> ?: emptyList<Any>()
    val matchingClient = clients.firstOrNull { entry ->
      val client = entry as? Map<*, *> ?: return@firstOrNull false
      val clientInfo = client["client_info"] as? Map<*, *> ?: return@firstOrNull false
      val androidInfo = clientInfo["android_client_info"] as? Map<*, *> ?: return@firstOrNull false
      androidInfo["package_name"] == expectedAppId
    } as? Map<*, *>
    val oauthClients = matchingClient?.get("oauth_client") as? List<*> ?: emptyList<Any>()
    val hasWebOAuthClient = oauthClients.any { entry ->
      val oauthClient = entry as? Map<*, *> ?: return@any false
      oauthClient["client_type"]?.toString() == "3"
    }
    if (!hasWebOAuthClient) {
      throw GradleException(
          "app/google-services.json no contiene un OAuth web client (client_type=3) para '$expectedAppId'. Descarga el archivo actualizado desde Firebase."
      )
    }
  }
}

val bumpAppVersion by tasks.registering {
  group = "versioning"
  description = "Incrementa versionCode (+1) y versionName (+0.1) en version.properties tras compilar un APK/AAB."
  outputs.upToDateWhen { false }
  val targetFile = versionPropsFile.asFile
  val nextCode = currentVersionCode + 1
  val nextTenths = currentVersionTenths + 1
  val nextVersionName = "${nextTenths / 10}.${nextTenths % 10}"
  val shouldSkip = skipVersionBump.get()
  onlyIf { !shouldSkip }
  mustRunAfter(
    tasks.matching {
      it.name in setOf(
        "packageDebug",
        "packageRelease",
        "packageDebugBundle",
        "packageReleaseBundle",
        "signDebugBundle",
        "signReleaseBundle",
      )
    }
  )
  doLast {
    val content = buildString {
      appendLine("# Grafeno ST - Versionado automático de APK/AAB")
      appendLine("# Cada compilación exitosa de APK/AAB incrementa versionCode (+1) y versionTenths (+1 => +0.1 en versionName).")
      appendLine("versionCode=$nextCode")
      appendLine("versionTenths=$nextTenths")
    }
    val parent = targetFile.parentFile
    if (parent != null && !parent.exists()) {
      parent.mkdirs()
    }
    val tempFile = targetFile.resolveSibling("${targetFile.name}.tmp")
    tempFile.writeText(content, Charsets.UTF_8)
    if (!tempFile.renameTo(targetFile)) {
      targetFile.writeText(content, Charsets.UTF_8)
      tempFile.delete()
    }
    logger.lifecycle("Grafeno ST version bumped: next build will be v$nextVersionName (versionCode=$nextCode)")
  }
}

tasks.configureEach {
  if (name == "processReleaseGoogleServices") {
    dependsOn(verifyReleaseFirebaseConfig)
  }
  if (name in setOf("assembleDebug", "assembleRelease", "bundleDebug", "bundleRelease")) {
    dependsOn(bumpAppVersion)
  }
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.coil.gif)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.datasource.okhttp)
  implementation(libs.androidx.media3.ui.compose)
  implementation(libs.androidx.webkit)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.jsoup)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.mockwebserver)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
