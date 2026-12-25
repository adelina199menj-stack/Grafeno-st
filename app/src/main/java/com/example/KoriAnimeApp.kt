package com.example

import android.app.Application
import androidx.room.Room
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.core.concurrency.AppDispatchers
import com.example.core.network.AnimeAv1HttpClient
import com.example.data.local.KoriDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.player.ServerPrewarmEngine
import com.example.data.player.VideoPreloadManager
import com.example.data.remote.firebase.AdminControlRepository
import com.example.data.remote.firebase.AdminExtendedRepository
import com.example.data.remote.firebase.CommunityLoadState
import com.example.data.remote.firebase.CommunityProfileRepository
import com.example.data.remote.firebase.EpisodeCommentsRepository
import com.example.data.remote.firebase.FirestoreSyncCoordinator
import com.example.data.remote.firebase.FirestoreSyncRepository
import com.example.data.remote.firebase.ModerationReportsRepository
import com.example.data.repository.AnimeRepository
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.data.scraper.AnimeAv1ProviderAdapter
import com.example.data.scraper.AnimeProviderRegistry
import com.example.data.scraper.HentaiLaProviderAdapter
import com.example.data.scraper.JkAnimeProviderAdapter
import com.example.data.scraper.MonosChinosProviderAdapter
import com.example.data.scraper.TioAnimeProviderAdapter
import com.example.core.device.DevicePerformance
import com.example.ui.auth.authStateFlow
import com.example.ui.components.AppNotificationHub
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val isFirebaseAvailable: Boolean =
        FirebaseApp.getApps(application).isNotEmpty() ||
            runCatching { FirebaseApp.initializeApp(application) != null }.getOrDefault(false)

    private val appScope = CoroutineScope(SupervisorJob() + AppDispatchers.io)
    val notificationHub = AppNotificationHub(scope = appScope)
    val httpClient = AnimeAv1HttpClient(application)
    private val remoteDataSource = AnimeAv1RemoteDataSource(httpClient)
    val preferencesRepository = UserPreferencesRepository(application)
    private val providerRegistry = AnimeProviderRegistry(
        listOf(
            AnimeAv1ProviderAdapter(remoteDataSource) {
                preferencesRepository.settingsFlow.first().baseUrl
            },
            JkAnimeProviderAdapter(httpClient),
            TioAnimeProviderAdapter(httpClient),
            MonosChinosProviderAdapter(httpClient),
            HentaiLaProviderAdapter(httpClient),
        ),
    )
    private val database = Room.databaseBuilder(
        application,
        KoriDatabase::class.java,
        "kori_anime.db",
    )
        .addMigrations(
            KoriDatabase.MIGRATION_1_2,
            KoriDatabase.MIGRATION_2_3,
            KoriDatabase.MIGRATION_3_4,
        )
        .build()
    private val prewarmEngine = ServerPrewarmEngine(remoteDataSource, database.koriDao(), providerRegistry)
    val videoPreloadManager = VideoPreloadManager(application, httpClient)
    private val firestoreDbOrNull: FirebaseFirestore? = if (isFirebaseAvailable) {
        runCatching {
            FirebaseFirestore.getInstance(
                application.getString(R.string.firestore_database_id),
            )
        }.getOrNull()
    } else {
        null
    }
    private val firestoreSyncRepository by lazy { firestoreDbOrNull?.let { FirestoreSyncRepository(it) } }
    val communityProfileRepository by lazy { firestoreDbOrNull?.let { CommunityProfileRepository(it) } }
    val episodeCommentsRepository by lazy { firestoreDbOrNull?.let { EpisodeCommentsRepository(it) } }
    val adminControlRepository by lazy { firestoreDbOrNull?.let { AdminControlRepository(it) } }
    val adminNotificationsRepository by lazy {
        firestoreDbOrNull?.let { com.example.data.remote.firebase.AdminNotificationsRepository(it) }
    }
    val adminExtendedRepository by lazy { firestoreDbOrNull?.let { AdminExtendedRepository(it) } }
    val moderationReportsRepository by lazy { firestoreDbOrNull?.let { ModerationReportsRepository(it) } }
    val economyLedgerRepository by lazy {
        firestoreDbOrNull?.let { com.example.data.remote.firebase.economy.EconomyLedgerRepository(it) }
    }
    val economyEngagementRepository by lazy {
        firestoreDbOrNull?.let { com.example.data.remote.firebase.economy.EconomyEngagementRepository(it) }
    }
    val economySocialRepository by lazy {
        firestoreDbOrNull?.let { com.example.data.remote.firebase.economy.EconomySocialRepository(it) }
    }
    val adminEconomyOpsRepository by lazy {
        firestoreDbOrNull?.let { com.example.data.remote.firebase.economy.AdminEconomyOpsRepository(it) }
    }
    val firestoreSyncCoordinator by lazy {
        val syncRepo = firestoreSyncRepository
        val commRepo = communityProfileRepository
        if (syncRepo != null && commRepo != null) {
            FirestoreSyncCoordinator(
                firestoreRepo = syncRepo,
                dao = database.koriDao(),
                preferences = preferencesRepository,
                communityRepo = commRepo,
                context = application,
            )
        } else {
            null
        }
    }
    val animeRepository = AnimeRepository(
        context = application,
        httpClient = httpClient,
        remote = remoteDataSource,
        providerRegistry = providerRegistry,
        dao = database.koriDao(),
        preferences = preferencesRepository,
        prewarmEngine = prewarmEngine,
        videoPreloadManager = videoPreloadManager,
        cloudSync = firestoreSyncCoordinator,
        notificationHub = notificationHub,
        activeScopeProvider = {
            if (isFirebaseAvailable) {
                runCatching { Firebase.auth.currentUser?.uid?.takeIf { it.isNotBlank() } }.getOrNull() ?: "guest"
            } else {
                "guest"
            }
        },
    )

    fun clearMemoryCaches(aggressive: Boolean) {
        prewarmEngine.clearMemoryCaches()
        com.example.core.media.BannerMediaCache.cancelPendingPrefetches()
        if (aggressive) {
            videoPreloadManager.cancelPendingPreloads()
            com.example.core.media.BannerMediaCache.clearRedirectAndPrefetchState()
            com.example.ui.components.releaseWarmBannerPlayer()
            com.example.ui.components.CommentBannerVideoPool.releaseAll()
            com.example.ui.components.clearCosmeticCaches()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startBackgroundObservers(application: Application) {
        val adminRepo = adminControlRepository
        if (adminRepo != null) {
            appScope.launch {
                adminRepo.observeEconomyConfig().collect { state ->
                    if (state is CommunityLoadState.Success) {
                        animeRepository.activeEconomyConfig = state.data
                    }
                }
            }
        }
        appScope.launch {
            val scopeFlow = if (isFirebaseAvailable) {
                Firebase.auth.authStateFlow()
                    .map { user -> user?.uid?.takeIf { it.isNotBlank() } ?: "guest" }
                    .distinctUntilChanged()
            } else {
                kotlinx.coroutines.flow.flowOf("guest")
            }
            scopeFlow
                .flatMapLatest { uid -> preferencesRepository.localProfileFlowFor(uid) }
                .collect { profile ->
                    if (!com.example.core.runtime.RuntimeExecutionCoordinator.isPlayerPriorityActive.value &&
                        profile.bannerType == com.example.domain.model.MediaSourceType.HTTPS_URL &&
                        com.example.core.media.ProfileMediaFormatUtils.isVideoUrl(profile.bannerValue)
                    ) {
                        com.example.core.media.BannerMediaCache.prefetchBannerAsync(
                            context = application,
                            rawUrl = profile.bannerValue,
                            isHighPriority = true,
                        )
                    }
                }
        }
    }

    init {
        startBackgroundObservers(application)
    }
}

class KoriAnimeApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private var imageLoaderRef: ImageLoader? = null

    override fun onCreate() {
        super.onCreate()
        com.example.ui.components.configureCosmeticCaches(this)
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::container.isInitialized) return
        val loader = imageLoaderRef
        when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                loader?.memoryCache?.clear()
                container.clearMemoryCaches(aggressive = true)
            }
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                loader?.memoryCache?.trimMemory(level)
                container.clearMemoryCaches(aggressive = true)
            }
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                loader?.memoryCache?.trimMemory(level)
                container.clearMemoryCaches(aggressive = false)
            }
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                loader?.memoryCache?.clear()
                container.clearMemoryCaches(aggressive = true)
            }
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                loader?.memoryCache?.trimMemory(level)
                container.clearMemoryCaches(aggressive = true)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (!::container.isInitialized) return
        imageLoaderRef?.memoryCache?.clear()
        container.clearMemoryCaches(aggressive = true)
    }

    override fun newImageLoader(): ImageLoader {
        val profile = DevicePerformance.profile(this)
        val crossfadeMs = if (DevicePerformance.isReducedMotionEnabled(this)) 0 else profile.coilCrossfadeMs
        val decodeDispatcher = Dispatchers.Default.limitedParallelism(profile.coilDecodeParallelism)
        return ImageLoader.Builder(this)
            .okHttpClient {
                container.httpClient.okHttpClient.newBuilder()
                    .addInterceptor { chain ->
                        val req = chain.request().newBuilder()
                            .header("User-Agent", container.httpClient.activeUserAgent)
                            .header("Referer", container.httpClient.activeReferer)
                            .build()
                        chain.proceed(req)
                    }
                    .build()
            }
            .allowRgb565(profile.coilAllowRgb565)
            .fetcherDispatcher(AppDispatchers.io)
            .decoderDispatcher(decodeDispatcher)
            .transformationDispatcher(decodeDispatcher)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(profile.coilMemoryCachePercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_poster_cache"))
                    .maxSizeBytes(profile.coilDiskCacheBytes)
                    .build()
            }
            .components {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    add(coil.decode.ImageDecoderDecoder.Factory())
                } else {
                    add(coil.decode.GifDecoder.Factory())
                }
            }
            .crossfade(crossfadeMs)
            .build()
            .also { imageLoaderRef = it }
    }
}
