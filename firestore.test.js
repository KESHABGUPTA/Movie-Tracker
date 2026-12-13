const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_cinepulse_123";
const BOB_UID = "bob_cinepulse_456";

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

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "AK",
    spoilerSafeMode: true,
    includeAdultAnime: false,
    watchlistOnlyCalendar: true,
    darkThemeEnabled: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validLibraryItem(ts) {
  return {
    externalId: "95396",
    source: "tmdb_tv",
    title: "Severance",
    mediaType: "SERIES",
    watchStatus: "WATCHING",
    posterUrl: "https://image.tmdb.org/t/p/w500/example.jpg",
    backdropUrl: "https://image.tmdb.org/t/p/w780/example.jpg",
    platform: "Apple TV+",
    currentSeason: 2,
    currentEpisode: 8,
    totalEpisodes: 10,
    totalSeasons: 2,
    episodeDurationMinutes: 47,
    rating: 9,
    communityRating: 8.7,
    rewatchCount: 0,
    notes: "Rewatch S01E09 before finale.",
    yearsText: "2022-Present",
    studioAndCast: "Ben Stiller - Adam Scott",
    subtitleInfo: "Returning Series - Apple TV+",
    synopsis: "Mark leads a team of office workers...",
    nextAirCountdown: "Next in 2d 14h",
    franchiseKey: "severance",
    trackSequels: true,
    customTags: ["Sci-Fi", "Thriller"],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSequelRelation(ts) {
  return {
    parentMediaId: "frieren_s2",
    sequelMediaId: "anilist_182255",
    title: "Frieren: Season 2",
    sequelTo: "Sequel to: Frieren",
    relationType: "sequel",
    statusBadge: "Trailer Out",
    source: "AniList",
    releaseWindow: "In 34d 11h",
    posterUrl: "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/example.jpg",
    category: "RELEASING_SOON",
    addedToPlan: false,
    muted: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any CinePulse collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("library").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("library").doc("sev_1").set(validLibraryItem(ts))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sequels").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("collections").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notifications").get());
});

test("Authenticated owner: profile create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      spoilerSafeMode: false,
      darkThemeEnabled: false,
      onboardingCompleted: true,
      favoriteGenres: ["Sci-Fi", "Anime", "Thriller"],
      preferredPlatforms: ["Netflix", "Crunchyroll", "Apple TV+"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt change & future timestamps & ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      spoilerSafeMode: true,
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      spoilerSafeMode: true,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Library items: create, list, partial update, shadow field & @DocumentId id rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list must succeed for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("library").get());

  // Valid Kotlin create payload
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("library").doc("severance").set(validLibraryItem(created))
  );

  // Partial update (+1 episode / rating / notes)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("library").doc("severance").update({
      currentEpisode: 9,
      rating: 10,
      notes: "Masterpiece episode.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra @DocumentId 'id' field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("library")
      .doc("bad_doc")
      .set({ ...validLibraryItem(created), id: "bad_doc" })
  );

  // Reject out-of-bounds rating
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("library").doc("severance").update({
      rating: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read/write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("library").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("library").doc("severance").get());
});

test("Sequel relations, collections, bookmarks, and notifications enforce ownership and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Sequels
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sequels").doc("radar_frieren").set(validSequelRelation(created))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sequels").doc("radar_frieren").update({
      addedToPlan: true,
      muted: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sequels").get());

  // Custom collections
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("collections").doc("weekend_binge").set({
      name: "Weekend Binge",
      description: "Mind-bending sci-fi picks",
      mediaIds: ["severance"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("collections").doc("weekend_binge").update({
      mediaIds: ["severance", "solo_leveling"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bookmarks
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("art_1").set({
      title: "Frieren Season 2 Trailer Drops",
      summary: "Madhouse reveals teaser trailer.",
      url: "https://www.animenewsnetwork.com/news/example",
      imageUrl: "https://example.com/img.jpg",
      sourceName: "ANN",
      category: "anime",
      relatedBadge: "Related to: Frieren S2",
      relatedMediaId: "frieren_s2",
      publishedAtText: "2h ago",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("art_1").update({ title: "Tampered" })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("art_1").delete()
  );

  // Notifications
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      type: "sequel_announced",
      title: "New Sequel Detected",
      body: "Frieren: Season 2 confirmed via AniList relations.",
      deepLinkMediaId: "frieren_s2",
      read: false,
      createdAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({
      read: true,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({
      title: "Cannot edit title",
    })
  );
});

test("Phase 2: sequelDateHistory, episodeRecaps cache, ott_drop alerts, and streamingProviders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Profile region & alertsEnabled
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validProfile(ALICE_UID, created),
      preferredRegion: "IN",
      alertsEnabled: true,
    })
  );

  // Library item enrichment (trailerYoutubeId + streamingProviders)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("library").doc("dune_2").set({
      ...validLibraryItem(created),
      trailerYoutubeId: "Way9Dexny3w",
      streamingProviders: ["Max", "Prime Video"],
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("library").doc("dune_2").update({
      platform: "Max",
      streamingProviders: ["Max", "Netflix"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Sequel date history
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sequelDateHistory").doc("shift_1").set({
      sequelId: "radar_dune_3",
      sequelTitle: "Dune: Messiah",
      previousDate: "Dec 2026",
      newDate: "Mar 2027",
      source: "TMDB",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sequelDateHistory").doc("shift_1").update({
      newDate: "Tampered",
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sequelDateHistory").get());

  // Episode recap cache
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("episodeRecaps").doc("severance_s2_e8").set({
      mediaId: "severance",
      season: 2,
      episode: 8,
      bullets: [
        "Mark uncovers new clues about Lumon's Cold Harbor initiative.",
        "Cobel returns to her hometown and retrieves her original severance notebook.",
        "The team prepares for the next phase without crossing into finale events."
      ],
      spoilerGuardLabel: "Spoiler-safe through S02E08",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("episodeRecaps").doc("bad_recap").set({
      mediaId: "severance",
      season: 2,
      episode: 8,
      bullets: [],
      spoilerGuardLabel: "Invalid empty bullets",
      createdAt: created,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("episodeRecaps").get());

  // OTT Drop notification type
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("ott_dune_2").set({
      type: "ott_drop",
      title: "OTT Drop: Dune: Part Two",
      body: "Now streaming on Max in US.",
      deepLinkMediaId: "dune_2",
      read: false,
      createdAt: created,
    })
  );
});

