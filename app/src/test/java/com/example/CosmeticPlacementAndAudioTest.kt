package com.example

import com.example.core.media.BannerMediaCache
import com.example.core.media.MediaLinkKind
import com.example.core.media.MediaUrlNormalizer
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.media.ProfileMediaLimits
import com.example.core.media.RemoteMediaDurationProbe
import com.example.data.remote.firebase.PublicUserProfileDoc
import com.example.data.remote.firebase.StoreCosmeticDoc
import com.example.data.remote.firebase.bannerAudioFromMap
import com.example.data.remote.firebase.cosmeticPlacementFromMap
import com.example.data.remote.firebase.storeBundleFromMap
import com.example.data.remote.firebase.toFirestoreMap
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.BannerAudioSourceType
import com.example.domain.model.CosmeticPlacementBounds
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.MediaSourceType
import com.example.domain.model.ModularEffectConfig
import com.example.domain.model.ProfileEffectType
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StarterCosmeticsCatalog
import com.example.domain.model.StoreBundleConfig
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.StoreItemRarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CosmeticPlacementAndAudioTest {

    @Test
    fun `placement config clamps extreme values cleanly for both profile and comments`() {
        val raw = CosmeticPlacementConfig(
            profileScale = 2.5f,
            profileOffsetX = -0.9f,
            profileOffsetY = 0.8f,
            bannerAlignX = -2.0f,
            bannerAlignY = 2.0f,
            bannerZoom = 3.0f,
            commentScale = 0.2f,
            commentOffsetX = 0.9f,
            commentOffsetY = -0.9f,
            commentBannerAlignX = 1.8f,
            commentBannerAlignY = -1.7f,
            commentBannerZoom = 0.5f,
        )
        val clamped = raw.clamped()
        assertEquals(CosmeticPlacementBounds.MAX_FRAME_SCALE, clamped.profileScale, 0.001f)
        assertEquals(-CosmeticPlacementBounds.MAX_FRAME_OFFSET, clamped.profileOffsetX, 0.001f)
        assertEquals(CosmeticPlacementBounds.MAX_FRAME_OFFSET, clamped.profileOffsetY, 0.001f)
        assertEquals(-1.0f, clamped.bannerAlignX, 0.001f)
        assertEquals(1.0f, clamped.bannerAlignY, 0.001f)
        assertEquals(CosmeticPlacementBounds.MAX_BANNER_ZOOM, clamped.bannerZoom, 0.001f)
        assertEquals(CosmeticPlacementBounds.MIN_FRAME_SCALE, clamped.commentScale, 0.001f)
        assertEquals(CosmeticPlacementBounds.MAX_FRAME_OFFSET, clamped.commentOffsetX, 0.001f)
        assertEquals(-CosmeticPlacementBounds.MAX_FRAME_OFFSET, clamped.commentOffsetY, 0.001f)
        assertEquals(1.0f, clamped.commentBannerAlignX, 0.001f)
        assertEquals(-1.0f, clamped.commentBannerAlignY, 0.001f)
        assertEquals(CosmeticPlacementBounds.MIN_BANNER_ZOOM, clamped.commentBannerZoom, 0.001f)
    }

    @Test
    fun `banner audio clamps invalid fields and clears none type`() {
        val noneAudio = BannerAudioConfig(
            sourceType = BannerAudioSourceType.NONE,
            audioValue = "https://example.com/sound.mp3",
            title = "Should clear",
            volume = 2.0f,
            loop = false,
        ).clamped()
        assertFalse(noneAudio.hasAudio)
        assertEquals("", noneAudio.audioValue)
        assertEquals(1.0f, noneAudio.volume, 0.001f)

        val validAudio = BannerAudioConfig(
            sourceType = BannerAudioSourceType.DATA_URI,
            audioValue = "data:audio/mpeg;base64,SUQz",
            title = "A".repeat(80),
            volume = -0.3f,
            loop = true,
        ).clamped()
        assertTrue(validAudio.hasAudio)
        assertEquals(60, validAudio.title.length)
        assertEquals(0f, validAudio.volume, 0.001f)
    }

    @Test
    fun `firestore map round-trip preserves placementConfig, bannerAudio, and frame media`() {
        val placement = CosmeticPlacementConfig(
            profileScale = 1.28f,
            profileOffsetX = -0.12f,
            profileOffsetY = -0.18f,
            bannerAlignX = 0.25f,
            bannerAlignY = -0.40f,
            bannerZoom = 1.42f,
            commentScale = 0.92f,
            commentOffsetX = 0.08f,
            commentOffsetY = -0.04f,
            commentBannerAlignX = -0.15f,
            commentBannerAlignY = 0.20f,
            commentBannerZoom = 1.18f,
        )
        val audio = BannerAudioConfig(
            sourceType = BannerAudioSourceType.DATA_URI,
            audioValue = "data:audio/ogg;base64,T2dnUw==",
            title = "Ambient Snow",
            mimeType = "audio/ogg",
            volume = 0.65f,
            loop = true,
        )
        val item = StoreCosmeticItem(
            itemId = "item_custom_01",
            category = StoreCategory.BANNER,
            title = "Banner Glacial",
            description = "Con audio",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 320,
            mediaType = MediaSourceType.DATA_URI,
            mediaValue = "data:image/jpeg;base64,/9j/4AAQ",
            placementConfig = placement,
            bannerAudio = audio,
        )

        val doc = StoreCosmeticDoc(
            itemId = item.itemId,
            category = item.category.name,
            title = item.title,
            description = item.description,
            rarity = item.rarity.name,
            pricePoints = item.pricePoints.toLong(),
            mediaType = item.mediaType.name,
            mediaValue = item.mediaValue,
            placementConfig = item.placementConfig.toFirestoreMap(),
            bannerAudio = item.bannerAudio.toFirestoreMap(),
        )
        val restored = doc.toDomain()
        assertEquals(placement.profileScale, restored.placementConfig.profileScale, 0.001f)
        assertEquals(placement.commentScale, restored.placementConfig.commentScale, 0.001f)
        assertEquals(placement.commentBannerZoom, restored.placementConfig.commentBannerZoom, 0.001f)
        assertEquals(audio.title, restored.bannerAudio.title)
        assertEquals(audio.volume, restored.bannerAudio.volume, 0.001f)

        val roundProfile = PublicUserProfile(
            userId = "uid_1",
            username = "TestUser",
            frameMediaType = MediaSourceType.DATA_URI,
            frameMediaValue = "data:image/png;base64,iVBOR",
            placementConfig = placement,
            bannerAudio = audio,
        )
        val restoredProfile = PublicUserProfileDoc.fromDomain(roundProfile, "uid_1").toDomain()
        assertEquals(MediaSourceType.DATA_URI, restoredProfile.frameMediaType)
        assertEquals("data:image/png;base64,iVBOR", restoredProfile.frameMediaValue)
        assertEquals(placement.commentOffsetY, restoredProfile.placementConfig.commentOffsetY, 0.001f)
        assertEquals(audio.audioValue, restoredProfile.bannerAudio.audioValue)
        assertEquals(placement, cosmeticPlacementFromMap(placement.toFirestoreMap()))
        assertEquals(audio, bannerAudioFromMap(audio.toFirestoreMap()))
    }

    @Test
    fun `profile effects default to disabled and unknown names fall back to NONE`() {
        assertEquals(ProfileEffectType.NONE, ModularEffectConfig().effectType)
        assertEquals(ProfileEffectType.NONE, ProfileEffectType.fromName(null))
        assertEquals(ProfileEffectType.NONE, ProfileEffectType.fromName(""))
        assertEquals(ProfileEffectType.NONE, ProfileEffectType.fromName("UNKNOWN_EFFECT"))

        val defaultProfile = PublicUserProfile(userId = "uid_default")
        assertFalse(defaultProfile.hasVisibleEffect)

        val withEffect = defaultProfile.copy(
            activeEffect = ModularEffectConfig(effectType = ProfileEffectType.ORBIT_HALO),
        )
        assertTrue(withEffect.hasVisibleEffect)
    }

    @Test
    fun `displayIdentity prefers unique handle and falls back safely for legacy profiles`() {
        val withHandle = PublicUserProfile(
            userId = "u1",
            username = "ST",
            handle = "jimmy_escobar",
            handleLower = "jimmy_escobar",
        )
        assertEquals("@jimmy_escobar", withHandle.displayIdentity)

        val legacyOnlyUsername = PublicUserProfile(
            userId = "u2",
            username = "Akira",
            handle = "",
            handleLower = "",
        )
        assertEquals("Akira", legacyOnlyUsername.displayIdentity)

        val blankProfile = PublicUserProfile(
            userId = "u3",
            username = "   ",
            handle = "",
            handleLower = "",
        )
        assertEquals("Explorador", blankProfile.displayIdentity)
    }

    @Test
    fun `banner video duration limit is 10s while avatars and frames remain 5s`() {
        assertEquals(10_000L, ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS)
        assertEquals(5_000L, ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS)

        assertEquals(10_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = true, isVideo = true))
        assertEquals(5_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = true, isVideo = false))
        assertEquals(5_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = false, isVideo = true))
        assertEquals(5_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = false, isVideo = false))
    }

    @Test
    fun `store categories hide EFFECT everywhere and expose BUNDLE`() {
        assertFalse(StoreCategory.EFFECT in StoreCategory.visibleCategories)
        assertFalse(StoreCategory.EFFECT in StoreCategory.purchasableCategories)
        assertTrue(StoreCategory.BUNDLE in StoreCategory.visibleCategories)
        assertTrue(StoreCategory.BUNDLE in StoreCategory.purchasableCategories)
        assertTrue(StarterCosmeticsCatalog.storeStarterItems.none { it.category == StoreCategory.EFFECT })
    }

    @Test
    fun `bundle config round-trips through firestore maps and tracks combined size`() {
        val bundle = StoreBundleConfig(
            includeAvatar = true,
            avatarType = MediaSourceType.HTTPS_URL,
            avatarValue = "https://example.com/avatar.png",
            includeBanner = true,
            bannerType = MediaSourceType.HTTPS_URL,
            bannerValue = "https://example.com/banner.webm",
            includeFrame = true,
            frameMediaType = MediaSourceType.PRESET,
            frameMediaValue = "",
            placementConfig = CosmeticPlacementConfig(profileScale = 1.2f, bannerZoom = 1.3f),
        )
        assertEquals(3, bundle.includedCount)
        assertEquals("Banner • Avatar • Marco", bundle.summaryLabel)
        assertTrue(bundle.isVideoBanner)

        val restored = storeBundleFromMap(bundle.toFirestoreMap())
        assertEquals(bundle.includeAvatar, restored.includeAvatar)
        assertEquals(bundle.avatarValue, restored.avatarValue)
        assertEquals(bundle.includeBanner, restored.includeBanner)
        assertEquals(bundle.bannerValue, restored.bannerValue)
        assertEquals(bundle.includeFrame, restored.includeFrame)
        assertEquals(bundle.placementConfig.profileScale, restored.placementConfig.profileScale, 0.001f)
    }

    @Test
    fun `media url normalizer rewrites share links and enforces public https security`() {
        val gh = MediaUrlNormalizer.normalize("https://github.com/user/repo/blob/main/art/banner.webm")
        assertTrue(gh.isValidPublicHttps)
        assertTrue(gh.wasRewritten)
        assertEquals("https://raw.githubusercontent.com/user/repo/main/art/banner.webm", gh.resolvedUrl)
        assertEquals(MediaLinkKind.VIDEO, gh.detectedKind)

        val dbx = MediaUrlNormalizer.normalize("https://www.dropbox.com/scl/fi/abc123/test.gif?rlkey=xyz&dl=0")
        assertTrue(dbx.isValidPublicHttps)
        assertTrue(dbx.resolvedUrl!!.startsWith("https://dl.dropboxusercontent.com/"))
        assertFalse(dbx.resolvedUrl.contains("dl=0"))
        assertEquals(MediaLinkKind.GIF, dbx.detectedKind)

        val drive = MediaUrlNormalizer.normalize("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrSt/view?usp=sharing")
        assertTrue(drive.isValidPublicHttps)
        assertEquals("https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrSt", drive.resolvedUrl)

        val gifv = MediaUrlNormalizer.normalize("https://i.imgur.com/abc123.gifv")
        assertEquals("https://i.imgur.com/abc123.mp4", gifv.resolvedUrl)
        assertEquals(MediaLinkKind.VIDEO, gifv.detectedKind)

        val pageWarn = MediaUrlNormalizer.normalize("https://tenor.com/view/some-gif-123456")
        assertEquals(MediaLinkKind.PAGE_WARNING, pageWarn.detectedKind)
        assertTrue(pageWarn.warning != null)

        val httpBlocked = MediaUrlNormalizer.normalize("http://example.com/a.png")
        assertFalse(httpBlocked.isValidPublicHttps)
        assertEquals(MediaLinkKind.INVALID, httpBlocked.detectedKind)

        val privateIpBlocked = MediaUrlNormalizer.normalize("https://192.168.1.10/banner.png")
        assertFalse(privateIpBlocked.isValidPublicHttps)

        val hinted = MediaUrlNormalizer.applyVideoHint("https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrSt", true)
        assertTrue(ProfileMediaFormatUtils.isVideoUrl(hinted))
    }

    @Test
    fun `external https media enforces 1 minute max duration while local limits stay unchanged`() {
        assertEquals(60_000L, ProfileMediaLimits.MAX_EXTERNAL_MEDIA_DURATION_MS)
        assertEquals(60_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = true, isVideo = true, isExternalUrl = true))
        assertEquals(60_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = false, isVideo = false, isExternalUrl = true))
        assertEquals(60_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = false, isVideo = true, isExternalUrl = true))
        assertEquals(10_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = true, isVideo = true, isExternalUrl = false))
        assertEquals(5_000L, ProfileMediaLimits.maxDurationMsFor(isBanner = false, isVideo = false, isExternalUrl = false))

        assertFalse(ProfileMediaLimits.isExternalDurationExceeded(null))
        assertFalse(ProfileMediaLimits.isExternalDurationExceeded(59_999L))
        assertFalse(ProfileMediaLimits.isExternalDurationExceeded(60_000L))
        assertTrue(ProfileMediaLimits.isExternalDurationExceeded(60_001L))
        assertTrue(ProfileMediaLimits.isExternalDurationExceeded(36_000_000L))

        assertEquals("0:00", ProfileMediaLimits.formatDurationShort(0L))
        assertEquals("0:24", ProfileMediaLimits.formatDurationShort(24_000L))
        assertEquals("1:00", ProfileMediaLimits.formatDurationShort(60_000L))
        assertEquals("12:05", ProfileMediaLimits.formatDurationShort(725_000L))
        assertEquals("10:00:00", ProfileMediaLimits.formatDurationShort(36_000_000L))

        assertTrue(RemoteMediaDurationProbe.shouldProbeUrl("https://cdn.example.com/clip.mp4", expectAudio = false, allowDirectProbe = false))
        assertTrue(RemoteMediaDurationProbe.shouldProbeUrl("https://cdn.example.com/audio.mp3", expectAudio = true, allowDirectProbe = false))
        assertTrue(RemoteMediaDurationProbe.shouldProbeUrl("https://cdn.example.com/stream", expectAudio = false, allowDirectProbe = true))
        assertFalse(RemoteMediaDurationProbe.shouldProbeUrl("https://cdn.example.com/avatar.png", expectAudio = false, allowDirectProbe = true))
        assertFalse(RemoteMediaDurationProbe.shouldProbeUrl("https://cdn.example.com/frame.webp", expectAudio = false, allowDirectProbe = true))
        assertFalse(RemoteMediaDurationProbe.shouldProbeUrl("https://cdn.example.com/anim.gif", expectAudio = false, allowDirectProbe = true))
        assertFalse(RemoteMediaDurationProbe.shouldProbeUrl("http://cdn.example.com/clip.mp4", expectAudio = false, allowDirectProbe = true))
    }

    @Test
    fun `banner media cache key is stable across fragments and whitespace`() {
        val base = "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrSt"
        val hinted = "$base#video"
        val spaced = "  $base#video  "

        val k1 = BannerMediaCache.canonicalCacheKey(base)
        val k2 = BannerMediaCache.canonicalCacheKey(hinted)
        val k3 = BannerMediaCache.canonicalCacheKey(spaced)

        assertEquals(32, k1.length)
        assertEquals(k1, k2)
        assertEquals(k1, k3)
        assertNotEquals(k1, BannerMediaCache.canonicalCacheKey("https://drive.google.com/uc?export=download&id=OTHER_FILE_ID"))
    }
}
