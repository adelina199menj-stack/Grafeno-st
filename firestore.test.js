const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const assert = require("node:assert/strict");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function validFrameConfig() {
  return {
    shape: "SQUIRCLE",
    strokeStyle: "ROTATING_GRADIENT",
    primaryColorHex: "#33C9FF",
    secondaryColorHex: "#7B4DFF",
    tertiaryColorHex: "#22C55E",
    strokeWidthDp: 3.5,
    glowRadiusDp: 14.0,
    doubleRing: true,
    ornament: "CORNER_SPARKS",
    speedMultiplier: 1.25,
  };
}

function validEffectConfig() {
  return {
    effectType: "ORBIT_HALO",
    accentColorHex: "#33C9FF",
    secondaryColorHex: "#7B4DFF",
    speedMultiplier: 1.2,
    intensity: 0.75,
  };
}

function validBannerGradientConfig(style = "SOFT_FADE") {
  return {
    enabled: false,
    style,
    topColorHex: "#060E1F",
    midColorHex: "#0A1A36",
    bottomColorHex: "#060B16",
    accentColorHex: "#38BDF8",
    coverage: 0.72,
    intensity: 0.92,
    patternScale: 1.0,
    animated: true,
    foregroundOverlay: false,
  };
}

function validUserProfilePayload(uid) {
  const ts = pastDate();
  return {
    userId: uid,
    displayName: "Usuario Kori",
    email: "usuario@example.com",
    photoUrl: "https://lh3.googleusercontent.com/a/avatar",
    themePresetId: "cristal_artico",
    preferredAudio: "SUB",
    preferredServer: "HLS",
    seekSeconds: 10,
    autoPlayNext: true,
    compactGrid: false,
    dailyGoalMinutes: 60,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSavedAnimePayload(uid, slug = "sousou-no-frieren") {
  const ts = pastDate();
  return {
    userId: uid,
    slug,
    animeId: "197",
    title: "Sousou no Frieren",
    synopsis: "La maga elfa Frieren emprende un nuevo viaje.",
    categoryId: 1,
    categoryName: "TV Anime",
    posterUrl: "https://cdn.animeav1.com/covers/197.jpg",
    score: 9.1,
    episodesCount: 28,
    watchStatus: "WATCHING",
    lastWatchedEpisode: 4,
    addedAtMs: Date.now() - 100000,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
}

function validWatchHistoryPayload(uid, slug = "sousou-no-frieren", ep = 4) {
  const ts = pastDate();
  return {
    userId: uid,
    entryKey: `${slug}_ep_${ep}`,
    slug,
    animeTitle: "Sousou no Frieren",
    posterUrl: "https://cdn.animeav1.com/covers/197.jpg",
    categoryId: 1,
    episodeNumber: ep,
    positionMs: 420000,
    durationMs: 1440000,
    watchedAtMs: Date.now(),
    completed: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPlaybackSessionPayload(uid, sessionKey = "1700000000000_sousou_no_frieren_1") {
  const ts = pastDate();
  const start = Date.now() - 120000;
  return {
    userId: uid,
    sessionKey,
    slug: "sousou-no-frieren",
    animeTitle: "Sousou no Frieren",
    posterUrl: "https://cdn.animeav1.com/covers/197.jpg",
    categoryId: 1,
    episodeNumber: 4,
    startedAtMs: start,
    endedAtMs: start + 60000,
    watchedDurationMs: 60000,
    playbackSpeed: 1.0,
    dayKey: 20261217,
    hourOfDay: 14,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPublicProfilePayload(uid) {
  const ts = pastDate();
  return {
    userId: uid,
    username: "AliceArtica",
    bio: "Coleccionando fantasía y ciencia ficción.",
    avatarType: "PRESET",
    avatarValue: "avatar_arctic_kitsune",
    bannerType: "PRESET",
    bannerValue: "banner_aurora_sky",
    showPublicLibrary: true,
    publicVisible: true,
    visibleStatuses: ["WATCHING", "COMPLETED"],
    badges: ["Coleccionista", "Mecha"],
    activeFrame: validFrameConfig(),
    activeEffect: validEffectConfig(),
    savedCount: 12,
    watchingCount: 4,
    completedCount: 6,
    watchedEpisodesCount: 84,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPublicLibraryPayload(uid, slug = "sousou-no-frieren") {
  const ts = pastDate();
  return {
    userId: uid,
    slug,
    title: "Sousou no Frieren",
    categoryId: 1,
    categoryName: "TV Anime",
    posterUrl: "https://cdn.animeav1.com/covers/197.jpg",
    score: 9.1,
    episodesCount: 28,
    watchStatus: "WATCHING",
    lastWatchedEpisode: 8,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
}

function validCommunityCosmeticPayload(cosmeticId, authorId) {
  const ts = pastDate();
  return {
    cosmeticId,
    authorId,
    authorName: "AliceArtica",
    name: "Halo Boreal",
    description: "Marco squircle con destellos polares.",
    kind: "BUNDLE",
    frameConfig: validFrameConfig(),
    effectConfig: validEffectConfig(),
    usageCount: 0,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated user: cannot read or write private collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("saved_anime").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_anime")
      .doc("sousou-no-frieren")
      .set(validSavedAnimePayload(ALICE_UID))
  );
});

test("UserProfile: owner can create, read, and partially update; cross-user and spoofing fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceProfileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(aliceProfileRef.set(validUserProfilePayload(ALICE_UID)));
  await assertSucceeds(aliceProfileRef.get());

  await assertSucceeds(
    aliceProfileRef.update({
      themePresetId: "obsidiana",
      preferredAudio: "DUB",
      dailyGoalMinutes: 90,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(aliceDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      themePresetId: "hijack",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceProfileRef.update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    aliceProfileRef.update({
      isAdmin: true,
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    aliceProfileRef.update({
      themePresetId: "azul_abisal",
      updatedAt: futureDate(),
    })
  );
});

test("SavedAnime: owner CRUD + list empty subcollection + reject @DocumentId field and invalid enum", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = aliceDb.collection("users").doc(ALICE_UID).collection("saved_anime");

  await assertSucceeds(aliceCol.get());

  const noScorePayload = validSavedAnimePayload(ALICE_UID, "dandadan");
  delete noScorePayload.score;
  await assertSucceeds(aliceCol.doc("dandadan").set(noScorePayload));

  await assertSucceeds(
    aliceCol.doc("sousou-no-frieren").set(validSavedAnimePayload(ALICE_UID, "sousou-no-frieren"))
  );

  await assertSucceeds(
    aliceCol.doc("sousou-no-frieren").update({
      watchStatus: "COMPLETED",
      lastWatchedEpisode: 28,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    aliceCol.doc("frieren_bad").set({
      ...validSavedAnimePayload(ALICE_UID, "frieren_bad"),
      id: "frieren_bad",
    })
  );

  await assertFails(
    aliceCol.doc("bad_enum").set({
      ...validSavedAnimePayload(ALICE_UID, "bad_enum"),
      watchStatus: "DROPPED_INVALID",
    })
  );

  await assertFails(
    aliceCol.doc("sousou-no-frieren").update({
      addedAtMs: 12345,
      updatedAt: pastDate(200),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("saved_anime").get());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_anime")
      .doc("sousou-no-frieren")
      .delete()
  );

  await assertSucceeds(aliceCol.doc("dandadan").delete());
});

test("WatchHistory: owner CRUD + reject immutable slug/episodeNumber mutation + cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = aliceDb.collection("users").doc(ALICE_UID).collection("watch_history");

  await assertSucceeds(aliceCol.get());
  await assertSucceeds(
    aliceCol.doc("sousou-no-frieren_ep_4").set(validWatchHistoryPayload(ALICE_UID, "sousou-no-frieren", 4))
  );

  await assertSucceeds(
    aliceCol.doc("sousou-no-frieren_ep_4").update({
      positionMs: 1400000,
      watchedAtMs: Date.now(),
      completed: true,
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    aliceCol.doc("sousou-no-frieren_ep_4").update({
      episodeNumber: 5,
      updatedAt: pastDate(300),
    })
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watch_history")
      .doc("sousou-no-frieren_ep_4")
      .get()
  );
});

test("PlaybackSessions: owner create/update/list + bounds enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = aliceDb.collection("users").doc(ALICE_UID).collection("playback_sessions");

  await assertSucceeds(aliceCol.get());
  const sessionId = "sess_1700000000_1";
  await assertSucceeds(
    aliceCol.doc(sessionId).set(validPlaybackSessionPayload(ALICE_UID, sessionId))
  );

  await assertSucceeds(
    aliceCol.doc(sessionId).update({
      endedAtMs: Date.now(),
      watchedDurationMs: 120000,
      playbackSpeed: 1.5,
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    aliceCol.doc("sess_bad").set({
      ...validPlaybackSessionPayload(ALICE_UID, "sess_bad"),
      watchedDurationMs: 0,
    })
  );
  await assertFails(
    aliceCol.doc("sess_bad_speed").set({
      ...validPlaybackSessionPayload(ALICE_UID, "sess_bad_speed"),
      playbackSpeed: 10.0,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("playback_sessions").get());
});

test("PublicProfiles & PublicLibrary: public readable by guests and others; edits strictly owner-only with nested modular schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const alicePublicRef = aliceDb.collection("public_profiles").doc(ALICE_UID);
  await assertSucceeds(alicePublicRef.set(validPublicProfilePayload(ALICE_UID)));

  // Direct profile reads and the visibility-constrained directory are public.
  await assertSucceeds(guestDb.collection("public_profiles").where("publicVisible", "==", true).get());
  await assertSucceeds(guestDb.collection("public_profiles").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("public_profiles").doc(ALICE_UID).get());

  // Unauthenticated and cross-user writes fail
  await assertFails(
    guestDb.collection("public_profiles").doc(ALICE_UID).update({
      username: "GuestHijack",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(BOB_UID))
  );
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Hacked",
      updatedAt: pastDate(500),
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    alicePublicRef.update({
      username: "Alice_Grafeno",
      bio: "Nueva bio pública.",
      updatedAtMs: Date.now(),
      updatedAt: pastDate(400),
    })
  );

  // Owner can refresh public statistics; another account cannot
  await assertSucceeds(
    alicePublicRef.update({
      savedCount: 14,
      watchingCount: 5,
      completedCount: 7,
      watchedEpisodesCount: 90,
      recentActivityTitle: "Sousou no Frieren",
      recentActivityDetail: "Visto episodio 14",
      totalWatchMinutes: 620,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      savedCount: 999,
      watchingCount: 999,
      completedCount: 999,
      watchedEpisodesCount: 999,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(300),
    })
  );

  // Reject ghost field inside activeFrame
  const badFrame = validFrameConfig();
  badFrame.isAdminGlow = true;
  await assertFails(
    alicePublicRef.update({
      activeFrame: badFrame,
      updatedAt: pastDate(300),
    })
  );

  // Reject invalid color hex
  const badColorFrame = validFrameConfig();
  badColorFrame.primaryColorHex = "red";
  await assertFails(
    alicePublicRef.update({
      activeFrame: badColorFrame,
      updatedAt: pastDate(300),
    })
  );

  // Public library CRUD
  const aliceLibCol = alicePublicRef.collection("public_library");
  await assertSucceeds(aliceLibCol.doc("sousou-no-frieren").set(validPublicLibraryPayload(ALICE_UID)));
  await assertSucceeds(guestDb.collection("public_profiles").doc(ALICE_UID).collection("public_library").get());
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).collection("public_library").doc("hack").set(
      validPublicLibraryPayload(BOB_UID, "hack")
    )
  );
  await assertSucceeds(
    aliceLibCol.doc("sousou-no-frieren").update({
      watchStatus: "COMPLETED",
      lastWatchedEpisode: 28,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(aliceLibCol.doc("sousou-no-frieren").delete());
});

test("Hidden public profiles, libraries, and handles are inaccessible except to the owner and moderators", async () => {
  const hiddenUid = "hidden_profile_uid";
  const visibleUid = "visible_profile_uid";
  const privateLibraryUid = "private_library_uid";
  const hiddenProfile = {
    ...validPublicProfilePayload(hiddenUid),
    handle: "hidden_handle",
    handleLower: "hidden_handle",
    publicVisible: false,
  };
  const visibleProfile = {
    ...validPublicProfilePayload(visibleUid),
    handle: "visible_handle",
    handleLower: "visible_handle",
  };
  const privateLibraryProfile = {
    ...validPublicProfilePayload(privateLibraryUid),
    showPublicLibrary: false,
  };
  const hiddenLibraryItem = validPublicLibraryPayload(hiddenUid, "hidden-title");
  const hiddenHandle = {
    handle: "hidden_handle",
    handleLower: "hidden_handle",
    userId: hiddenUid,
    updatedAtMs: Date.now(),
    createdAt: pastDate(),
    updatedAt: pastDate(),
  };

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const seedDb = context.firestore();
    await seedDb.collection("public_profiles").doc(hiddenUid).set(hiddenProfile);
    await seedDb.collection("public_profiles").doc(visibleUid).set(visibleProfile);
    await seedDb.collection("public_profiles").doc(privateLibraryUid).set(privateLibraryProfile);
    await seedDb.collection("public_profiles").doc(hiddenUid)
      .collection("public_library").doc("hidden-title").set(hiddenLibraryItem);
    await seedDb.collection("public_profiles").doc(privateLibraryUid)
      .collection("public_library").doc("private-title")
      .set(validPublicLibraryPayload(privateLibraryUid, "private-title"));
    await seedDb.collection("usernames").doc("hidden_handle").set(hiddenHandle);
    await seedDb.collection("user_bans").doc(hiddenUid).set({
      userId: hiddenUid,
      banned: true,
      hidePublicProfile: true,
      expiresAtMs: 0,
    });
  });

  const ownerDb = testEnv.authenticatedContext(hiddenUid).firestore();
  const otherDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const visibleOwnerDb = testEnv.authenticatedContext(visibleUid).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const moderatorDb = testEnv.authenticatedContext("admin_uid_001", {
    email: "saoblood77@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(ownerDb.collection("public_profiles").doc(hiddenUid).get());
  await assertFails(otherDb.collection("public_profiles").doc(hiddenUid).get());
  await assertFails(guestDb.collection("public_profiles").doc(hiddenUid).get());
  await assertFails(otherDb.collection("public_profiles").doc(hiddenUid)
    .collection("public_library").doc("hidden-title").get());
  await assertFails(guestDb.collection("public_profiles").doc(hiddenUid)
    .collection("public_library").get());
  await assertFails(otherDb.collection("public_profiles").doc(privateLibraryUid)
    .collection("public_library").doc("private-title").get());
  await assertFails(guestDb.collection("public_profiles").doc(privateLibraryUid)
    .collection("public_library").get());
  await assertSucceeds(testEnv.authenticatedContext(privateLibraryUid).firestore()
    .collection("public_profiles").doc(privateLibraryUid)
    .collection("public_library").doc("private-title").get());
  await assertSucceeds(ownerDb.collection("public_profiles").doc(hiddenUid)
    .collection("public_library").doc("hidden-title").get());
  await assertFails(otherDb.collection("usernames").doc("hidden_handle").get());
  await assertFails(visibleOwnerDb.collection("public_profiles").doc(visibleUid).update({
    publicVisible: false,
    updatedAtMs: Date.now(),
    updatedAt: pastDate(),
  }));

  const directory = await assertSucceeds(
    guestDb.collection("public_profiles").where("publicVisible", "==", true).get()
  );
  assert.equal(directory.docs.length, 2);
  assert.deepEqual(new Set(directory.docs.map((doc) => doc.id)), new Set([visibleUid, privateLibraryUid]));
  await assertSucceeds(guestDb.collection("public_profiles").get());

  await assertSucceeds(moderatorDb.collection("public_profiles").doc(hiddenUid).get());
  await assertSucceeds(moderatorDb.collection("public_profiles").get());
  await assertSucceeds(moderatorDb.collection("public_profiles").doc(hiddenUid)
    .collection("public_library").get());

  const visibilityBanRef = moderatorDb.collection("user_bans").doc(visibleUid);
  const visibleProfileRef = moderatorDb.collection("public_profiles").doc(visibleUid);
  const visibilityBan = {
    userId: visibleUid,
    username: "Visible",
    banned: true,
    sanctionLevel: "MEDIUM",
    blockAppAccess: false,
    blockComments: true,
    hidePublicProfile: true,
    blockPointEarning: false,
    blockStoreAccess: false,
    penaltyPoints: 0,
    reason: "Prueba de ocultación",
    bannedBy: "saoblood77@gmail.com",
    expiresAtMs: 0,
    updatedAtMs: Date.now(),
    createdAt: pastDate(),
    updatedAt: pastDate(),
  };
  await assertFails(visibilityBanRef.set(visibilityBan));
  await assertSucceeds(moderatorDb.runTransaction(async (tx) => {
    tx.set(visibilityBanRef, visibilityBan);
    tx.update(visibleProfileRef, {
      publicVisible: false,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(),
    });
  }));
  await assertFails(guestDb.collection("public_profiles").doc(visibleUid).get());

  await assertSucceeds(moderatorDb.runTransaction(async (tx) => {
    tx.update(visibilityBanRef, {
      banned: false,
      sanctionLevel: "NONE",
      blockAppAccess: false,
      blockComments: false,
      hidePublicProfile: false,
      blockPointEarning: false,
      blockStoreAccess: false,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(),
    });
    tx.update(visibleProfileRef, {
      publicVisible: true,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(),
    });
  }));
  await assertSucceeds(guestDb.collection("public_profiles").doc(visibleUid).get());

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const seedDb = context.firestore();
    await seedDb.collection("user_bans").doc(visibleUid).set({
      ...visibilityBan,
      expiresAtMs: Date.now() - 1000,
    });
    await seedDb.collection("public_profiles").doc(visibleUid).update({
      publicVisible: false,
    });
  });
  await assertSucceeds(visibleOwnerDb.collection("public_profiles").doc(visibleUid).update({
    publicVisible: true,
    updatedAtMs: Date.now(),
    updatedAt: pastDate(),
  }));
});

test("CommunityCosmetics: public read, creator create/edit/delete, and +1 usageCount increment rule", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const cosmeticId = "preset_halo_boreal";
  const aliceRef = aliceDb.collection("community_cosmetics").doc(cosmeticId);

  // Guest cannot create
  await assertFails(
    guestDb.collection("community_cosmetics").doc(cosmeticId).set(
      validCommunityCosmeticPayload(cosmeticId, ALICE_UID)
    )
  );

  // Must start with usageCount == 0 and matching authorId
  await assertFails(
    aliceRef.set({
      ...validCommunityCosmeticPayload(cosmeticId, ALICE_UID),
      usageCount: 500,
    })
  );
  await assertFails(
    aliceRef.set(validCommunityCosmeticPayload(cosmeticId, BOB_UID))
  );

  await assertSucceeds(aliceRef.set(validCommunityCosmeticPayload(cosmeticId, ALICE_UID)));

  // Readable by guest and Bob
  await assertSucceeds(guestDb.collection("community_cosmetics").get());
  await assertSucceeds(bobDb.collection("community_cosmetics").doc(cosmeticId).get());

  // Bob can increment usageCount by exactly +1
  await assertSucceeds(
    bobDb.collection("community_cosmetics").doc(cosmeticId).update({
      usageCount: 1,
      updatedAt: pastDate(300),
    })
  );

  // Bob cannot jump usageCount by +5 or modify name/frameConfig
  await assertFails(
    bobDb.collection("community_cosmetics").doc(cosmeticId).update({
      usageCount: 6,
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    bobDb.collection("community_cosmetics").doc(cosmeticId).update({
      name: "Stolen Preset",
      updatedAt: pastDate(200),
    })
  );
  await assertFails(bobDb.collection("community_cosmetics").doc(cosmeticId).delete());

  // Author can edit and delete
  await assertSucceeds(
    aliceRef.update({
      name: "Halo Boreal v2",
      updatedAtMs: Date.now(),
      updatedAt: pastDate(150),
    })
  );
  await assertSucceeds(aliceRef.delete());
});

test("PublicProfiles extended showcase fields: currentStatus, banner alignment, frameScale, pinnedFavorites, genreStats", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const alicePublicRef = aliceDb.collection("public_profiles").doc(ALICE_UID);

  await assertSucceeds(
    alicePublicRef.set({
      ...validPublicProfilePayload(ALICE_UID),
      currentStatus: "En maratón nocturno",
      bannerAlignX: 0.35,
      bannerAlignY: -0.45,
      frameScale: 1.08,
      pinnedFavorites: [
        {
          slug: "sousou-no-frieren",
          title: "Sousou no Frieren",
          posterUrl: "https://cdn.example.com/frieren.jpg",
          categoryName: "TV Anime",
          score: 9.2,
        },
      ],
      genreStats: [
        { genre: "Fantasía", count: 6, percentage: 60 },
        { genre: "Aventura", count: 4, percentage: 40 },
      ],
      recentActivityTitle: "Sousou no Frieren",
      recentActivityDetail: "Visto episodio 14",
      totalWatchMinutes: 420,
    })
  );

  // Reject out-of-range frameScale
  await assertFails(
    alicePublicRef.update({
      frameScale: 2.5,
      updatedAt: pastDate(200),
    })
  );

  // Reject ghost top-level field on public_profiles
  await assertFails(
    alicePublicRef.update({
      ghostTopField: "nope",
      updatedAt: pastDate(200),
    })
  );

  // Update adding bannerGradient onto existing profile (migrated user flow)
  await assertSucceeds(
    alicePublicRef.update({
      bannerGradient: validBannerGradientConfig("BLOOD_DRIPS"),
      updatedAtMs: Date.now(),
      updatedAt: pastDate(150),
    })
  );

  // Full 28-key toUpdateMap() payload matching Kotlin CommunityProfileRepository.upsertPublicProfile
  await assertSucceeds(
    alicePublicRef.update({
      username: "AliceArtica",
      bio: "Coleccionando fantasía y ciencia ficción.",
      currentStatus: "Editando degradado",
      avatarType: "PRESET",
      avatarValue: "avatar_arctic_kitsune",
      bannerType: "PRESET",
      bannerValue: "banner_aurora_sky",
      bannerAlignX: 0.15,
      bannerAlignY: -0.25,
      frameScale: 1.05,
      showPublicLibrary: true,
      visibleStatuses: ["WATCHING", "COMPLETED"],
      badges: ["Coleccionista", "Mecha"],
      pinnedFavorites: [
        {
          slug: "sousou-no-frieren",
          title: "Sousou no Frieren",
          posterUrl: "https://cdn.example.com/frieren.jpg",
          categoryName: "TV Anime",
          score: 9.2,
        },
      ],
      genreStats: [
        { genre: "Fantasía", count: 6, percentage: 60 },
      ],
      recentActivityTitle: "Sousou no Frieren",
      recentActivityDetail: "Visto episodio 15",
      totalWatchMinutes: 450,
      activeFrame: validFrameConfig(),
      activeEffect: validEffectConfig(),
      bannerGradient: validBannerGradientConfig("CYBERPUNK_GRID"),
      savedCount: 12,
      watchingCount: 4,
      completedCount: 6,
      watchedEpisodesCount: 85,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );

  // Full 29-key toCreateMap() payload with bannerGradient for another user
  const bobPublicRef = testEnv.authenticatedContext(BOB_UID).firestore().collection("public_profiles").doc(BOB_UID);
  await assertSucceeds(
    bobPublicRef.set({
      ...validPublicProfilePayload(BOB_UID),
      currentStatus: "En línea",
      bannerAlignX: 0.0,
      bannerAlignY: 0.0,
      frameScale: 1.0,
      pinnedFavorites: [],
      genreStats: [],
      recentActivityTitle: "",
      recentActivityDetail: "",
      totalWatchMinutes: 0,
      bannerGradient: validBannerGradientConfig("AURORA_WAVE"),
    })
  );

  // Reject invalid bannerGradient style, hex, range, and ghost key
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), style: "INVALID_STYLE" },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), topColorHex: "blue" },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), coverage: 1.8 },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), coverage: 0.19 },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), intensity: 0.09 },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), enabled: "yes" },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), foregroundOverlay: 1 },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), patternScale: 1.61 },
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    alicePublicRef.update({
      bannerGradient: { ...validBannerGradientConfig(), extraField: true },
      updatedAt: pastDate(50),
    })
  );

  for (const style of [
    "SOFT_FADE",
    "BLOOD_DRIPS",
    "INK_SPLASH",
    "MOLTEN_MAGMA",
    "FROST_SHARDS",
    "GOLDEN_ICHOR",
    "ACID_SLIME",
    "SHADOW_SMOKE",
    "CYBERPUNK_GRID",
    "AURORA_WAVE",
    "RADIAL_HALO",
  ]) {
    await assertSucceeds(
      alicePublicRef.update({
        bannerGradient: {
          ...validBannerGradientConfig(style),
          enabled: true,
          foregroundOverlay: true,
          coverage: 0.20,
          intensity: 0.10,
          patternScale: 1.6,
        },
        updatedAt: pastDate(50),
      })
    );
  }

  await assertSucceeds(
    alicePublicRef.update({
      bannerGradient: {
        style: "SOFT_FADE",
        topColorHex: "#060E1F",
        midColorHex: "#0A1A36",
        bottomColorHex: "#060B16",
        accentColorHex: "#38BDF8",
        coverage: 0.72,
        intensity: 0.92,
        patternScale: 1.0,
        animated: true,
      },
      updatedAt: pastDate(50),
    })
  );
});

test("StoreWallet: owner-only access and non-decreasing spentPoints enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const aliceWalletRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("store_wallet")
    .doc("state");
  const ts = pastDate();

  await assertSucceeds(
    aliceWalletRef.set({
      userId: ALICE_UID,
      ownedItemIds: ["store_frame_cyber_hex"],
      spentPoints: 160,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Spend more points succeeds
  await assertSucceeds(
    aliceWalletRef.update({
      ownedItemIds: ["store_frame_cyber_hex", "store_banner_tokyo_rain"],
      spentPoints: 340,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Decreasing spentPoints fails
  await assertFails(
    aliceWalletRef.update({
      spentPoints: 0,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(300),
    })
  );

  // Cross-user and guest denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("store_wallet").doc("state").get()
  );
  await assertFails(
    guestDb.collection("users").doc(ALICE_UID).collection("store_wallet").doc("state").get()
  );
});

test("StoreCosmetics: public read; create/update/delete strictly limited to verified saoblood77@gmail.com", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const unverifiedAdminDb = testEnv
    .authenticatedContext("admin_uid_unverified", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const ts = pastDate();
  const itemId = "store_frame_admin_obsidian";
  const itemPayload = {
    itemId,
    category: "FRAME",
    title: "Corona Obsidiana",
    description: "Marco curado por administración.",
    rarity: "LIMITED",
    pricePoints: 350,
    mediaType: "PRESET",
    mediaValue: "",
    frameConfig: validFrameConfig(),
    effectConfig: validEffectConfig(),
    active: true,
    featured: true,
    createdBy: ADMIN_EMAIL,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  // Normal users, unverified admin, and guests cannot create
  await assertFails(guestDb.collection("store_cosmetics").doc(itemId).set(itemPayload));
  await assertFails(aliceDb.collection("store_cosmetics").doc(itemId).set(itemPayload));
  await assertFails(unverifiedAdminDb.collection("store_cosmetics").doc(itemId).set(itemPayload));

  // Verified developer admin succeeds
  await assertSucceeds(adminDb.collection("store_cosmetics").doc(itemId).set(itemPayload));

  // Public reads succeed
  await assertSucceeds(guestDb.collection("store_cosmetics").get());
  await assertSucceeds(aliceDb.collection("store_cosmetics").doc(itemId).get());

  // Regular user cannot update or delete
  await assertFails(
    aliceDb.collection("store_cosmetics").doc(itemId).update({
      pricePoints: 0,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(300),
    })
  );
  await assertFails(aliceDb.collection("store_cosmetics").doc(itemId).delete());

  // Admin can update and delete
  await assertSucceeds(
    adminDb.collection("store_cosmetics").doc(itemId).update({
      pricePoints: 290,
      active: false,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(adminDb.collection("store_cosmetics").doc(itemId).delete());
});

test("StoreConfig: public read; deleting/restoring starter IDs strictly restricted to verified saoblood77@gmail.com", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const unverifiedAdminDb = testEnv
    .authenticatedContext("admin_uid_unverified", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const ts = pastDate();
  const cfgPayload = {
    docId: "catalog",
    deletedItemIds: ["starter_avatar_01", "starter_banner_01"],
    updatedBy: ADMIN_EMAIL,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  await assertFails(guestDb.collection("store_config").doc("catalog").set(cfgPayload));
  await assertFails(aliceDb.collection("store_config").doc("catalog").set(cfgPayload));
  await assertFails(unverifiedAdminDb.collection("store_config").doc("catalog").set(cfgPayload));
  await assertFails(
    adminDb.collection("store_config").doc("catalog").set({
      ...cfgPayload,
      ghostField: "nope",
    })
  );

  await assertSucceeds(adminDb.collection("store_config").doc("catalog").set(cfgPayload));
  await assertSucceeds(guestDb.collection("store_config").doc("catalog").get());
  await assertSucceeds(aliceDb.collection("store_config").get());

  await assertSucceeds(
    adminDb.collection("store_config").doc("catalog").update({
      deletedItemIds: [],
      updatedBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  await assertFails(aliceDb.collection("store_config").doc("catalog").delete());
  await assertSucceeds(adminDb.collection("store_config").doc("catalog").delete());
});

test("GlobalEvents: public read; create/update/pin/delete restricted to verified saoblood77@gmail.com with field bounds", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const ts = pastDate();
  const eventId = "evt_season_launch";
  const payload = {
    eventId,
    title: "Temporada de Estrenos",
    message: "Nuevos marcos disponibles y doble recompensa este fin de semana.",
    badgeLabel: "Evento",
    accentColorHex: "#33C9FF",
    bonusPointsHint: 250,
    active: true,
    pinned: true,
    createdBy: ADMIN_EMAIL,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  await assertFails(guestDb.collection("global_events").doc(eventId).set(payload));
  await assertFails(aliceDb.collection("global_events").doc(eventId).set(payload));
  await assertFails(
    adminDb.collection("global_events").doc(eventId).set({
      ...payload,
      accentColorHex: "blue",
    })
  );

  await assertSucceeds(adminDb.collection("global_events").doc(eventId).set(payload));
  await assertSucceeds(guestDb.collection("global_events").get());
  await assertSucceeds(aliceDb.collection("global_events").doc(eventId).get());

  await assertFails(
    aliceDb.collection("global_events").doc(eventId).update({
      pinned: false,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(
    adminDb.collection("global_events").doc(eventId).update({
      active: false,
      pinned: false,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(adminDb.collection("global_events").doc(eventId).delete());
});

test("AdminGrants: owner and admin can read; only verified admin can list or modify coins & gifted items", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "bob@example.com",
      email_verified: true,
    })
    .firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const ts = pastDate();
  const grantPayload = {
    userId: ALICE_UID,
    bonusPoints: 500,
    giftedItemIds: ["store_frame_cyber_hex"],
    lastGiftNote: "Regalo de bienvenida",
    updatedBy: ADMIN_EMAIL,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  // Owner cannot forge own grant or list collection
  await assertFails(aliceDb.collection("admin_grants").doc(ALICE_UID).set(grantPayload));
  await assertFails(aliceDb.collection("admin_grants").get());

  // Verified admin creates grant
  await assertSucceeds(adminDb.collection("admin_grants").doc(ALICE_UID).set(grantPayload));
  await assertSucceeds(adminDb.collection("admin_grants").get());

  // Owner & admin can read Alice's grant; Bob & guest denied
  await assertSucceeds(aliceDb.collection("admin_grants").doc(ALICE_UID).get());
  await assertSucceeds(adminDb.collection("admin_grants").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("admin_grants").doc(ALICE_UID).get());
  await assertFails(guestDb.collection("admin_grants").doc(ALICE_UID).get());

  // Owner cannot mutate their bonus points
  await assertFails(
    aliceDb.collection("admin_grants").doc(ALICE_UID).update({
      bonusPoints: 999999,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );

  // Admin can update and delete
  await assertSucceeds(
    adminDb.collection("admin_grants").doc(ALICE_UID).update({
      bonusPoints: 1000,
      giftedItemIds: ["store_frame_cyber_hex", "store_banner_tokyo_rain"],
      lastGiftNote: "Bonus extra",
      updatedBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(150),
    })
  );
  await assertSucceeds(adminDb.collection("admin_grants").doc(ALICE_UID).delete());
});

test("UserBans: admin can ban/unban, purge public profile, and banned users are blocked from public/wallet writes", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "bob@example.com",
      email_verified: true,
    })
    .firestore();

  // Alice creates her public profile and wallet while unbanned
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("store_wallet")
      .doc("state")
      .set({
        userId: ALICE_UID,
        ownedItemIds: [],
        spentPoints: 0,
        updatedAtMs: Date.now(),
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );

  const ts = pastDate();
  const banPayload = {
    userId: ALICE_UID,
    username: "AliceArtica",
    banned: true,
    reason: "Abuso en comunidad.",
    bannedBy: ADMIN_EMAIL,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  // Non-admins cannot ban or list bans
  await assertFails(aliceDb.collection("user_bans").doc(ALICE_UID).set(banPayload));
  await assertFails(bobDb.collection("user_bans").get());

  // Admin bans Alice and deletes her public profile
  await assertSucceeds(adminDb.runTransaction(async (tx) => {
    tx.set(adminDb.collection("user_bans").doc(ALICE_UID), banPayload);
    tx.update(adminDb.collection("public_profiles").doc(ALICE_UID), {
      publicVisible: false,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(),
    });
  }));
  await assertSucceeds(adminDb.collection("public_profiles").doc(ALICE_UID).delete());
  await assertSucceeds(adminDb.collection("user_bans").get());

  // Alice can inspect her own ban record, Bob cannot
  await assertSucceeds(aliceDb.collection("user_bans").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("user_bans").doc(ALICE_UID).get());

  // Alice cannot unban herself
  await assertFails(
    aliceDb.collection("user_bans").doc(ALICE_UID).update({
      banned: false,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );

  // While banned, Alice cannot recreate public profile, update wallet, or publish community cosmetics
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("store_wallet")
      .doc("state")
      .update({
        spentPoints: 50,
        updatedAtMs: Date.now(),
        updatedAt: pastDate(200),
      })
  );
  await assertFails(
    aliceDb
      .collection("community_cosmetics")
      .doc("banned_preset")
      .set(validCommunityCosmeticPayload("banned_preset", ALICE_UID))
  );

  // Admin unbans Alice -> writes succeed again
  await assertSucceeds(
    adminDb.collection("user_bans").doc(ALICE_UID).update({
      banned: false,
      reason: "Revisión completada",
      bannedBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );
});

test("Usernames & Extended PublicProfiles: unique @handle reservation, reserved names rejection, collision denial, rename, and extended fields", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  const ts = pastDate();
  const aliceHandlePayload = {
    handle: "alice_artica",
    handleLower: "alice_artica",
    userId: ALICE_UID,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  // Reserved handles and invalid formats must fail
  await assertFails(
    aliceDb.collection("usernames").doc("admin").set({
      ...aliceHandlePayload,
      handle: "admin",
      handleLower: "admin",
    })
  );
  await assertFails(
    aliceDb.collection("usernames").doc("grafeno").set({
      ...aliceHandlePayload,
      handle: "grafeno",
      handleLower: "grafeno",
    })
  );
  await assertFails(
    aliceDb.collection("usernames").doc("ab").set({
      ...aliceHandlePayload,
      handle: "ab",
      handleLower: "ab",
    })
  );

  // Guest cannot claim a handle; spoofing another UID fails
  await assertFails(guestDb.collection("usernames").doc("alice_artica").set(aliceHandlePayload));
  await assertFails(
    bobDb.collection("usernames").doc("alice_artica").set(aliceHandlePayload)
  );

  // Alice reserves @alice_artica and creates extended public profile
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_artica").set(aliceHandlePayload));
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      ...validPublicProfilePayload(ALICE_UID),
      handle: "alice_artica",
      handleLower: "alice_artica",
      usernameLower: "aliceartica",
      equippedAvatarId: "avatar_arctic_kitsune",
      equippedBannerId: "banner_aurora_sky",
      equippedFrameId: "store_frame_cyber_hex",
      equippedEffectId: "none",
    })
  );

  // Guest can check availability of a specific handle via get, but cannot list all handles
  await assertSucceeds(guestDb.collection("usernames").doc("alice_artica").get());
  await assertFails(guestDb.collection("usernames").get());

  // Bob cannot hijack or delete Alice's handle
  await assertFails(
    bobDb.collection("usernames").doc("alice_artica").set({
      ...aliceHandlePayload,
      userId: BOB_UID,
    })
  );
  await assertFails(bobDb.collection("usernames").doc("alice_artica").delete());

  // Alice can release old handle and claim new handle
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_artica").delete());
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_v2").set({
      handle: "alice_v2",
      handleLower: "alice_v2",
      userId: ALICE_UID,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("PointClaims & PurchaseReceipts & Wallet: anti-farming monotonicity and immutable receipts", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();

  const ts = pastDate();
  const claimsRef = aliceDb.collection("users").doc(ALICE_UID).collection("point_claims").doc("state");
  const initialClaims = {
    userId: ALICE_UID,
    claimedEpisodeKeys: ["frieren_1"],
    claimedCompletedSlugs: [],
    claimedSavedSlugs: ["frieren"],
    dailyDateKey: "2026-12-18",
    dailyEarnedPoints: 20,
    lifetimeEarnedPoints: 20,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  // Only docId == 'state' is allowed
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("point_claims").doc("other").set(initialClaims)
  );
  await assertSucceeds(claimsRef.set(initialClaims));

  // Cross-user read/write rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("point_claims").doc("state").get()
  );

  // Monotonic progression succeeds on same day
  await assertSucceeds(
    claimsRef.update({
      claimedEpisodeKeys: ["frieren_1", "frieren_2"],
      claimedCompletedSlugs: ["frieren"],
      dailyDateKey: "2026-12-18",
      dailyEarnedPoints: 70,
      lifetimeEarnedPoints: 70,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );

  // Deleting an already-claimed episode key or decreasing lifetime/daily points on same day fails
  await assertFails(
    claimsRef.update({
      claimedEpisodeKeys: ["frieren_2"],
      lifetimeEarnedPoints: 70,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(150),
    })
  );
  await assertFails(
    claimsRef.update({
      dailyDateKey: "2026-12-18",
      dailyEarnedPoints: 10,
      lifetimeEarnedPoints: 70,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(150),
    })
  );
  await assertFails(
    claimsRef.update({
      dailyDateKey: "2026-12-18",
      dailyEarnedPoints: 70,
      lifetimeEarnedPoints: 50,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(150),
    })
  );

  // Resetting dailyEarnedPoints on a new day succeeds as long as lifetimeEarnedPoints >= existing
  await assertSucceeds(
    claimsRef.update({
      dailyDateKey: "2026-12-19",
      dailyEarnedPoints: 15,
      lifetimeEarnedPoints: 85,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(claimsRef.delete());

  // Purchase receipts are append-only/immutable; store_wallet cannot drop owned items or delete
  const receiptRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("purchase_receipts")
    .doc("rcpt_001");
  await assertSucceeds(
    receiptRef.set({
      receiptId: "rcpt_001",
      userId: ALICE_UID,
      itemId: "store_frame_cyber_hex",
      itemTitle: "Marco Hex Cyber",
      pricePoints: 120,
      createdAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    receiptRef.update({ pricePoints: 0, updatedAt: pastDate(100) })
  );
  await assertFails(receiptRef.delete());

  const walletRef = aliceDb.collection("users").doc(ALICE_UID).collection("store_wallet").doc("state");
  await assertSucceeds(
    walletRef.set({
      userId: ALICE_UID,
      ownedItemIds: ["store_frame_cyber_hex"],
      spentPoints: 120,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    walletRef.update({
      ownedItemIds: [],
      spentPoints: 120,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    walletRef.update({
      ownedItemIds: ["store_frame_cyber_hex"],
      spentPoints: 0,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(walletRef.delete());
});

test("AdminRoles, Delegated Capabilities, EconomyConfig, AuditLogs & Duration-aware Bans", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const CATALOG_MOD_UID = "mod_catalog_uid";
  const USER_MOD_UID = "mod_users_uid";

  const superAdminDb = testEnv
    .authenticatedContext("admin_uid_001", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const catalogModDb = testEnv
    .authenticatedContext(CATALOG_MOD_UID, { email: "catmod@example.com", email_verified: true })
    .firestore();
  const userModDb = testEnv
    .authenticatedContext(USER_MOD_UID, { email: "usermod@example.com", email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();

  const ts = pastDate();

  // Only Super Admin can manage admin_roles
  const catalogRole = {
    userId: CATALOG_MOD_UID,
    email: "catmod@example.com",
    displayLabel: "Editor Tienda",
    canManageCatalog: true,
    canManageEvents: false,
    canManageEconomy: false,
    canGrantRewards: false,
    canModerateUsers: false,
    active: true,
    grantedBy: ADMIN_EMAIL,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(aliceDb.collection("admin_roles").doc(CATALOG_MOD_UID).set(catalogRole));
  await assertFails(catalogModDb.collection("admin_roles").get());
  await assertSucceeds(superAdminDb.collection("admin_roles").doc(CATALOG_MOD_UID).set(catalogRole));
  await assertSucceeds(
    superAdminDb.collection("admin_roles").doc(USER_MOD_UID).set({
      ...catalogRole,
      userId: USER_MOD_UID,
      email: "usermod@example.com",
      displayLabel: "Moderador Comunidad",
      canManageCatalog: false,
      canModerateUsers: true,
    })
  );

  // Delegated catalog editor can read own role and write store_cosmetics/store_config ONLY
  await assertSucceeds(catalogModDb.collection("admin_roles").doc(CATALOG_MOD_UID).get());
  await assertFails(catalogModDb.collection("admin_roles").doc(USER_MOD_UID).get());
  await assertSucceeds(
    catalogModDb.collection("store_cosmetics").doc("item_cat_01").set({
      itemId: "item_cat_01",
      category: "FRAME",
      title: "Marco Neón",
      description: "Edición de prueba",
      rarity: "FEATURED",
      pricePoints: 180,
      mediaType: "PRESET",
      mediaValue: "preset_neon",
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      active: true,
      featured: false,
      createdBy: "catmod@example.com",
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Catalog mod cannot touch economy, grants, bans, or roles
  await assertFails(
    catalogModDb.collection("app_config").doc("economy").set({
      docId: "economy",
      welcomeBonus: 200,
      pointsPerEpisode: 15,
      pointsPerCompletedTitle: 50,
      pointsPerSavedTitle: 10,
      dailyEarnedCap: 300,
      updatedBy: "catmod@example.com",
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    catalogModDb.collection("user_bans").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "Alice",
      banned: true,
      reason: "Test",
      bannedBy: "catmod@example.com",
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Super Admin sets global economy config; public read allowed
  await assertSucceeds(
    superAdminDb.collection("app_config").doc("economy").set({
      docId: "economy",
      welcomeBonus: 150,
      pointsPerEpisode: 15,
      pointsPerCompletedTitle: 60,
      pointsPerSavedTitle: 10,
      dailyEarnedCap: 250,
      updatedBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("app_config").doc("economy").get());

  // User moderator can temp-ban regular users, force-rename @handle, and purge public_profiles,
  // but CANNOT ban self or another delegated admin
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      ...validPublicProfilePayload(ALICE_UID),
      handle: "alice_old",
      handleLower: "alice_old",
    })
  );
  await assertSucceeds(
    userModDb.collection("public_profiles").doc(ALICE_UID).update({
      handle: "alice_clean",
      handleLower: "alice_clean",
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  // User moderator cannot alter bio or badges on Alice's public profile
  await assertFails(
    userModDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Hackeado",
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  // Delegated moderator cannot ban another delegated admin or self
  await assertFails(
    userModDb.collection("user_bans").doc(CATALOG_MOD_UID).set({
      userId: CATALOG_MOD_UID,
      username: "Editor",
      banned: true,
      reason: "Conflicto",
      bannedBy: "usermod@example.com",
      expiresAtMs: Date.now() + 86400000,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    userModDb.collection("user_bans").doc(USER_MOD_UID).set({
      userId: USER_MOD_UID,
      username: "Mod",
      banned: true,
      reason: "Self",
      bannedBy: "usermod@example.com",
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Active timed ban blocks Alice, expired ban automatically allows Alice again
  await assertSucceeds(
    userModDb.collection("user_bans").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "AliceArtica",
      banned: true,
      sanctionLevel: "HIGH",
      blockAppAccess: true,
      blockComments: true,
      hidePublicProfile: false,
      blockPointEarning: false,
      blockStoreAccess: false,
      reason: "Suspensión temporal",
      bannedBy: "usermod@example.com",
      expiresAtMs: Date.now() + 3600000,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Intentando editar bloqueada",
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );
  // Once expiresAtMs is in the past, Alice is no longer blocked
  await assertSucceeds(
    userModDb.collection("user_bans").doc(ALICE_UID).update({
      expiresAtMs: Date.now() - 10000,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Ya expiró la suspensión",
      updatedAtMs: Date.now(),
      updatedAt: pastDate(50),
    })
  );

  // Audit logs: admins can create & read, never spoof actorUid, never update/delete
  const logPayload = {
    logId: "log_001",
    actorUid: USER_MOD_UID,
    actorEmail: "usermod@example.com",
    action: "USER_BAN",
    targetId: ALICE_UID,
    summary: "Suspensión temporal aplicada",
    createdAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(aliceDb.collection("admin_audit_logs").doc("log_001").set(logPayload));
  await assertFails(aliceDb.collection("admin_audit_logs").get());
  await assertFails(
    userModDb.collection("admin_audit_logs").doc("log_001").set({
      ...logPayload,
      actorUid: "admin_uid_001",
    })
  );
  await assertSucceeds(userModDb.collection("admin_audit_logs").doc("log_001").set(logPayload));
  await assertSucceeds(superAdminDb.collection("admin_audit_logs").get());
  await assertFails(
    superAdminDb.collection("admin_audit_logs").doc("log_001").update({
      summary: "Editado",
      updatedAt: pastDate(50),
    })
  );
  await assertFails(superAdminDb.collection("admin_audit_logs").doc("log_001").delete());
});

test("PublicUserProfile & StoreCosmeticItem: placementConfig, bannerAudio, and custom frame media validation", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const superAdminDb = testEnv
    .authenticatedContext("admin_uid_media", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  const validPlacement = {
    profileScale: 1.75,
    profileOffsetX: -0.42,
    profileOffsetY: 0.38,
    bannerAlignX: 0.2,
    bannerAlignY: -0.3,
    bannerZoom: 2.1,
    commentScale: 0.65,
    commentOffsetX: 0.40,
    commentOffsetY: -0.35,
    commentBannerAlignX: 0.0,
    commentBannerAlignY: 0.1,
    commentBannerZoom: 2.0,
  };
  const validAudio = {
    sourceType: "DATA_URI",
    audioValue: "data:audio/mpeg;base64,SUQzAw==",
    title: "Theme Aura",
    mimeType: "audio/mpeg",
    volume: 0.8,
    loop: true,
  };

  // Alice can store frameMediaType, frameMediaValue, placementConfig, and bannerAudio on her public profile
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      ...validPublicProfilePayload(ALICE_UID),
      frameScale: 1.75,
      frameMediaType: "DATA_URI",
      frameMediaValue: "data:image/png;base64,iVBORw0KGgo=",
      placementConfig: validPlacement,
      bannerAudio: validAudio,
    })
  );

  // Out-of-bounds placementConfig scale or oversized bannerAudio volume must be rejected
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      placementConfig: { ...validPlacement, commentScale: 2.5 },
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bannerAudio: { ...validAudio, volume: 1.9 },
      updatedAtMs: Date.now(),
      updatedAt: pastDate(200),
    })
  );

  // Admin can publish banner/frame store items with placementConfig and bannerAudio
  await assertSucceeds(
    superAdminDb.collection("store_cosmetics").doc("banner_sound_01").set({
      itemId: "banner_sound_01",
      category: "BANNER",
      title: "Noche con Música",
      description: "Banner importado con pista ambiental.",
      rarity: "LIMITED",
      pricePoints: 350,
      mediaType: "DATA_URI",
      mediaValue: "data:image/jpeg;base64,/9j/4AAQ",
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: validAudio,
      active: true,
      featured: true,
      createdBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Regular user still cannot publish store_cosmetics
  await assertFails(
    aliceDb.collection("store_cosmetics").doc("banner_hacker_01").set({
      itemId: "banner_hacker_01",
      category: "BANNER",
      title: "Hack",
      description: "No permitido",
      rarity: "ESSENTIAL",
      pricePoints: 0,
      mediaType: "PRESET",
      mediaValue: "banner_aurora_sky",
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: validAudio,
      active: true,
      featured: false,
      createdBy: ALICE_UID,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can publish WebM video banner up to 380,000 chars
  const validWebmBanner = "data:video/webm;base64," + "A".repeat(280000);
  await assertSucceeds(
    superAdminDb.collection("store_cosmetics").doc("banner_webm_01").set({
      itemId: "banner_webm_01",
      category: "BANNER",
      title: "Banner WebM",
      description: "Banner de video WebM comprimido (<=10s).",
      rarity: "LIMITED",
      pricePoints: 420,
      mediaType: "DATA_URI",
      mediaValue: validWebmBanner,
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: {
        sourceType: "NONE",
        audioValue: "",
        title: "",
        mimeType: "",
        volume: 0.72,
        loop: true,
      },
      active: true,
      featured: true,
      createdBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can publish a combined BUNDLE (Avatar + Banner + Frame) within 700,000 combined chars
  const validBundleConfig = {
    includeAvatar: true,
    avatarType: "HTTPS_URL",
    avatarValue: "https://example.com/avatar.png",
    includeBanner: true,
    bannerType: "HTTPS_URL",
    bannerValue: "https://example.com/banner.webm",
    bannerAudio: {
      sourceType: "NONE",
      audioValue: "",
      title: "",
      mimeType: "",
      volume: 0.72,
      loop: true,
    },
    includeFrame: true,
    frameMediaType: "PRESET",
    frameMediaValue: "",
    frameConfig: validFrameConfig(),
    placementConfig: validPlacement,
  };
  await assertSucceeds(
    superAdminDb.collection("store_cosmetics").doc("bundle_combo_01").set({
      itemId: "bundle_combo_01",
      category: "BUNDLE",
      title: "Combo Nocturno",
      description: "Banner, avatar y marco en un solo paquete.",
      rarity: "LIMITED",
      pricePoints: 500,
      mediaType: "PRESET",
      mediaValue: "",
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: {
        sourceType: "NONE",
        audioValue: "",
        title: "",
        mimeType: "",
        volume: 0.72,
        loop: true,
      },
      bundleConfig: validBundleConfig,
      active: true,
      featured: true,
      createdBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // BUNDLE without bundleConfig or with oversized combined media (> 700,000 chars) is rejected
  await assertFails(
    superAdminDb.collection("store_cosmetics").doc("bundle_missing_cfg").set({
      itemId: "bundle_missing_cfg",
      category: "BUNDLE",
      title: "Combo Incompleto",
      description: "Sin configuración de paquete.",
      rarity: "LIMITED",
      pricePoints: 300,
      mediaType: "PRESET",
      mediaValue: "",
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: {
        sourceType: "NONE",
        audioValue: "",
        title: "",
        mimeType: "",
        volume: 0.72,
        loop: true,
      },
      active: true,
      featured: false,
      createdBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    superAdminDb.collection("store_cosmetics").doc("bundle_too_big").set({
      itemId: "bundle_too_big",
      category: "BUNDLE",
      title: "Combo Enorme",
      description: "Excede el límite combinado.",
      rarity: "LIMITED",
      pricePoints: 300,
      mediaType: "PRESET",
      mediaValue: "",
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: {
        sourceType: "NONE",
        audioValue: "",
        title: "",
        mimeType: "",
        volume: 0.72,
        loop: true,
      },
      bundleConfig: {
        ...validBundleConfig,
        avatarType: "DATA_URI",
        avatarValue: "data:image/png;base64," + "A".repeat(360000),
        bannerType: "DATA_URI",
        bannerValue: "data:video/webm;base64," + "B".repeat(360000),
      },
      active: true,
      featured: false,
      createdBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Regular user cannot publish BUNDLE
  await assertFails(
    aliceDb.collection("store_cosmetics").doc("bundle_hacker_01").set({
      itemId: "bundle_hacker_01",
      category: "BUNDLE",
      title: "Hack Combo",
      description: "No permitido.",
      rarity: "ESSENTIAL",
      pricePoints: 0,
      mediaType: "PRESET",
      mediaValue: "",
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: {
        sourceType: "NONE",
        audioValue: "",
        title: "",
        mimeType: "",
        volume: 0.72,
        loop: true,
      },
      bundleConfig: validBundleConfig,
      active: true,
      featured: false,
      createdBy: ALICE_UID,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Oversized store mediaValue (> 380,000 chars) is rejected
  await assertFails(
    superAdminDb.collection("store_cosmetics").doc("banner_webm_too_big").set({
      itemId: "banner_webm_too_big",
      category: "BANNER",
      title: "Banner Enorme",
      description: "Excede el límite.",
      rarity: "LIMITED",
      pricePoints: 420,
      mediaType: "DATA_URI",
      mediaValue: "data:video/webm;base64," + "A".repeat(380000),
      frameConfig: validFrameConfig(),
      effectConfig: validEffectConfig(),
      placementConfig: validPlacement,
      bannerAudio: {
        sourceType: "NONE",
        audioValue: "",
        title: "",
        mimeType: "",
        volume: 0.72,
        loop: true,
      },
      active: true,
      featured: false,
      createdBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Profile owner can save WebM video banner <= 380,000 chars, and > 380,000 chars is rejected
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bannerType: "DATA_URI",
      bannerValue: validWebmBanner,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );

  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bannerType: "DATA_URI",
      bannerValue: "data:video/webm;base64," + "A".repeat(380000),
      updatedAtMs: Date.now(),
      updatedAt: pastDate(90),
    })
  );
});

test("episode_comments: public read, auth/anti-injection/rate-limit/ban enforcement, likes, replies, soft-delete, and reports", async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const modUid = "mod_uid_789";
  const modDb = testEnv.authenticatedContext(modUid, {
    email: "mod@example.com",
    email_verified: true,
  }).firestore();

  const makeComment = (overrides = {}) => {
    const now = pastDate(400);
    return {
      commentId: "cmt_root_01",
      episodeKey: "death-note_ep_1",
      slug: "death-note",
      episodeNumber: 1,
      parentCommentId: "",
      authorId: ALICE_UID,
      authorNameSnapshot: "Alice",
      authorHandleSnapshot: "alice_kori",
      body: "Excelente episodio inicial 🔥",
      spoiler: false,
      edited: false,
      deleted: false,
      likesCount: 0,
      repliesCount: 0,
      createdAtMs: Date.now(),
      createdAt: now,
      updatedAt: now,
      ...overrides,
    };
  };

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admin_roles").doc(modUid).set({
      userId: modUid,
      email: "mod@example.com",
      displayLabel: "Moderador",
      canManageCatalog: false,
      canManageEvents: false,
      canManageEconomy: false,
      canGrantRewards: false,
      canModerateUsers: true,
      active: true,
      grantedBy: "saoblood77@gmail.com",
      updatedAtMs: Date.now(),
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
  });

  // 1. Guest can read comments but cannot create
  await assertSucceeds(guestDb.collection("episode_comments").where("episodeKey", "==", "death-note_ep_1").get());
  await assertFails(
    guestDb.collection("episode_comments").doc("cmt_guest_01").set(makeComment({ commentId: "cmt_guest_01" }))
  );

  // 2. Authenticated user creating comment WITHOUT updating rate_limit fails
  await assertFails(
    aliceDb.collection("episode_comments").doc("cmt_root_01").set(makeComment())
  );

  // 3. Injection payload fails
  const badBatch = aliceDb.batch();
  const badTs = pastDate(400);
  badBatch.set(aliceDb.collection("comment_rate_limits").doc(ALICE_UID), {
    userId: ALICE_UID,
    lastPostedAt: badTs,
    updatedAt: badTs,
  });
  badBatch.set(aliceDb.collection("episode_comments").doc("cmt_xss_01"), makeComment({
    commentId: "cmt_xss_01",
    body: "<script>alert(1)</script>",
  }));
  await assertFails(badBatch.commit());

  // 4. Valid comment WITH rate_limit succeeds
  const createBatch = aliceDb.batch();
  const validTs = pastDate(400);
  createBatch.set(aliceDb.collection("comment_rate_limits").doc(ALICE_UID), {
    userId: ALICE_UID,
    lastPostedAt: validTs,
    updatedAt: validTs,
  });
  createBatch.set(aliceDb.collection("episode_comments").doc("cmt_root_01"), makeComment({
    createdAt: validTs,
    updatedAt: validTs,
  }));
  await assertSucceeds(createBatch.commit());

  // 5. Posting again immediately (<10s cooldown) fails
  const spamBatch = aliceDb.batch();
  const spamTs = pastDate(200);
  spamBatch.update(aliceDb.collection("comment_rate_limits").doc(ALICE_UID), {
    userId: ALICE_UID,
    lastPostedAt: spamTs,
    updatedAt: spamTs,
  });
  spamBatch.set(aliceDb.collection("episode_comments").doc("cmt_spam_02"), makeComment({
    commentId: "cmt_spam_02",
    createdAt: spamTs,
    updatedAt: spamTs,
  }));
  await assertFails(spamBatch.commit());

  // 6. Bob cannot edit Alice's comment
  await assertFails(
    bobDb.collection("episode_comments").doc("cmt_root_01").update({
      body: "Secuestro",
      edited: true,
      updatedAt: pastDate(100),
    })
  );

  // 7. Alice can edit her own comment with safe text + spoiler
  await assertSucceeds(
    aliceDb.collection("episode_comments").doc("cmt_root_01").update({
      body: "Editado con cuidado ⚠️",
      spoiler: true,
      edited: true,
      updatedAt: pastDate(100),
    })
  );

  // 8. Bob cannot increment likesCount without creating his like doc
  await assertFails(
    bobDb.collection("episode_comments").doc("cmt_root_01").update({
      likesCount: 1,
      updatedAt: pastDate(100),
    })
  );

  // 9. Bob can atomically like Alice's comment
  const likeBatch = bobDb.batch();
  likeBatch.set(
    bobDb.collection("episode_comments").doc("cmt_root_01").collection("likes").doc(BOB_UID),
    { userId: BOB_UID, createdAt: pastDate(100) }
  );
  likeBatch.update(bobDb.collection("episode_comments").doc("cmt_root_01"), {
    likesCount: 1,
    updatedAt: pastDate(100),
  });
  await assertSucceeds(likeBatch.commit());

  // Bob cannot list likes subcollection, can get his own like doc
  await assertFails(bobDb.collection("episode_comments").doc("cmt_root_01").collection("likes").get());
  await assertSucceeds(
    bobDb.collection("episode_comments").doc("cmt_root_01").collection("likes").doc(BOB_UID).get()
  );

  // 10. Bob can atomically remove his own like and decrement the counter.
  const unlikeBatch = bobDb.batch();
  unlikeBatch.delete(
    bobDb.collection("episode_comments").doc("cmt_root_01").collection("likes").doc(BOB_UID)
  );
  unlikeBatch.update(bobDb.collection("episode_comments").doc("cmt_root_01"), {
    likesCount: 0,
    updatedAt: pastDate(100),
  });
  await assertSucceeds(unlikeBatch.commit());

  // 11. Bob can post a 1-level reply referencing cmt_root_01
  const replyTs = pastDate(300);
  const replyBatch = bobDb.batch();
  replyBatch.set(bobDb.collection("comment_rate_limits").doc(BOB_UID), {
    userId: BOB_UID,
    lastPostedAt: replyTs,
    updatedAt: replyTs,
  });
  replyBatch.set(bobDb.collection("episode_comments").doc("cmt_reply_01"), makeComment({
    commentId: "cmt_reply_01",
    parentCommentId: "cmt_root_01",
    authorId: BOB_UID,
    authorNameSnapshot: "Bob",
    authorHandleSnapshot: "bob_anime",
    body: "Totalmente de acuerdo 🙌",
    createdAt: replyTs,
    updatedAt: replyTs,
  }));
  replyBatch.update(bobDb.collection("episode_comments").doc("cmt_root_01"), {
    repliesCount: 1,
    lastReplyId: "cmt_reply_01",
    updatedAt: replyTs,
  });
  await assertSucceeds(replyBatch.commit());

  // 11. Nested reply to a reply (depth 2) must fail
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("comment_rate_limits").doc(ALICE_UID).update({
      lastPostedAt: pastDate(20000),
      updatedAt: pastDate(20000),
    });
  });
  const nestedBatch = aliceDb.batch();
  const nestedTs = pastDate(200);
  nestedBatch.update(aliceDb.collection("comment_rate_limits").doc(ALICE_UID), {
    userId: ALICE_UID,
    lastPostedAt: nestedTs,
    updatedAt: nestedTs,
  });
  nestedBatch.set(aliceDb.collection("episode_comments").doc("cmt_reply_02"), makeComment({
    commentId: "cmt_reply_02",
    parentCommentId: "cmt_reply_01",
    body: "Anidado prohibido",
    createdAt: nestedTs,
    updatedAt: nestedTs,
  }));
  await assertFails(nestedBatch.commit());

  // 12. Banned user cannot comment
  const bannedUid = "banned_uid_999";
  const bannedDb = testEnv.authenticatedContext(bannedUid, {
    email: "banned@example.com",
    email_verified: true,
  }).firestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("user_bans").doc(bannedUid).set({
      userId: bannedUid,
      username: "Banned",
      banned: true,
      reason: "Spam",
      bannedBy: modUid,
      expiresAtMs: 0,
      updatedAtMs: Date.now(),
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
  });
  const bannedBatch = bannedDb.batch();
  const bannedTs = pastDate(200);
  bannedBatch.set(bannedDb.collection("comment_rate_limits").doc(bannedUid), {
    userId: bannedUid,
    lastPostedAt: bannedTs,
    updatedAt: bannedTs,
  });
  bannedBatch.set(bannedDb.collection("episode_comments").doc("cmt_banned_01"), makeComment({
    commentId: "cmt_banned_01",
    authorId: bannedUid,
    createdAt: bannedTs,
    updatedAt: bannedTs,
  }));
  await assertFails(bannedBatch.commit());

  // 13. Reports: deterministic ID, reporter can create, only moderators can list
  const reportId = `cmt_root_01_${BOB_UID}`;
  await assertSucceeds(
    bobDb.collection("comment_reports").doc(reportId).set({
      reportId,
      commentId: "cmt_root_01",
      episodeKey: "death-note_ep_1",
      reporterId: BOB_UID,
      reason: "SPOILER",
      details: "Spoiler sin etiqueta",
      status: "OPEN",
      createdAtMs: Date.now(),
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );
  await assertFails(bobDb.collection("comment_reports").get());
  await assertSucceeds(modDb.collection("comment_reports").get());

  // 14. Moderator can soft-delete root comment; regular non-author cannot
  await assertFails(
    bobDb.collection("episode_comments").doc("cmt_root_01").update({
      body: "",
      spoiler: false,
      deleted: true,
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    modDb.collection("episode_comments").doc("cmt_root_01").update({
      body: "",
      spoiler: false,
      deleted: true,
      updatedAt: pastDate(100),
    })
  );
});

test("public_profiles: full 40-field Android payload create, update, atomic handle rename, and invalid field rejection", async () => {
  const uid = "full_profile_uid_01";
  const db = testEnv.authenticatedContext(uid, {
    email: "user@example.com",
    email_verified: true,
  }).firestore();
  const ts = pastDate(500);
  const fullPayload = {
    userId: uid,
    username: "Explorador",
    handle: "explorador_01",
    handleLower: "explorador_01",
    usernameLower: "explorador",
    bio: "Fanático del anime clásico y ciencia ficción.",
    currentStatus: "Viendo episodios nuevos",
    avatarType: "PRESET",
    avatarValue: "avatar_default",
    bannerType: "PRESET",
    bannerValue: "banner_default",
    bannerAlignX: 0.0,
    bannerAlignY: 0.0,
    frameScale: 1.0,
    showPublicLibrary: true,
    visibleStatuses: ["WATCHING", "PLAN_TO_WATCH", "COMPLETED"],
    badges: ["Coleccionista", "Explorador"],
    pinnedFavorites: [
      { slug: "one-piece", title: "One Piece", posterUrl: "https://example.com/p.jpg", categoryName: "TV Anime", score: 8.7 },
    ],
    genreStats: [
      { genre: "Acción", count: 5, percentage: 100 },
    ],
    recentActivityTitle: "One Piece",
    recentActivityDetail: "Visto episodio 10",
    totalWatchMinutes: 240,
    activeFrame: {
      shape: "CIRCLE",
      strokeStyle: "ROTATING_GRADIENT",
      primaryColorHex: "#33C9FF",
      secondaryColorHex: "#7B4DFF",
      tertiaryColorHex: "#22D3EE",
      strokeWidthDp: 3.5,
      glowRadiusDp: 12.0,
      doubleRing: true,
      ornament: "NONE",
      speedMultiplier: 1.0,
    },
    activeEffect: {
      effectType: "ORBIT_HALO",
      accentColorHex: "#33C9FF",
      secondaryColorHex: "#7B4DFF",
      speedMultiplier: 1.0,
      intensity: 0.7,
    },
    bannerGradient: {
      enabled: false,
      style: "SOFT_FADE",
      topColorHex: "#060E1F",
      midColorHex: "#0A1A36",
      bottomColorHex: "#060B16",
      accentColorHex: "#38BDF8",
      coverage: 0.72,
      intensity: 0.92,
      patternScale: 1.0,
      animated: true,
      foregroundOverlay: false,
    },
    frameMediaType: "PRESET",
    frameMediaValue: "",
    placementConfig: {
      profileScale: 1.0,
      profileOffsetX: 0.0,
      profileOffsetY: 0.0,
      bannerAlignX: 0.0,
      bannerAlignY: 0.0,
      bannerZoom: 1.0,
      commentScale: 1.0,
      commentOffsetX: 0.0,
      commentOffsetY: 0.0,
      commentBannerAlignX: 0.0,
      commentBannerAlignY: 0.0,
      commentBannerZoom: 1.0,
    },
    bannerAudio: {
      sourceType: "NONE",
      audioValue: "",
      title: "",
      mimeType: "audio/mpeg",
      volume: 0.72,
      loop: true,
    },
    equippedAvatarId: "",
    equippedBannerId: "",
    equippedFrameId: "",
    equippedEffectId: "",
    savedCount: 1,
    watchingCount: 1,
    completedCount: 0,
    watchedEpisodesCount: 10,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  // Full 40-field CREATE must succeed without hitting the 1,000-expression limit
  await assertSucceeds(db.collection("public_profiles").doc(uid).set(fullPayload));

  // Full 38-field UPDATE changing every nested map simultaneously must succeed
  const fullUpdate = {
    ...fullPayload,
    bio: "Bio actualizada correctamente.",
    currentStatus: "Maratón nocturno",
    activeFrame: { ...fullPayload.activeFrame, primaryColorHex: "#FF33AA" },
    activeEffect: { ...fullPayload.activeEffect, intensity: 0.9 },
    bannerGradient: { ...fullPayload.bannerGradient, coverage: 0.85 },
    placementConfig: { ...fullPayload.placementConfig, profileScale: 1.15, bannerZoom: 1.25 },
    bannerAudio: { ...fullPayload.bannerAudio, volume: 0.5 },
    updatedAtMs: Date.now(),
    updatedAt: pastDate(200),
  };
  delete fullUpdate.userId;
  delete fullUpdate.createdAt;
  await assertSucceeds(db.collection("public_profiles").doc(uid).update(fullUpdate));

  // Atomic handle reservation + profile update batch (matching claimProfileAndHandle)
  const batch = db.batch();
  batch.set(db.collection("usernames").doc("explorador_nuevo"), {
    handle: "explorador_nuevo",
    handleLower: "explorador_nuevo",
    userId: uid,
    updatedAtMs: Date.now(),
    createdAt: pastDate(150),
    updatedAt: pastDate(150),
  });
  batch.update(db.collection("public_profiles").doc(uid), {
    ...fullUpdate,
    handle: "explorador_nuevo",
    handleLower: "explorador_nuevo",
    updatedAt: pastDate(150),
  });
  await assertSucceeds(batch.commit());

  // Invalid placementConfig and non-string bio must still be rejected
  await assertFails(
    db.collection("public_profiles").doc(uid).update({
      placementConfig: { ...fullUpdate.placementConfig, commentOffsetX: 0.9 },
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    db.collection("public_profiles").doc(uid).update({
      bio: ["not", "a", "string"],
      updatedAt: pastDate(100),
    })
  );
});





test("AdminIdentity: regular users cannot forge adminIdentity; Super Admin and canCustomizeIdentity admins can write validated style", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("super_admin_id", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const modUid = "mod_custom_id";
  const modDb = testEnv
    .authenticatedContext(modUid, {
      email: "mod@example.com",
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();

  const sampleIdentity = {
    enabled: true,
    isAdminIdentity: true,
    iconId: "crown_classic",
    iconPrimaryHex: "#F5B942",
    iconSecondaryHex: "#FFE082",
    iconUseGradient: true,
    iconContainer: "GLOW_HALO",
    iconScale: 1.12,
    iconAnimation: "SHIMMER_SWEEP",
    nameColorMode: "GRADIENT",
    namePrimaryHex: "#FFE082",
    nameSecondaryHex: "#F59E0B",
    nameGlowStrength: 0.25,
    nameBoldBoost: true,
    handleAccentHex: "#F5B942",
    handleHighlight: true,
    cardBorderStyle: "GOLD_METALLIC",
    cardBorderHex: "#F5B942",
    cardBorderSecondaryHex: "#FFE082",
    bannerVeilHex: "#F5B942",
    bannerVeilAlpha: 0.08,
    commentHeaderAccentHex: "#F5B942",
    staffTitle: "Fundador",
    staffTitleStyle: "METALLIC_OUTLINE",
    staffTitleHex: "#F5B942",
    presenceStyle: "PULSING_DOT",
    presenceColorHex: "#F5B942",
    presenceLabel: "Activo",
  };

  // Alice creates a normal profile and cannot forge adminIdentity
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      adminIdentity: sampleIdentity,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(100),
    })
  );

  // Super Admin grants delegated role with canCustomizeIdentity
  await assertSucceeds(
    adminDb.collection("admin_roles").doc(modUid).set({
      userId: modUid,
      email: "mod@example.com",
      displayLabel: "Curador",
      canManageCatalog: false,
      canManageEvents: false,
      canManageEconomy: false,
      canGrantRewards: false,
      canModerateUsers: false,
      canCustomizeIdentity: true,
      active: true,
      grantedBy: ADMIN_EMAIL,
      updatedAtMs: Date.now(),
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Delegated admin creates own profile and updates own adminIdentity
  await assertSucceeds(
    modDb.collection("public_profiles").doc(modUid).set(validPublicProfilePayload(modUid))
  );
  await assertSucceeds(
    modDb.collection("public_profiles").doc(modUid).update({
      adminIdentity: { ...sampleIdentity, staffTitle: "Curador" },
      updatedAtMs: Date.now(),
      updatedAt: pastDate(90),
    })
  );

  // Delegated admin cannot modify someone else's adminIdentity
  await assertFails(
    modDb.collection("public_profiles").doc(ALICE_UID).update({
      adminIdentity: sampleIdentity,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(80),
    })
  );

  // Super Admin CAN customize another profile's adminIdentity
  await assertSucceeds(
    adminDb.collection("public_profiles").doc(modUid).update({
      adminIdentity: sampleIdentity,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(70),
    })
  );

  // Out-of-bounds staffTitle (> 20 chars) must fail
  await assertFails(
    adminDb.collection("public_profiles").doc(modUid).update({
      adminIdentity: { ...sampleIdentity, staffTitle: "Titulo Demasiado Largo Para Regla" },
      updatedAtMs: Date.now(),
      updatedAt: pastDate(60),
    })
  );

  // Full 40-field public_profiles doc updated ONLY with adminIdentity by Super Admin (self + other) and delegated admin
  const adminSelfUid = "super_admin_id";
  const buildFullProfile = (uid) => {
    const t = pastDate(500);
    return {
      userId: uid,
      username: "Admin Kori",
      handle: `admin_${uid.slice(0, 6).toLowerCase()}`,
      handleLower: `admin_${uid.slice(0, 6).toLowerCase()}`,
      usernameLower: "admin kori",
      bio: "Perfil completo con 40 campos.",
      currentStatus: "En línea",
      avatarType: "PRESET",
      avatarValue: "avatar_cyber_fox",
      bannerType: "PRESET",
      bannerValue: "banner_aurora_torii",
      bannerAlignX: 0.0,
      bannerAlignY: 0.0,
      frameScale: 1.0,
      showPublicLibrary: true,
      visibleStatuses: ["WATCHING", "COMPLETED", "PLAN_TO_WATCH"],
      badges: ["Coleccionista"],
      pinnedFavorites: [{ slug: "frieren", title: "Frieren", posterUrl: "https://example.com/p.jpg", categoryName: "TV Anime", score: 9.2 }],
      genreStats: [{ genre: "Fantasía", count: 5, percentage: 100 }],
      recentActivityTitle: "Frieren",
      recentActivityDetail: "Visto ep 1",
      totalWatchMinutes: 240,
      activeFrame: validFrameConfig(),
      activeEffect: validEffectConfig(),
      bannerGradient: validBannerGradientConfig(),
      frameMediaType: "PRESET",
      frameMediaValue: "",
      placementConfig: {
        profileScale: 1.0,
        profileOffsetX: 0.0,
        profileOffsetY: 0.0,
        bannerAlignX: 0.0,
        bannerAlignY: 0.0,
        bannerZoom: 1.0,
        commentScale: 1.0,
        commentOffsetX: 0.0,
        commentOffsetY: 0.0,
        commentBannerAlignX: 0.0,
        commentBannerAlignY: 0.0,
        commentBannerZoom: 1.0,
      },
      bannerAudio: {
        sourceType: "NONE",
        audioValue: "",
        title: "",
        mimeType: "audio/mpeg",
        volume: 0.72,
        loop: true,
      },
      equippedAvatarId: "",
      equippedBannerId: "",
      equippedFrameId: "",
      equippedEffectId: "",
      savedCount: 1,
      watchingCount: 1,
      completedCount: 0,
      watchedEpisodesCount: 10,
      updatedAtMs: Date.now(),
      createdAt: t,
      updatedAt: t,
    };
  };

  await assertSucceeds(adminDb.collection("public_profiles").doc(adminSelfUid).set(buildFullProfile(adminSelfUid)));
  await assertSucceeds(
    adminDb.collection("public_profiles").doc(adminSelfUid).update({
      adminIdentity: sampleIdentity,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(40),
    })
  );
  // Second update with existing adminIdentity already in doc
  await assertSucceeds(
    adminDb.collection("public_profiles").doc(adminSelfUid).update({
      adminIdentity: { ...sampleIdentity, iconId: "torii", staffTitle: "Admin" },
      updatedAtMs: Date.now(),
      updatedAt: pastDate(30),
    })
  );

  // Full 40-field regular user cannot touch adminIdentity
  const fullAliceUid = "alice_full_id";
  const fullAliceDb = testEnv
    .authenticatedContext(fullAliceUid, { email: "alice2@example.com", email_verified: true })
    .firestore();
  await assertSucceeds(fullAliceDb.collection("public_profiles").doc(fullAliceUid).set(buildFullProfile(fullAliceUid)));
  await assertFails(
    fullAliceDb.collection("public_profiles").doc(fullAliceUid).update({
      adminIdentity: sampleIdentity,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(20),
    })
  );
  // Super Admin can customize full 40-field profile of another user
  await assertSucceeds(
    adminDb.collection("public_profiles").doc(fullAliceUid).update({
      adminIdentity: sampleIdentity,
      updatedAtMs: Date.now(),
      updatedAt: pastDate(10),
    })
  );
});

test("Hardened admin rules: reports, templates, warnings, redeem codes, alerts, caps, and wallet reads", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("super_admin_id", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const repUid = "reports_admin_uid";
  const repDb = testEnv
    .authenticatedContext(repUid, { email: "reports@example.com", email_verified: true })
    .firestore();
  const rewUid = "rewards_admin_uid";
  const rewDb = testEnv
    .authenticatedContext(rewUid, { email: "rewards@example.com", email_verified: true })
    .firestore();
  const audUid = "audit_admin_uid";
  const audDb = testEnv
    .authenticatedContext(audUid, { email: "audit@example.com", email_verified: true })
    .firestore();
  const now = pastDate(100);
  const nowMs = Date.now() - 100;

  // Seed delegated roles and economy cap
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("app_config").doc("economy").set({
      docId: "economy",
      welcomeBonus: 120,
      pointsPerEpisode: 20,
      pointsPerCompletedTitle: 60,
      pointsPerSavedTitle: 10,
      dailyEarnedCap: 400,
      delegatedMaxSingleGift: 500,
      globalMultiplier: 1.5,
      multiplierActive: true,
      pointsPerComment: 5,
      dailyCommentRewardCap: 50,
      streak3DayBonus: 40,
      streak7DayBonus: 120,
      minWatchMinutesForReward: 5,
      handleChangeCost: 200,
      updatedBy: ADMIN_EMAIL,
      updatedAtMs: nowMs,
      createdAt: now,
      updatedAt: now,
    });
    const baseRole = {
      canManageCatalog: false,
      canManageEvents: false,
      canManageEconomy: false,
      canGrantRewards: false,
      canModerateUsers: false,
      canManageReports: false,
      canCustomizeIdentity: false,
      canViewAuditLogs: false,
      active: true,
      grantedBy: ADMIN_EMAIL,
      updatedAtMs: nowMs,
      createdAt: now,
      updatedAt: now,
    };
    await db.collection("admin_roles").doc(repUid).set({
      ...baseRole, userId: repUid, email: "reports@example.com", displayLabel: "Reportes", canManageReports: true,
    });
    await db.collection("admin_roles").doc(rewUid).set({
      ...baseRole, userId: rewUid, email: "rewards@example.com", displayLabel: "Recompensas", canGrantRewards: true,
    });
    await db.collection("admin_roles").doc(audUid).set({
      ...baseRole, userId: audUid, email: "audit@example.com", displayLabel: "Auditoria", canViewAuditLogs: true,
    });
    await db.collection("users").doc(ALICE_UID).collection("store_wallet").doc("state").set({
      userId: ALICE_UID, ownedItemIds: ["item_a"], spentPoints: 100, updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    });
    await db.collection("users").doc(ALICE_UID).collection("point_claims").doc("state").set({
      userId: ALICE_UID,
      claimedEpisodeKeys: ["ep_1"],
      claimedCompletedSlugs: [],
      claimedSavedSlugs: [],
      dailyDateKey: "2026-12-18",
      dailyEarnedPoints: 20,
      lifetimeEarnedPoints: 120,
      updatedAtMs: nowMs,
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. Authorized admin can read wallet & point_claims; Bob cannot
  await assertSucceeds(rewDb.collection("users").doc(ALICE_UID).collection("store_wallet").doc("state").get());
  await assertSucceeds(rewDb.collection("users").doc(ALICE_UID).collection("point_claims").doc("state").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("store_wallet").doc("state").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("point_claims").doc("state").get());

  // 2. Delegated rewards admin cannot self-gift or exceed delegatedMaxSingleGift (500)
  await assertFails(
    rewDb.collection("admin_grants").doc(rewUid).set({
      userId: rewUid, bonusPoints: 100, giftedItemIds: [], lastGiftNote: "self",
      updatedBy: "rewards@example.com", updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertFails(
    rewDb.collection("admin_grants").doc(ALICE_UID).set({
      userId: ALICE_UID, bonusPoints: 800, giftedItemIds: [], lastGiftNote: "too big",
      updatedBy: "rewards@example.com", updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(
    rewDb.collection("admin_grants").doc(ALICE_UID).set({
      userId: ALICE_UID, bonusPoints: 300, giftedItemIds: [], lastGiftNote: "ok",
      updatedBy: "rewards@example.com", updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  // Spoofed updatedBy fails
  await assertFails(
    rewDb.collection("admin_grants").doc(BOB_UID).set({
      userId: BOB_UID, bonusPoints: 100, giftedItemIds: [], lastGiftNote: "spoof",
      updatedBy: ADMIN_EMAIL, updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );

  // 3. Audit log read gated by canViewAuditLogs; actorEmail spoofing and future timestamps denied
  await assertSucceeds(
    rewDb.collection("admin_audit_logs").doc("log_valid_01").set({
      logId: "log_valid_01", actorUid: rewUid, actorEmail: "rewards@example.com",
      action: "GRANT_COINS", targetId: ALICE_UID, summary: "+300 puntos",
      createdAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertFails(rewDb.collection("admin_audit_logs").doc("log_valid_01").get());
  await assertSucceeds(audDb.collection("admin_audit_logs").doc("log_valid_01").get());
  await assertFails(
    rewDb.collection("admin_audit_logs").doc("log_future_01").set({
      logId: "log_future_01", actorUid: rewUid, actorEmail: "rewards@example.com",
      action: "GRANT_COINS", targetId: ALICE_UID, summary: "future",
      createdAtMs: Date.now() + 86400000, createdAt: now, updatedAt: now,
    })
  );

  // 4. Unified moderation_reports
  await assertSucceeds(
    aliceDb.collection("moderation_reports").doc("rep_ep_01").set({
      reportId: "rep_ep_01", reportType: "EPISODE", targetId: "naruto_ep_1",
      targetLabel: "Naruto Ep 1", episodeKey: "naruto_ep_1", serverName: "Servidor A",
      reporterId: ALICE_UID, reporterHandle: "alice_test", reason: "BROKEN_LINK",
      details: "El video no carga.", priority: "NORMAL", status: "OPEN",
      createdAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("moderation_reports").doc("rep_ep_01").get());
  await assertSucceeds(repDb.collection("moderation_reports").doc("rep_ep_01").get());
  await assertSucceeds(
    repDb.collection("moderation_reports").doc("rep_ep_01").update({
      status: "RESOLVED", priority: "HIGH", resolutionNote: "Reemplazado",
      resolvedBy: "reports@example.com", resolvedAtMs: nowMs, updatedAt: now,
    })
  );

  // 5. Role templates (Super Admin only)
  await assertFails(
    repDb.collection("admin_role_templates").doc("tpl_mod").set({
      templateId: "tpl_mod", name: "Mod Base", description: "Moderacion", accentColorHex: "#7C8BFF",
      canManageCatalog: false, canManageEvents: false, canManageEconomy: false,
      canGrantRewards: false, canModerateUsers: true, canManageReports: true,
      canCustomizeIdentity: false, canViewAuditLogs: false,
      updatedBy: "reports@example.com", updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("admin_role_templates").doc("tpl_mod").set({
      templateId: "tpl_mod", name: "Mod Base", description: "Moderacion", accentColorHex: "#7C8BFF",
      canManageCatalog: false, canManageEvents: false, canManageEconomy: false,
      canGrantRewards: false, canModerateUsers: true, canManageReports: true,
      canCustomizeIdentity: false, canViewAuditLogs: false,
      updatedBy: ADMIN_EMAIL, updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );

  // 6. User warnings & internal notes (delegate cannot read internal notes or warn staff)
  await assertSucceeds(
    adminDb.collection("user_warnings").doc("warn_01").set({
      warningId: "warn_01", targetUserId: ALICE_UID, kind: "WARNING", severity: "NORMAL",
      message: "Evita spoilers sin etiqueta.", createdBy: ADMIN_EMAIL, active: true,
      createdAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("user_warnings").doc("note_01").set({
      warningId: "note_01", targetUserId: ALICE_UID, kind: "INTERNAL_NOTE", severity: "LOW",
      message: "Revisado por reporte.", createdBy: ADMIN_EMAIL, active: true,
      createdAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("user_warnings").doc("warn_01").get());
  await assertFails(aliceDb.collection("user_warnings").doc("note_01").get());

  // 7. Redeem codes atomic single-use transaction & double-use denial
  await assertSucceeds(
    rewDb.collection("redeem_codes").doc("KORI2026").set({
      code: "KORI2026", label: "Codigo Lanzamiento", bonusPoints: 150, itemIds: ["item_gift_1"],
      maxUses: 5, usedCount: 0, expiresAtMs: 0, active: true,
      createdBy: "rewards@example.com", updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  const redeemBatch = aliceDb.batch();
  redeemBatch.set(aliceDb.collection("code_redemptions").doc(`KORI2026_${ALICE_UID}`), {
    redemptionId: `KORI2026_${ALICE_UID}`, code: "KORI2026", userId: ALICE_UID, userHandle: "alice",
    bonusPoints: 150, itemIds: ["item_gift_1"], redeemedAtMs: nowMs, createdAt: now, updatedAt: now,
  });
  redeemBatch.update(aliceDb.collection("redeem_codes").doc("KORI2026"), {
    usedCount: 1, updatedAt: now,
  });
  await assertSucceeds(redeemBatch.commit());
  // Double redemption fails
  const dupBatch = aliceDb.batch();
  dupBatch.set(aliceDb.collection("code_redemptions").doc(`KORI2026_${ALICE_UID}`), {
    redemptionId: `KORI2026_${ALICE_UID}`, code: "KORI2026", userId: ALICE_UID,
    bonusPoints: 150, itemIds: ["item_gift_1"], redeemedAtMs: nowMs, createdAt: now, updatedAt: now,
  });
  dupBatch.update(aliceDb.collection("redeem_codes").doc("KORI2026"), {
    usedCount: 2, updatedAt: now,
  });
  await assertFails(dupBatch.commit());
  // Fake bonus points fail
  const fakeBatch = bobDb.batch();
  fakeBatch.set(bobDb.collection("code_redemptions").doc(`KORI2026_${BOB_UID}`), {
    redemptionId: `KORI2026_${BOB_UID}`, code: "KORI2026", userId: BOB_UID,
    bonusPoints: 99999, itemIds: ["item_gift_1"], redeemedAtMs: nowMs, createdAt: now, updatedAt: now,
  });
  fakeBatch.update(bobDb.collection("redeem_codes").doc("KORI2026"), {
    usedCount: 2, updatedAt: now,
  });
  await assertFails(fakeBatch.commit());

  // 8. Reserved handle and reserved staff badge on public_profiles
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID, username: "Alice", handle: "admin", handleLower: "admin",
      bio: "", avatarType: "PRESET", avatarValue: "neon", bannerType: "PRESET", bannerValue: "aurora",
      frameScale: 1.0, showPublicLibrary: true, visibleStatuses: [], badges: [],
      activeFrame: validFrameConfig(), activeEffect: validEffectConfig(),
      savedCount: 0, watchingCount: 0, completedCount: 0, watchedEpisodesCount: 0,
      updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID, username: "Alice", handle: "alice_clean_1", handleLower: "alice_clean_1",
      bio: "", avatarType: "PRESET", avatarValue: "neon", bannerType: "PRESET", bannerValue: "aurora",
      frameScale: 1.0, showPublicLibrary: true, visibleStatuses: [], badges: ["Staff"],
      activeFrame: validFrameConfig(), activeEffect: validEffectConfig(),
      savedCount: 0, watchingCount: 0, completedCount: 0, watchedEpisodesCount: 0,
      updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );

  // 9. Security alerts gated by canViewAuditLogs
  await assertSucceeds(
    rewDb.collection("admin_security_alerts").doc("alert_01").set({
      alertId: "alert_01", category: "GIFT_SPIKE", severity: "WARNING",
      title: "Regalo elevado", summary: "Se otorgaron puntos altos.", actorUid: rewUid,
      targetId: ALICE_UID, acknowledged: false, createdAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertFails(rewDb.collection("admin_security_alerts").doc("alert_01").get());
  await assertSucceeds(audDb.collection("admin_security_alerts").doc("alert_01").get());
  await assertSucceeds(
    audDb.collection("admin_security_alerts").doc("alert_01").update({
      acknowledged: true, acknowledgedBy: "audit@example.com", acknowledgedAtMs: nowMs, updatedAt: now,
    })
  );
});

test("Hierarchy & 3-Tier Sanctions & PenaltyPoints: enforce rank levels, granular flags, and bounded penalties", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const superAdminUid = "sa_hier_uid";
  const adminRoleUid = "admin_lvl80_uid";
  const modRoleUid = "mod_lvl50_uid";
  const supportRoleUid = "support_lvl20_uid";
  const peerModUid = "mod_lvl50_peer_uid";
  const regularUid = "regular_hier_uid";

  const superAdminDb = testEnv.authenticatedContext(superAdminUid, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const adminLvlDb = testEnv.authenticatedContext(adminRoleUid, { email: "admin80@example.com", email_verified: true }).firestore();
  const modLvlDb = testEnv.authenticatedContext(modRoleUid, { email: "mod50@example.com", email_verified: true }).firestore();
  const peerModDb = testEnv.authenticatedContext(peerModUid, { email: "mod50peer@example.com", email_verified: true }).firestore();
  const supportDb = testEnv.authenticatedContext(supportRoleUid, { email: "support20@example.com", email_verified: true }).firestore();
  const userDb = testEnv.authenticatedContext(regularUid, { email: "user@example.com", email_verified: true }).firestore();

  const now = pastDate(5000);
  const nowMs = Date.now();

  const baseRole = (uid, email, label, level) => ({
    userId: uid,
    email,
    displayLabel: label,
    roleLevel: level,
    canManageCatalog: false,
    canManageEvents: false,
    canManageEconomy: false,
    canGrantRewards: false,
    canModerateUsers: true,
    canManageReports: true,
    canCustomizeIdentity: false,
    canViewAuditLogs: false,
    active: true,
    grantedBy: ADMIN_EMAIL,
    updatedAtMs: nowMs,
    createdAt: now,
    updatedAt: now,
  });

  // Super Admin provisions Admin (80), Mod (50), Peer Mod (50), Support (20) and own protected profile
  await assertSucceeds(
    superAdminDb.collection("public_profiles").doc(superAdminUid).set({
      ...validPublicProfilePayload(superAdminUid),
      adminIdentity: {
        enabled: true,
        isAdminIdentity: true,
        iconId: "crown_classic",
        iconPrimaryHex: "#F5B942",
        iconSecondaryHex: "#FFE082",
        iconUseGradient: true,
        iconContainer: "GLOW_HALO",
        iconScale: 1.12,
        iconAnimation: "SHIMMER_SWEEP",
        nameColorMode: "GRADIENT",
        namePrimaryHex: "#FFE082",
        nameSecondaryHex: "#F59E0B",
        nameGlowStrength: 0.25,
        nameBoldBoost: true,
        handleAccentHex: "#F5B942",
        handleHighlight: true,
        cardBorderStyle: "GOLD_METALLIC",
        cardBorderHex: "#F5B942",
        cardBorderSecondaryHex: "#FFE082",
        bannerVeilHex: "#F5B942",
        bannerVeilAlpha: 0.08,
        commentHeaderAccentHex: "#F5B942",
        staffTitle: "Super Admin",
        staffTitleStyle: "METALLIC_OUTLINE",
        staffTitleHex: "#F5B942",
        presenceStyle: "PULSING_DOT",
        presenceColorHex: "#F5B942",
        presenceLabel: "Activo",
      },
    })
  );
  await assertSucceeds(superAdminDb.collection("admin_roles").doc(adminRoleUid).set(baseRole(adminRoleUid, "admin80@example.com", "Admin", 80)));
  await assertSucceeds(superAdminDb.collection("admin_roles").doc(modRoleUid).set(baseRole(modRoleUid, "mod50@example.com", "Moderador", 50)));
  await assertSucceeds(superAdminDb.collection("admin_roles").doc(peerModUid).set(baseRole(peerModUid, "mod50peer@example.com", "Moderador 2", 50)));
  await assertSucceeds(superAdminDb.collection("admin_roles").doc(supportRoleUid).set(baseRole(supportRoleUid, "support20@example.com", "Soporte", 20)));

  // Admin (80) cannot escalate self or write admin_roles
  await assertFails(adminLvlDb.collection("admin_roles").doc(supportRoleUid).update({ roleLevel: 80, updatedAt: now }));

  // Hierarchy checks: cannot sanction equal or higher rank; can sanction strictly lower rank
  const sampleBan = (uid, by, tier, flags) => ({
    userId: uid,
    username: "TestUser",
    banned: true,
    sanctionLevel: tier,
    blockAppAccess: flags.app,
    blockComments: flags.comments,
    hidePublicProfile: flags.hide,
    blockPointEarning: flags.points,
    blockStoreAccess: flags.store,
    penaltyPoints: flags.penalty || 0,
    reason: "Prueba jerarquía",
    bannedBy: by,
    expiresAtMs: 0,
    updatedAtMs: nowMs,
    createdAt: now,
    updatedAt: now,
  });

  // Support (20) cannot sanction Mod (50) or Admin (80)
  await assertFails(supportDb.collection("user_bans").doc(modRoleUid).set(sampleBan(modRoleUid, "support20@example.com", "LOW", { app: false, comments: true, hide: false, points: false, store: false })));
  await assertFails(supportDb.collection("user_bans").doc(adminRoleUid).set(sampleBan(adminRoleUid, "support20@example.com", "HIGH", { app: true, comments: true, hide: true, points: true, store: true })));

  // Mod (50) cannot sanction Peer Mod (50) or Admin (80) or Super Admin (100)
  await assertFails(modLvlDb.collection("user_bans").doc(peerModUid).set(sampleBan(peerModUid, "mod50@example.com", "LOW", { app: false, comments: true, hide: false, points: false, store: false })));
  await assertFails(modLvlDb.collection("user_bans").doc(adminRoleUid).set(sampleBan(adminRoleUid, "mod50@example.com", "LOW", { app: false, comments: true, hide: false, points: false, store: false })));
  await assertFails(modLvlDb.collection("user_bans").doc(superAdminUid).set(sampleBan(superAdminUid, "mod50@example.com", "HIGH", { app: true, comments: true, hide: true, points: true, store: true })));

  // Admin (80) cannot sanction Super Admin (100), CAN sanction Mod (50)
  await assertFails(adminLvlDb.collection("user_bans").doc(superAdminUid).set(sampleBan(superAdminUid, "admin80@example.com", "LOW", { app: false, comments: true, hide: false, points: false, store: false })));
  await assertSucceeds(adminLvlDb.collection("user_bans").doc(modRoleUid).set(sampleBan(modRoleUid, "admin80@example.com", "LOW", { app: false, comments: true, hide: false, points: false, store: false })));

  // Regular user starts with valid profile, wallet, point claims
  await assertSucceeds(userDb.collection("public_profiles").doc(regularUid).set(validPublicProfilePayload(regularUid)));
  await assertSucceeds(
    userDb.collection("users").doc(regularUid).collection("store_wallet").doc("state").set({
      userId: regularUid,
      ownedItemIds: [],
      spentPoints: 0,
      updatedAtMs: nowMs,
      createdAt: now,
      updatedAt: now,
    })
  );

  // LOW sanction: blocks comments, allows store wallet and point claims and public profile
  await assertSucceeds(supportDb.collection("user_bans").doc(regularUid).set(sampleBan(regularUid, "support20@example.com", "LOW", { app: false, comments: true, hide: false, points: false, store: false })));
  await assertFails(
    userDb.collection("episode_comments").doc("c_blocked_low").set({
      commentId: "c_blocked_low", episodeKey: "ep_1", slug: "s", episodeNumber: 1,
      userId: regularUid, body: "No deberia pasar", parentId: "", replyToHandle: "",
      isSpoiler: false, likeCount: 0, deleted: false, createdAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(
    userDb.collection("users").doc(regularUid).collection("point_claims").doc("state").set({
      userId: regularUid, claimedEpisodeKeys: ["ep_1"], claimedCompletedSlugs: [], claimedSavedSlugs: [],
      dailyDateKey: "2026-12-19", dailyEarnedPoints: 10, lifetimeEarnedPoints: 10, updatedAtMs: nowMs, createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(
    userDb.collection("users").doc(regularUid).collection("store_wallet").doc("state").update({
      spentPoints: 10, updatedAtMs: nowMs + 1, updatedAt: pastDate(1000),
    })
  );

  // MEDIUM sanction: blocks comments, public profile, points, and store access
  await assertSucceeds(adminLvlDb.runTransaction(async (tx) => {
    tx.update(adminLvlDb.collection("user_bans").doc(regularUid), {
      sanctionLevel: "MEDIUM",
      blockAppAccess: false,
      blockComments: true,
      hidePublicProfile: true,
      blockPointEarning: true,
      blockStoreAccess: true,
      penaltyPoints: 250,
      reason: "Reincidencia",
      bannedBy: "admin80@example.com",
      updatedAtMs: nowMs + 2,
      updatedAt: pastDate(1000),
    });
    tx.update(adminLvlDb.collection("public_profiles").doc(regularUid), {
      publicVisible: false,
      updatedAtMs: nowMs + 2,
      updatedAt: pastDate(1000),
    });
  }));
  await assertFails(
    userDb.collection("users").doc(regularUid).collection("point_claims").doc("state").update({
      dailyDateKey: "2026-12-19", dailyEarnedPoints: 20, lifetimeEarnedPoints: 20, updatedAtMs: nowMs + 3, updatedAt: pastDate(500),
    })
  );
  await assertFails(
    userDb.collection("users").doc(regularUid).collection("store_wallet").doc("state").update({
      spentPoints: 20, updatedAtMs: nowMs + 3, updatedAt: pastDate(500),
    })
  );

  // Admin (moderator) can write ONLY penaltyPoints on admin_grants for lower-ranked user; cannot touch bonusPoints
  await assertSucceeds(
    adminLvlDb.collection("admin_grants").doc(regularUid).set({
      userId: regularUid,
      bonusPoints: 0,
      penaltyPoints: 250,
      giftedItemIds: [],
      lastGiftNote: "Penalización sanción Medio",
      updatedBy: "admin80@example.com",
      updatedAtMs: nowMs + 4,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    adminLvlDb.collection("admin_grants").doc(regularUid).update({
      bonusPoints: 9999,
      updatedBy: "admin80@example.com",
      updatedAtMs: nowMs + 5,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    adminLvlDb.collection("admin_grants").doc(superAdminUid).set({
      userId: superAdminUid,
      bonusPoints: 0,
      penaltyPoints: 500,
      giftedItemIds: [],
      lastGiftNote: "Intento inválido",
      updatedBy: "admin80@example.com",
      updatedAtMs: nowMs + 6,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Economy privacy: private subcollections isolate users and immutable receipts reject updates/deletes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate(500);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ALICE_UID).collection("economy_wallet_ext").doc("state").set({
      userId: ALICE_UID,
      extraEarnedPoints: 100,
      extraSpentPoints: 20,
      lifetimeFromMissionsEvents: 80,
      giftsReceivedPoints: 10,
      giftsSentPoints: 5,
      receivedGiftsCount: 1,
      auctionRefundPoints: 0,
      auctionEscrowPoints: 0,
      tradeVolumePoints: 0,
      adminEmitPoints: 0,
      adminBurnPoints: 0,
      seasonId: "season_2026",
      seasonPoints: 50,
      equippedTitle: "Exploradora",
      equippedNameColorHex: "#33C9FF",
      equippedCardStyleId: "card_a",
      activeClubId: "",
      activeClubName: "",
      activeClubBadge: "",
      updatedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ALICE_UID).collection("economy_ledger").doc("ledger_1").set({
      entryId: "ledger_1",
      userId: ALICE_UID,
      type: "EPISODE_REWARD",
      amountDelta: 15,
      balanceAfter: 95,
      lifetimeAfter: 115,
      referenceId: "episode_1",
      note: "Recompensa",
      seasonId: "season_2026",
      createdAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ALICE_UID).collection("mission_claims").doc("mission_1__week").set({
      claimId: "mission_1__week",
      userId: ALICE_UID,
      missionId: "mission_1",
      periodKey: "week",
      rewardPoints: 100,
      seasonPointsReward: 10,
      createdAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    });
  });

  await assertFails(guestDb.collection("users").doc(ALICE_UID).collection("economy_ledger").doc("ledger_1").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("economy_ledger").doc("ledger_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("economy_ledger").doc("ledger_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("economy_wallet_ext").doc("state").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("economy_wallet_ext").doc("state").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("mission_claims").doc("mission_1__week").get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("economy_ledger").doc("ledger_1").update({ amountDelta: 999, updatedAt: pastDate(100) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("economy_ledger").doc("ledger_1").delete());
});

test("Economy gifts, polls, events and auctions enforce ownership and deterministic IDs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = pastDate(500);
  const nowMs = Date.now();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("app_config").doc("economy").set({
      docId: "economy",
      welcomeBonus: 150,
      pointsPerEpisode: 15,
      pointsPerCompletedTitle: 100,
      pointsPerSavedTitle: 30,
      dailyEarnedCap: 500,
      giftMaxSingleAmount: 1000,
      giftDailySendCap: 25000,
      giftDailyReceiveCap: 50000,
      auctionMinIncrementPercent: 0.05,
      updatedBy: "saoblood77@gmail.com",
      updatedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ALICE_UID).collection("gift_limits").doc("2026-12-21").set({
      userId: ALICE_UID,
      dayKey: "2026-12-21",
      sentPointsToday: 0,
      sentCountToday: 0,
      receivedPointsToday: 0,
      lastSentAtMs: 0,
      createdAt: ts,
      updatedAtMs: nowMs,
      updatedAt: ts,
    });
    await db.collection("community_polls").doc("poll_1").set({
      pollId: "poll_1",
      title: "Encuesta activa",
      active: true,
      startsAtMs: nowMs - 60000,
      endsAtMs: nowMs + 60000,
      maxVotesPerUser: 3,
      totalVotes: 0,
      options: [{ optionId: "option_a", label: "A", votesCount: 0 }],
      updatedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  await assertSucceeds(aliceDb.collection("point_gifts").doc("gift_1").set({
    giftId: "gift_1",
    senderId: ALICE_UID,
    senderName: "Alice",
    senderHandle: "@alice",
    receiverId: BOB_UID,
    receiverName: "Bob",
    receiverHandle: "@bob",
    amountPoints: 100,
    badgeType: "RECOGNITION",
    message: "Gracias",
    dayKey: "2026-12-21",
    feeBurned: 6,
    netAmountPoints: 94,
    anomalyReason: "",
    flaggedAnomaly: false,
    createdAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection("point_gifts").doc("gift_bad_badge").set({
    giftId: "gift_bad_badge",
    senderId: ALICE_UID,
    senderName: "Alice",
    senderHandle: "@alice",
    receiverId: BOB_UID,
    receiverName: "Bob",
    receiverHandle: "@bob",
    amountPoints: 100,
    badgeType: "INVALID_BADGE",
    message: "Insignia invalida",
    dayKey: "2026-12-21",
    feeBurned: 6,
    netAmountPoints: 94,
    anomalyReason: "",
    flaggedAnomaly: false,
    createdAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection("point_gifts").doc("gift_self").set({
    giftId: "gift_self",
    senderId: ALICE_UID,
    senderName: "Alice",
    senderHandle: "@alice",
    receiverId: ALICE_UID,
    receiverName: "Alice",
    receiverHandle: "@alice",
    amountPoints: 100,
    badgeType: "RECOGNITION",
    message: "Auto-regalo",
    dayKey: "2026-12-21",
    feeBurned: 6,
    netAmountPoints: 94,
    anomalyReason: "",
    flaggedAnomaly: false,
    createdAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection("point_gifts").where("senderId", "==", ALICE_UID).get());
  await assertSucceeds(bobDb.collection("point_gifts").where("receiverId", "==", BOB_UID).get());
  await assertFails(aliceDb.collection("point_gifts").get());

  await assertSucceeds(aliceDb.collection("poll_votes").doc("poll_1__" + ALICE_UID).set({
    voteId: "poll_1__" + ALICE_UID,
    pollId: "poll_1",
    userId: ALICE_UID,
    optionId: "option_a",
    votesCast: 1,
    pointsSpent: 10,
    updatedAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection("poll_votes").doc("bad_vote").set({
    voteId: "bad_vote",
    pollId: "poll_1",
    userId: ALICE_UID,
    optionId: "option_a",
    votesCast: 21,
    pointsSpent: 210,
    updatedAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection("poll_votes").get());

  await assertSucceeds(aliceDb.collection("event_entries").doc("event_1__" + ALICE_UID).set({
    entryId: "event_1__" + ALICE_UID,
    eventId: "event_1",
    userId: ALICE_UID,
    userName: "Alice",
    entryCostPaid: 100,
    rewardClaimed: false,
    predictionNote: "Mi predicción",
    createdAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection("event_entries").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("event_entries").get());

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("club_memberships").doc("club_1__" + ALICE_UID).set({
      membershipId: "club_1__" + ALICE_UID,
      clubId: "club_1",
      clubName: "Club Alice",
      clubBadge: "CL",
      userId: ALICE_UID,
      userName: "Alice",
      role: "OWNER",
      joinedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  await assertSucceeds(aliceDb.collection("community_clubs").doc("club_1").set({
    clubId: "club_1",
    ownerId: ALICE_UID,
    name: "Club Alice",
    description: "Club de prueba",
    membersCount: 1,
    maxMembers: 10,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(bobDb.collection("community_clubs").doc("club_bad").set({
    clubId: "club_bad",
    ownerId: ALICE_UID,
    name: "Club falso",
    description: "",
    membersCount: 1,
    maxMembers: 10,
    createdAt: ts,
    updatedAt: ts,
  }));
});

test("Economy adjustments are immutable and restricted to authorized administrators", async () => {
  const regularDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const superAdminDb = testEnv.authenticatedContext("economy_super_admin", { email: "saoblood77@gmail.com", email_verified: true }).firestore();
  const ts = pastDate(500);
  const nowMs = Date.now();

  await assertFails(regularDb.collection("economy_adjustments").doc("adjust_bad").set({
    adjustmentId: "adjust_bad",
    actorUid: ALICE_UID,
    action: "EMIT",
    amount: 100,
    reason: "Intento regular",
    createdAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(superAdminDb.collection("economy_adjustments").doc("adjust_ok").set({
    adjustmentId: "adjust_ok",
    targetUserId: ALICE_UID,
    targetLabel: "@alice",
    actorUid: "economy_super_admin",
    actorLabel: "saoblood77@gmail.com",
    action: "EMIT",
    amount: 100,
    reason: "Premio de evento validado",
    createdAtMs: nowMs,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(superAdminDb.collection("economy_adjustments").doc("adjust_ok").update({ reason: "Editado", updatedAt: pastDate(100) }));
  await assertFails(superAdminDb.collection("economy_adjustments").doc("adjust_ok").delete());
});

test("Account deletion: standalone deletes of protected and economy docs fail; atomic batch with users/{uid} succeeds for owner only", async () => {
  const victimUid = "delete_me_uid_01";
  const otherUid = "other_attacker_01";
  const victimDb = testEnv.authenticatedContext(victimUid, { email: "victim@example.com", email_verified: true }).firestore();
  const otherDb = testEnv.authenticatedContext(otherUid, { email: "other@example.com", email_verified: true }).firestore();
  const ts = pastDate(500);
  const nowMs = Date.now() - 500;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(victimUid).set({
      userId: victimUid,
      displayName: "Victim",
      email: "victim@example.com",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(victimUid).collection("store_wallet").doc("state").set({
      userId: victimUid,
      ownedItemIds: ["frame_a"],
      spentPoints: 50,
      updatedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(victimUid).collection("point_claims").doc("state").set({
      userId: victimUid,
      claimedEpisodeKeys: ["ep_1"],
      claimedCompletedSlugs: [],
      claimedSavedSlugs: [],
      dailyDateKey: "2026-12-20",
      dailyEarnedPoints: 15,
      lifetimeEarnedPoints: 65,
      updatedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(victimUid).collection("purchase_receipts").doc("rcpt_del_01").set({
      receiptId: "rcpt_del_01",
      userId: victimUid,
      itemId: "frame_a",
      itemTitle: "Frame A",
      pricePoints: 50,
      createdAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("comment_rate_limits").doc(victimUid).set({
      userId: victimUid,
      lastPostedAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(victimUid).collection("economy_ledger").doc("ledger_del_01").set({
      entryId: "ledger_del_01",
      userId: victimUid,
      type: "EPISODE_REWARD",
      amountDelta: 15,
      balanceAfter: 65,
      lifetimeAfter: 65,
      referenceId: "episode_del",
      note: "Borrado",
      seasonId: "season_2026",
      createdAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(victimUid).collection("economy_wallet_ext").doc("state").set({
      userId: victimUid,
      extraEarnedPoints: 15,
      extraSpentPoints: 0,
      lifetimeFromMissionsEvents: 15,
      giftsReceivedPoints: 0,
      giftsSentPoints: 0,
      receivedGiftsCount: 0,
      auctionRefundPoints: 0,
      auctionEscrowPoints: 0,
      tradeVolumePoints: 0,
      adminEmitPoints: 0,
      adminBurnPoints: 0,
      seasonId: "season_2026",
      seasonPoints: 15,
      equippedTitle: "",
      equippedNameColorHex: "",
      equippedCardStyleId: "",
      activeClubId: "",
      activeClubName: "",
      activeClubBadge: "",
      updatedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(victimUid).collection("mission_claims").doc("mission_del_01").set({
      claimId: "mission_del_01",
      userId: victimUid,
      missionId: "mission_1",
      periodKey: "week",
      rewardPoints: 15,
      seasonPointsReward: 5,
      createdAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(victimUid).collection("gift_limits").doc("2026-12-21").set({
      userId: victimUid,
      dayKey: "2026-12-21",
      sentPointsToday: 100,
      sentCountToday: 1,
      receivedPointsToday: 50,
      lastSentAtMs: nowMs,
      updatedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("economy_leaderboards").doc(victimUid).set({
      userId: victimUid,
      displayName: "Victim",
      handle: "@victim",
      rank: "BRONCE",
      rankLabel: "Bronce",
      lifetimeEarned: 65,
      availableBalance: 65,
      publicBalanceSort: 65,
      showBalancePublicly: true,
      prestigeScore: 65,
      seasonPoints: 15,
      collectiblesCount: 0,
      giftedPointsTotal: 0,
      receivedGiftsCount: 0,
      tradeVolumePoints: 0,
      updatedAtMs: nowMs,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Standalone deletes MUST still fail even when users/{uid} exists
  await assertFails(victimDb.collection("users").doc(victimUid).collection("store_wallet").doc("state").delete());
  await assertFails(victimDb.collection("users").doc(victimUid).collection("point_claims").doc("state").delete());
  await assertFails(victimDb.collection("users").doc(victimUid).collection("purchase_receipts").doc("rcpt_del_01").delete());
  await assertFails(victimDb.collection("comment_rate_limits").doc(victimUid).delete());
  await assertFails(victimDb.collection("users").doc(victimUid).collection("economy_ledger").doc("ledger_del_01").delete());
  await assertFails(victimDb.collection("users").doc(victimUid).collection("economy_wallet_ext").doc("state").delete());
  await assertFails(victimDb.collection("users").doc(victimUid).collection("mission_claims").doc("mission_del_01").delete());
  await assertFails(victimDb.collection("users").doc(victimUid).collection("gift_limits").doc("2026-12-21").delete());

  // Cross-user atomic delete batch MUST fail
  const attackBatch = otherDb.batch();
  attackBatch.delete(otherDb.collection("users").doc(victimUid).collection("store_wallet").doc("state"));
  attackBatch.delete(otherDb.collection("users").doc(victimUid).collection("point_claims").doc("state"));
  attackBatch.delete(otherDb.collection("users").doc(victimUid).collection("purchase_receipts").doc("rcpt_del_01"));
  attackBatch.delete(otherDb.collection("comment_rate_limits").doc(victimUid));
  attackBatch.delete(otherDb.collection("users").doc(victimUid).collection("economy_ledger").doc("ledger_del_01"));
  attackBatch.delete(otherDb.collection("users").doc(victimUid).collection("economy_wallet_ext").doc("state"));
  attackBatch.delete(otherDb.collection("users").doc(victimUid).collection("mission_claims").doc("mission_del_01"));
  attackBatch.delete(otherDb.collection("users").doc(victimUid).collection("gift_limits").doc("2026-12-21"));
  attackBatch.delete(otherDb.collection("economy_leaderboards").doc(victimUid));
  attackBatch.delete(otherDb.collection("users").doc(victimUid));
  await assertFails(attackBatch.commit());

  // Owner atomic teardown batch deleting all protected docs alongside users/{uid} MUST succeed
  const teardownBatch = victimDb.batch();
  teardownBatch.delete(victimDb.collection("users").doc(victimUid).collection("store_wallet").doc("state"));
  teardownBatch.delete(victimDb.collection("users").doc(victimUid).collection("point_claims").doc("state"));
  teardownBatch.delete(victimDb.collection("users").doc(victimUid).collection("purchase_receipts").doc("rcpt_del_01"));
  teardownBatch.delete(victimDb.collection("comment_rate_limits").doc(victimUid));
  teardownBatch.delete(victimDb.collection("users").doc(victimUid).collection("economy_ledger").doc("ledger_del_01"));
  teardownBatch.delete(victimDb.collection("users").doc(victimUid).collection("economy_wallet_ext").doc("state"));
  teardownBatch.delete(victimDb.collection("users").doc(victimUid).collection("mission_claims").doc("mission_del_01"));
  teardownBatch.delete(victimDb.collection("users").doc(victimUid).collection("gift_limits").doc("2026-12-21"));
  teardownBatch.delete(victimDb.collection("economy_leaderboards").doc(victimUid));
  teardownBatch.delete(victimDb.collection("users").doc(victimUid));
  await assertSucceeds(teardownBatch.commit());
});

test("GlobalEvents Update type: enforces HTTPS URLs and valid displayLocations", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  const updateEvent = {
    eventId: "evt_update_193",
    title: "Versión 19.3 disponible",
    message: "Actualiza para recibir mejoras de estabilidad y notificaciones.",
    badgeLabel: "Actualización",
    accentColorHex: "#33C9FF",
    bonusPointsHint: 0,
    priority: 90,
    targetAudience: "ALL",
    displayLocations: ["HOME", "PROFILE", "STORE"],
    eventType: "UPDATE",
    targetVersionName: "19.3",
    targetVersionCode: 190,
    hideIfUpToDate: true,
    githubUrl: "https://github.com/example/releases/latest",
    secondaryCtaLabel: "MediaFire",
    secondaryCtaUrl: "https://www.mediafire.com/file/example/app.apk",
    ctaType: "NONE",
    ctaTarget: "",
    active: true,
    pinned: true,
    createdBy: ADMIN_EMAIL,
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(adminDb.collection("global_events").doc("evt_update_193").set(updateEvent));
  await assertSucceeds(guestDb.collection("global_events").doc("evt_update_193").get());

  // Reject javascript: or http:// links
  await assertFails(
    adminDb.collection("global_events").doc("evt_update_bad_url").set({
      ...updateEvent,
      eventId: "evt_update_bad_url",
      githubUrl: "javascript:alert(1)",
    })
  );
  await assertFails(
    adminDb.collection("global_events").doc("evt_update_http").set({
      ...updateEvent,
      eventId: "evt_update_http",
      secondaryCtaUrl: "http://example.com/file.apk",
    })
  );
  await assertFails(
    adminDb.collection("global_events").doc("evt_update_bad_loc").set({
      ...updateEvent,
      eventId: "evt_update_bad_loc",
      displayLocations: ["UNKNOWN_SCREEN"],
    })
  );
});

test("Notifications: broadcast public read, direct privacy isolation, admin log restricted, burst caps enforced", async () => {
  const ADMIN_EMAIL = "saoblood77@gmail.com";
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  const broadcast = {
    notificationId: "ntf_bc_01",
    title: "Aviso global",
    message: "Actualización del sistema disponible.",
    updateDetails: "",
    severity: "INFO",
    stylePreset: "TOP_BANNER",
    audience: "ALL",
    targetUserId: "",
    targetUserHandle: "",
    durationMs: 5000,
    persistent: false,
    allowInFullscreenPlayer: true,
    repeatCount: 3,
    repeatIntervalMs: 5000,
    ctaType: "EXTERNAL_URL",
    ctaLabel: "Abrir",
    ctaTarget: "https://github.com/example/releases",
    targetVersionName: "",
    targetVersionCode: 0,
    hideIfUpToDate: true,
    active: true,
    stopped: false,
    startsAtMs: 0,
    endsAtMs: 0,
    createdBy: ADMIN_EMAIL,
    createdAtMs: Date.now(),
    updatedAtMs: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };

  // Only staff with canManageEvents can write broadcast or admin log
  await assertFails(aliceDb.collection("broadcast_notifications").doc("ntf_bc_01").set(broadcast));
  await assertSucceeds(adminDb.collection("broadcast_notifications").doc("ntf_bc_01").set(broadcast));
  await assertSucceeds(adminDb.collection("admin_notification_log").doc("ntf_bc_01").set(broadcast));

  // Public guests & users can read broadcast, NOT admin log
  await assertSucceeds(guestDb.collection("broadcast_notifications").get());
  await assertSucceeds(aliceDb.collection("broadcast_notifications").doc("ntf_bc_01").get());
  await assertFails(guestDb.collection("admin_notification_log").get());
  await assertFails(aliceDb.collection("admin_notification_log").get());
  await assertSucceeds(adminDb.collection("admin_notification_log").get());

  // Enforce burst caps (repeatCount <= 5, repeatIntervalMs >= 3000)
  await assertFails(
    adminDb.collection("broadcast_notifications").doc("ntf_bc_spam").set({
      ...broadcast,
      notificationId: "ntf_bc_spam",
      repeatCount: 10,
    })
  );
  await assertFails(
    adminDb.collection("broadcast_notifications").doc("ntf_bc_fast").set({
      ...broadcast,
      notificationId: "ntf_bc_fast",
      repeatIntervalMs: 500,
    })
  );

  // Direct notifications isolated strictly to recipient owner or staff
  const direct = {
    ...broadcast,
    notificationId: "ntf_dir_01",
    audience: "SPECIFIC_USER",
    targetUserId: ALICE_UID,
    targetUserHandle: "alice",
  };
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).collection("direct_notifications").doc("ntf_dir_01").set(direct)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("direct_notifications").doc("ntf_dir_01").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("direct_notifications").doc("ntf_dir_01").get()
  );
  await assertFails(
    guestDb.collection("users").doc(ALICE_UID).collection("direct_notifications").doc("ntf_dir_01").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("direct_notifications").doc("ntf_dir_01").delete()
  );
});
