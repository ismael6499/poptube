package com.nitsutech.poptube.innertube;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.CategoryChip;
import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.LyricLine;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.MixQueueResult;
import com.nitsutech.poptube.model.ShelfSection;
import com.nitsutech.poptube.model.SongVideoPair;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * YouTube Music InnerTube client (WEB_REMIX) for mood chips, square music shelves,
 * infinite Radio/Mix queues (RD/RDAMVM/RDAO), Song <-> Music Video counterpart linking, and lyrics.
 */
public class YouTubeMusicClient {

    private static final String MUSIC_BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false";
    private static final String MUSIC_NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false";
    private static final String MUSIC_SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false";
    private static final String WEB_NEXT_URL = "https://youtubei.googleapis.com/youtubei/v1/next?prettyPrint=false";

    public static final String MOOD_ALL = "";
    public static final String MOOD_ENERGIZE = "mood_energize";
    public static final String MOOD_RELAX = "mood_relax";
    public static final String MOOD_WORKOUT = "mood_workout";
    public static final String MOOD_FOCUS = "mood_focus";
    public static final String MOOD_PARTY = "mood_party";
    public static final String MOOD_ROCK = "mood_rock";

    private static final MediaType JSON_TYPE = MediaType.get("application/json; charset=utf-8");
    private static final ExecutorService MUSIC_POOL = Executors.newCachedThreadPool();

    private final OkHttpClient httpClient;
    private final Gson gson = new Gson();
    private final InnerTubeClient standardClient = new InnerTubeClient();

    public YouTubeMusicClient() {
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build();
    }

    public HomeFeedResult fetchMusicHome(
            String accessToken,
            String chipParams,
            String languageCode,
            String countryCode
    ) throws IOException {
        return fetchMusicHome(accessToken, chipParams, languageCode, countryCode, null, 0);
    }

    public HomeFeedResult fetchMusicHome(
            String accessToken,
            String chipParams,
            String languageCode,
            String countryCode,
            List<MediaItem> localMusicHistory,
            int refreshSeed
    ) throws IOException {
        String mood = chipParams == null ? MOOD_ALL : chipParams;
        List<MediaItem> liked = standardClient.fetchLikedMusicVideos(accessToken, 80);
        List<MediaItem> history = localMusicHistory == null ? new ArrayList<>() : localMusicHistory;

        if (!mood.isEmpty()) {
            return buildMoodMusicHome(mood, liked, history, languageCode, countryCode, refreshSeed);
        }

        List<ShelfSection> personal = buildPersonalMusicShelves(
                accessToken, liked, history, refreshSeed, languageCode, countryCode);
        if (!personal.isEmpty()) {
            HomeFeedResult result = new HomeFeedResult();
            result.setChips(defaultMoodChips(MOOD_ALL));
            // Add at most 1 regional Music Home charts row from FEmusic_home at the very end if sparse
            if (personal.size() < 3) {
                try {
                    HomeFeedResult charts = fetchGenericMusicHome(languageCode, countryCode);
                    for (ShelfSection s : charts.getShelves()) {
                        if (personal.size() < 6) {
                            personal.add(s);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            result.setShelves(personal);
            return result;
        }

        return fetchGenericMusicHome(languageCode, countryCode);
    }

    private List<ShelfSection> buildPersonalMusicShelves(
            String accessToken,
            List<MediaItem> liked,
            List<MediaItem> history,
            int refreshSeed,
            String languageCode,
            String countryCode
    ) {
        List<ShelfSection> out = new ArrayList<>();

        // 1. "Listen again" (local music history + freshest music likes)
        List<MediaItem> listenAgain = new ArrayList<>();
        Set<String> listenSeen = new LinkedHashSet<>();
        for (MediaItem m : history) {
            if (m.getVideoId() != null && listenSeen.add(m.getVideoId()) && listenAgain.size() < 16) {
                listenAgain.add(copyAsMusicItem(m));
            }
        }
        for (MediaItem m : liked) {
            if (m.getVideoId() != null && listenSeen.add(m.getVideoId()) && listenAgain.size() < 24) {
                listenAgain.add(copyAsMusicItem(m));
            }
        }
        if (!listenAgain.isEmpty()) {
            out.add(musicShelf("Listen again", listenAgain));
        }

        // 2. Select diverse music seeds across history + liked (rotated by refreshSeed)
        List<MediaItem> seeds = selectDiverseMusicSeeds(history, liked, refreshSeed, 7);

        // Fetch infinite YouTube Music Radio (/next) queues for top seeds in parallel
        List<CompletableFuture<MixQueueResult>> mixFutures = new ArrayList<>();
        for (MediaItem seed : seeds) {
            mixFutures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return fetchMixQueue(seed.getVideoId(), null, null, languageCode, countryCode);
                } catch (Exception e) {
                    return new MixQueueResult();
                }
            }, MUSIC_POOL));
        }

        // Extract top favorite artists directly from user's likes & music history
        List<String> topArtists = rankTopArtists(history, liked, refreshSeed, 5);
        List<CompletableFuture<ShelfSection>> artistFutures = new ArrayList<>();
        for (int i = 0; i < Math.min(2, topArtists.size()); i++) {
            final String artist = topArtists.get(i);
            artistFutures.add(CompletableFuture.supplyAsync(() -> {
                List<MediaItem> items = searchMusicTracks(artist, languageCode, countryCode);
                if (items.isEmpty()) {
                    try {
                        items = standardClient.search(artist + " official audio", languageCode, countryCode);
                    } catch (Exception ignored) {
                    }
                }
                return items.isEmpty() ? null : musicShelf("Artists you listen to \u00B7 " + artist, items);
            }, MUSIC_POOL));
        }

        // Fetch user playlists containing music
        CompletableFuture<List<ShelfSection>> fMusicPlaylists = (accessToken != null && !accessToken.isEmpty())
                ? CompletableFuture.supplyAsync(() -> fetchUserMusicPlaylistShelves(accessToken), MUSIC_POOL)
                : CompletableFuture.completedFuture(new ArrayList<>());

        // Build interleaved "Quick picks" from the parallel /next radios
        List<List<MediaItem>> mixTrackLists = new ArrayList<>();
        List<ShelfSection> radioShelves = new ArrayList<>();
        for (int i = 0; i < seeds.size(); i++) {
            MediaItem seed = seeds.get(i);
            MixQueueResult mix = mixFutures.get(i).join();
            List<MediaItem> related = new ArrayList<>();
            for (MediaItem t : mix.getTracks()) {
                if (t.getVideoId() != null && !t.getVideoId().equals(seed.getVideoId())) {
                    related.add(copyAsMusicItem(t));
                }
            }
            if (!related.isEmpty()) {
                mixTrackLists.add(related);
                if (radioShelves.size() < 4) {
                    String seedTitle = cleanShortTitle(seed.getTitle());
                    if (!seedTitle.isEmpty()) {
                        radioShelves.add(musicShelf("More like " + seedTitle, related));
                    }
                }
            }
        }

        List<MediaItem> quickPicks = interleaveMusicTracks(mixTrackLists, 2, 28);
        if (!quickPicks.isEmpty()) {
            out.add(musicShelf("Quick picks", quickPicks));
        }

        // 3. "Your liked music"
        if (!liked.isEmpty()) {
            List<MediaItem> likedDisplay = new ArrayList<>(liked);
            if (refreshSeed != 0 && likedDisplay.size() > 8) {
                int shift = Math.abs(refreshSeed * 3) % likedDisplay.size();
                Collections.rotate(likedDisplay, -shift);
            }
            int cap = Math.min(30, likedDisplay.size());
            out.add(musicShelf("Your liked music", new ArrayList<>(likedDisplay.subList(0, cap))));
        }

        // 4. Personal Radio shelves ("More like <Song>")
        out.addAll(radioShelves);

        // 5. Top Artist spotlights from user's own likes & history
        for (CompletableFuture<ShelfSection> af : artistFutures) {
            ShelfSection s = af.join();
            if (s != null && !s.getItems().isEmpty()) {
                out.add(s);
            }
        }

        // 6. User Music Playlists
        out.addAll(fMusicPlaylists.join());

        // 7. Forgotten favorites (deep slice from older music likes + mix)
        if (liked.size() >= 14) {
            int mid = liked.size() / 2;
            List<MediaItem> deepSlice = new ArrayList<>(liked.subList(mid, liked.size()));
            if (!deepSlice.isEmpty()) {
                out.add(musicShelf("Forgotten favorites", deepSlice));
            }
        }

        return out;
    }

    private List<ShelfSection> fetchUserMusicPlaylistShelves(String accessToken) {
        List<ShelfSection> out = new ArrayList<>();
        try {
            List<com.nitsutech.poptube.model.PlaylistSummary> pls = standardClient.fetchUserPlaylists(accessToken);
            int checked = 0;
            for (com.nitsutech.poptube.model.PlaylistSummary pl : pls) {
                if (out.size() >= 3 || checked >= 6) break;
                checked++;
                List<MediaItem> tracks = standardClient.fetchPlaylistVideos(accessToken, pl.getPlaylistId(), 20);
                if (tracks.size() < 2) continue;
                String titleLow = pl.getTitle() != null ? pl.getTitle().toLowerCase(Locale.ROOT) : "";
                boolean looksLikeMusic = titleLow.contains("music") || titleLow.contains("música")
                        || titleLow.contains("musica") || titleLow.contains("song")
                        || titleLow.contains("mix") || titleLow.contains("playlist")
                        || titleLow.contains("fav") || titleLow.contains("chill")
                        || titleLow.contains("rock") || titleLow.contains("pop");
                if (!looksLikeMusic) {
                    // Check if at least half of playlist items are short (< 10 min) or have music cues
                    int shortTracks = 0;
                    for (MediaItem t : tracks) {
                        if (t.getDurationSeconds() > 0 && t.getDurationSeconds() <= 540) {
                            shortTracks++;
                        }
                    }
                    looksLikeMusic = shortTracks >= Math.max(2, tracks.size() / 2);
                }
                if (looksLikeMusic) {
                    out.add(musicShelf(pl.getTitle(), tracks));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private HomeFeedResult buildMoodMusicHome(
            String mood,
            List<MediaItem> liked,
            List<MediaItem> history,
            String languageCode,
            String countryCode,
            int refreshSeed
    ) {
        HomeFeedResult res = new HomeFeedResult();
        res.setChips(defaultMoodChips(mood));
        List<String> artists = rankTopArtists(history, liked, refreshSeed, 3);
        String moodKeyword;
        String shelfHeading;
        switch (mood) {
            case MOOD_ENERGIZE:
                moodKeyword = "upbeat remix dance hits";
                shelfHeading = "Energize";
                break;
            case MOOD_RELAX:
                moodKeyword = "acoustic chill slow version";
                shelfHeading = "Relax";
                break;
            case MOOD_WORKOUT:
                moodKeyword = "workout gym high energy mix";
                shelfHeading = "Workout";
                break;
            case MOOD_FOCUS:
                moodKeyword = "instrumental lo-fi focus version";
                shelfHeading = "Focus";
                break;
            case MOOD_PARTY:
                moodKeyword = "party dance floor hits";
                shelfHeading = "Party";
                break;
            case MOOD_ROCK:
                moodKeyword = "rock live band performance";
                shelfHeading = "Rock";
                break;
            default:
                return buildFallbackMusicHome(mood, languageCode, countryCode);
        }

        List<CompletableFuture<ShelfSection>> futures = new ArrayList<>();
        // Personalized artist + mood searches when user has music taste
        for (String artist : artists) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                List<MediaItem> found = searchMusicTracks(artist + " " + moodKeyword, languageCode, countryCode);
                if (found.isEmpty()) {
                    try {
                        found = standardClient.search(artist + " " + moodKeyword, languageCode, countryCode);
                    } catch (Exception ignored) {
                    }
                }
                return found.isEmpty() ? null : musicShelf(shelfHeading + " \u00B7 " + artist, found);
            }, MUSIC_POOL));
        }
        // Broad mood mix in user's music tracks
        futures.add(CompletableFuture.supplyAsync(() -> {
            List<MediaItem> found = searchMusicTracks(moodKeyword, languageCode, countryCode);
            if (found.isEmpty()) {
                try {
                    found = standardClient.search(moodKeyword + " music", languageCode, countryCode);
                } catch (Exception ignored) {
                }
            }
            return found.isEmpty() ? null : musicShelf(shelfHeading + " Mix", found);
        }, MUSIC_POOL));

        List<ShelfSection> shelves = new ArrayList<>();
        for (CompletableFuture<ShelfSection> f : futures) {
            ShelfSection s = f.join();
            if (s != null && !s.getItems().isEmpty()) {
                shelves.add(s);
            }
        }
        if (shelves.isEmpty()) {
            return buildFallbackMusicHome(mood, languageCode, countryCode);
        }
        res.setShelves(shelves);
        return res;
    }

    private List<MediaItem> searchMusicTracks(String query, String languageCode, String countryCode) {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            JsonObject payload = buildMusicContextPayload(languageCode, countryCode);
            payload.addProperty("query", query.trim());
            // Songs filter on YTM WEB_REMIX
            payload.addProperty("params", "EgWKAQIIAWoSEAMQBBAFEAkQChAVEBUQFQ%3D%3D");
            String json = postJson(MUSIC_SEARCH_URL, gson.toJson(payload), null);
            List<MediaItem> tracks = parseMusicSearchItems(json);
            if (!tracks.isEmpty()) {
                return tracks;
            }
            // Fallback to unfiltered YTM search
            payload.remove("params");
            json = postJson(MUSIC_SEARCH_URL, gson.toJson(payload), null);
            return parseMusicSearchItems(json);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static List<MediaItem> selectDiverseMusicSeeds(
            List<MediaItem> history,
            List<MediaItem> liked,
            int refreshSeed,
            int maxSeeds
    ) {
        List<MediaItem> seeds = new ArrayList<>();
        Set<String> seenIds = new LinkedHashSet<>();
        Set<String> seenArtists = new LinkedHashSet<>();

        for (MediaItem m : history) {
            if (seeds.size() >= Math.min(3, maxSeeds)) break;
            if (m.getVideoId() != null && seenIds.add(m.getVideoId())) {
                String artist = normalizeArtistName(m.getChannelName());
                if (artist.isEmpty() || seenArtists.add(artist)) {
                    seeds.add(m);
                }
            }
        }
        if (!liked.isEmpty()) {
            int start = Math.abs(refreshSeed * 2) % liked.size();
            for (int pass = 0; pass < 2 && seeds.size() < maxSeeds; pass++) {
                for (int i = 0; i < liked.size() && seeds.size() < maxSeeds; i++) {
                    MediaItem m = liked.get((start + i) % liked.size());
                    if (m.getVideoId() == null) continue;
                    String artist = normalizeArtistName(m.getChannelName());
                    boolean okArtist = pass == 1 || artist.isEmpty() || seenArtists.add(artist);
                    if (okArtist && seenIds.add(m.getVideoId())) {
                        seeds.add(m);
                    }
                }
            }
        }
        return seeds;
    }

    private static List<String> rankTopArtists(
            List<MediaItem> history,
            List<MediaItem> liked,
            int refreshSeed,
            int maxArtists
    ) {
        Map<String, Double> weights = new LinkedHashMap<>();
        Map<String, String> display = new HashMap<>();

        for (int i = 0; i < history.size(); i++) {
            String artist = cleanArtistDisplay(history.get(i).getChannelName());
            String key = artist.toLowerCase(Locale.ROOT);
            if (artist.isEmpty()) continue;
            weights.put(key, weights.getOrDefault(key, 0.0) + Math.max(1.5, 4.0 - i * 0.2));
            display.putIfAbsent(key, artist);
        }
        for (int i = 0; i < liked.size(); i++) {
            String artist = cleanArtistDisplay(liked.get(i).getChannelName());
            String key = artist.toLowerCase(Locale.ROOT);
            if (artist.isEmpty()) continue;
            weights.put(key, weights.getOrDefault(key, 0.0) + Math.max(1.0, 2.5 - i * 0.03));
            display.putIfAbsent(key, artist);
        }

        List<String> keys = new ArrayList<>(weights.keySet());
        keys.sort((a, b) -> Double.compare(weights.get(b), weights.get(a)));
        if (keys.size() > 2 && refreshSeed != 0) {
            List<String> tail = new ArrayList<>(keys.subList(1, keys.size()));
            Collections.rotate(tail, -(Math.abs(refreshSeed) % tail.size()));
            List<String> rotated = new ArrayList<>();
            rotated.add(keys.get(0));
            rotated.addAll(tail);
            keys = rotated;
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(maxArtists, keys.size()); i++) {
            out.add(display.get(keys.get(i)));
        }
        return out;
    }

    private static List<MediaItem> interleaveMusicTracks(
            List<List<MediaItem>> sources,
            int maxPerArtist,
            int cap
    ) {
        List<MediaItem> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Map<String, Integer> artistCounts = new HashMap<>();
        int maxLen = 0;
        for (List<MediaItem> s : sources) {
            if (s.size() > maxLen) maxLen = s.size();
        }
        for (int idx = 0; idx < maxLen && out.size() < cap; idx++) {
            for (List<MediaItem> list : sources) {
                if (out.size() >= cap) break;
                if (idx >= list.size()) continue;
                MediaItem m = list.get(idx);
                if (m.getVideoId() == null || !seen.add(m.getVideoId())) continue;
                String artist = normalizeArtistName(m.getChannelName());
                int cnt = artist.isEmpty() ? 0 : artistCounts.getOrDefault(artist, 0);
                if (!artist.isEmpty() && cnt >= maxPerArtist) continue;
                if (!artist.isEmpty()) artistCounts.put(artist, cnt + 1);
                out.add(m);
            }
        }
        return out;
    }

    private static MediaItem copyAsMusicItem(MediaItem m) {
        MediaItem c = new MediaItem();
        c.setVideoId(m.getVideoId());
        c.setTitle(m.getTitle());
        c.setChannelName(m.getChannelName());
        c.setChannelId(m.getChannelId());
        c.setDurationText(m.getDurationText());
        c.setDurationSeconds(m.getDurationSeconds());
        c.setViewCountText(m.getViewCountText());
        c.setPublishedTimeText(m.getPublishedTimeText());
        c.setThumbnailUrl(m.getThumbnailUrl());
        c.setMusicItem(true);
        c.setMusicVideoType(m.getMusicVideoType());
        c.setPairedVideoId(m.getPairedVideoId());
        c.setPlaylistId(m.getPlaylistId() != null && !m.getPlaylistId().isEmpty()
                ? m.getPlaylistId()
                : ("RD" + m.getVideoId()));
        return c;
    }

    private static String normalizeArtistName(String ch) {
        return cleanArtistDisplay(ch).toLowerCase(Locale.ROOT);
    }

    private static String cleanArtistDisplay(String ch) {
        if (ch == null) return "";
        return ch.replace(" - Topic", "")
                .replace("VEVO", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String cleanShortTitle(String title) {
        if (title == null) return "";
        String t = title.replaceAll("\\([^)]*Official[^)]*\\)", "")
                .replaceAll("\\[[^]]*\\]", "")
                .replaceAll("\\s+", " ")
                .trim();
        return t.length() > 30 ? t.substring(0, 27).trim() + "..." : t;
    }

    private ShelfSection musicShelf(String title, List<MediaItem> items) {
        List<MediaItem> copy = new ArrayList<>();
        for (MediaItem m : items) {
            copy.add(copyAsMusicItem(m));
        }
        ShelfSection s = new ShelfSection(title, copy);
        s.setSquareCards(true);
        return s;
    }

    private HomeFeedResult fetchGenericMusicHome(
            String languageCode,
            String countryCode
    ) throws IOException {
        try {
            JsonObject payload = buildMusicContextPayload(languageCode, countryCode);
            payload.addProperty("browseId", "FEmusic_home");
            // Intentionally omit OAuth Bearer here: WEB_REMIX rejects Data API OAuth client IDs with HTTP 401
            String json = postJson(MUSIC_BROWSE_URL, gson.toJson(payload), null);
            HomeFeedResult parsed = parseMusicBrowseJson(json, MOOD_ALL);
            if (!parsed.getShelves().isEmpty()) {
                if (parsed.getChips().isEmpty()) {
                    parsed.setChips(defaultMoodChips(MOOD_ALL));
                }
                return parsed;
            }
        } catch (Exception ignored) {
        }
        return buildFallbackMusicHome(MOOD_ALL, languageCode, countryCode);
    }

    public MixQueueResult fetchMixQueue(
            String seedVideoId,
            String playlistId,
            String continuationToken,
            String languageCode,
            String countryCode
    ) throws IOException {
        String targetPlaylist = playlistId;
        if ((targetPlaylist == null || targetPlaylist.isEmpty())
                && seedVideoId != null && !seedVideoId.isEmpty()
                && (continuationToken == null || continuationToken.isEmpty())) {
            targetPlaylist = "RD" + seedVideoId;
        }

        // 1. Try YouTube Music WEB_REMIX next endpoint first
        try {
            JsonObject payload = buildMusicContextPayload(languageCode, countryCode);
            if (continuationToken != null && !continuationToken.isEmpty()) {
                payload.addProperty("continuation", continuationToken);
            } else {
                if (seedVideoId != null && !seedVideoId.isEmpty()) {
                    payload.addProperty("videoId", seedVideoId);
                }
                if (targetPlaylist != null && !targetPlaylist.isEmpty()) {
                    payload.addProperty("playlistId", targetPlaylist);
                }
                payload.addProperty("isAudioOnly", true);
            }
            String json = postJson(MUSIC_NEXT_URL, gson.toJson(payload), null);
            MixQueueResult result = parseMixNextJson(json, targetPlaylist);
            if (!result.getTracks().isEmpty()) {
                return result;
            }
        } catch (Exception ignored) {
        }

        // 2. Fallback to standard WEB next endpoint (works reliably for all RD mixes and video playlists)
        JsonObject webPayload = buildWebContextPayload(languageCode, countryCode);
        if (continuationToken != null && !continuationToken.isEmpty()) {
            webPayload.addProperty("continuation", continuationToken);
        } else {
            if (seedVideoId != null && !seedVideoId.isEmpty()) {
                webPayload.addProperty("videoId", seedVideoId);
            }
            if (targetPlaylist != null && !targetPlaylist.isEmpty()) {
                webPayload.addProperty("playlistId", targetPlaylist);
            }
        }
        String webJson = postJson(WEB_NEXT_URL, gson.toJson(webPayload), null);
        return parseMixNextJson(webJson, targetPlaylist);
    }

    public SongVideoPair resolveSongVideoPair(
            MediaItem currentItem,
            String languageCode,
            String countryCode
    ) {
        SongVideoPair pair = new SongVideoPair();
        if (currentItem == null || currentItem.getVideoId() == null) {
            return pair;
        }
        String currentId = currentItem.getVideoId();
        boolean currentlyAtv = currentItem.getMusicVideoType() == MediaItem.MusicVideoType.ATV;
        if (currentlyAtv) {
            pair.setSongVideoId(currentId);
            pair.setSongTitle(currentItem.getTitle());
        } else {
            pair.setMusicVideoId(currentId);
            pair.setMusicVideoTitle(currentItem.getTitle());
        }
        pair.setArtist(currentItem.getChannelName());
        pair.setArtworkUrl(currentItem.getThumbnailUrl());

        if (currentItem.getPairedVideoId() != null && !currentItem.getPairedVideoId().isEmpty()) {
            if (currentlyAtv) {
                pair.setMusicVideoId(currentItem.getPairedVideoId());
            } else {
                pair.setSongVideoId(currentItem.getPairedVideoId());
            }
            return pair;
        }

        // Search WEB_REMIX for the matching Song (params=EgWKAQIIAWoSEAMQBBAFEAkQChAVEBUQFQ%3D%3D) or Video
        try {
            String query = (currentItem.getTitle() != null ? currentItem.getTitle() : "")
                    + " "
                    + (currentItem.getChannelName() != null ? currentItem.getChannelName() : "");
            JsonObject payload = buildMusicContextPayload(languageCode, countryCode);
            payload.addProperty("query", query.trim());
            // Songs filter vs Videos filter in YTM InnerTube
            payload.addProperty("params", currentlyAtv
                    ? "EgWKAQIQAWoSEAMQBBAFEAkQChAVEBUQFQ%3D%3D"
                    : "EgWKAQIIAWoSEAMQBBAFEAkQChAVEBUQFQ%3D%3D");
            String json = postJson(MUSIC_SEARCH_URL, gson.toJson(payload), null);
            List<MediaItem> candidates = parseMusicSearchItems(json);
            for (MediaItem cand : candidates) {
                if (cand.getVideoId() != null && !cand.getVideoId().equals(currentId)) {
                    if (currentlyAtv) {
                        pair.setMusicVideoId(cand.getVideoId());
                        pair.setMusicVideoTitle(cand.getTitle());
                    } else {
                        pair.setSongVideoId(cand.getVideoId());
                        pair.setSongTitle(cand.getTitle());
                    }
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        return pair;
    }

    public List<LyricLine> fetchLyrics(String videoId, String languageCode, String countryCode) {
        List<LyricLine> out = new ArrayList<>();
        if (videoId == null || videoId.isEmpty()) {
            return out;
        }
        try {
            JsonObject nextPayload = buildMusicContextPayload(languageCode, countryCode);
            nextPayload.addProperty("videoId", videoId);
            String nextJson = postJson(MUSIC_NEXT_URL, gson.toJson(nextPayload), null);
            String browseId = findLyricsBrowseId(nextJson);
            if (browseId.isEmpty()) {
                return out;
            }
            JsonObject browsePayload = buildMusicContextPayload(languageCode, countryCode);
            browsePayload.addProperty("browseId", browseId);
            String lyricsJson = postJson(MUSIC_BROWSE_URL, gson.toJson(browsePayload), null);
            return parseLyricsJson(lyricsJson);
        } catch (Exception ignored) {
            return out;
        }
    }

    HomeFeedResult parseMusicBrowseJson(String json, String activeMood) {
        HomeFeedResult result = new HomeFeedResult();
        if (json == null || json.isEmpty()) {
            return result;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return result;
        }
        List<CategoryChip> chips = new ArrayList<>();
        List<ShelfSection> shelves = new ArrayList<>();
        collectChipsRecursive(root, chips);
        collectMusicShelvesRecursive(root, shelves);
        if (!chips.isEmpty()) {
            chips.add(0, new CategoryChip("All", MOOD_ALL, activeMood.isEmpty()));
        }
        result.setChips(chips);
        result.setShelves(shelves);
        return result;
    }

    MixQueueResult parseMixNextJson(String json, String fallbackPlaylistId) {
        MixQueueResult out = new MixQueueResult();
        out.setPlaylistId(fallbackPlaylistId);
        if (json == null || json.isEmpty()) {
            return out;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return out;
        }
        List<MediaItem> tracks = new ArrayList<>();
        Set<String> seenIds = new LinkedHashSet<>();
        collectPlaylistPanelItems(root, tracks, seenIds, out);
        out.setTracks(tracks);
        return out;
    }

    List<LyricLine> parseLyricsJson(String json) {
        List<LyricLine> lines = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return lines;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return lines;
        }
        collectTimedLyricsRecursive(root, lines);
        if (!lines.isEmpty()) {
            return lines;
        }
        collectPlainLyricsRecursive(root, lines);
        return lines;
    }

    private HomeFeedResult buildFallbackMusicHome(String mood, String languageCode, String countryCode) {
        List<CategoryChip> chips = defaultMoodChips(mood);
        List<String> queries;
        switch (mood) {
            case MOOD_ENERGIZE:
                queries = Arrays.asList("Electronic Dance Mix 2025", "Upbeat Pop Hits Official");
                break;
            case MOOD_RELAX:
                queries = Arrays.asList("Chill Acoustic Music Official", "Lofi Jazz Relax Mix");
                break;
            case MOOD_WORKOUT:
                queries = Arrays.asList("Workout Gym Music Mix 2025", "Hip Hop Running Mix");
                break;
            case MOOD_FOCUS:
                queries = Arrays.asList("Deep Focus Instrumental Music", "Ambient Study Beats");
                break;
            case MOOD_PARTY:
                queries = Arrays.asList("Reggaeton Latin Party Hits", "Club Dance Hits Mix");
                break;
            case MOOD_ROCK:
                queries = Arrays.asList("Classic Rock Essentials", "Alternative Rock Anthems");
                break;
            case MOOD_ALL:
            default:
                queries = Arrays.asList(
                        "Pop Hits Music Official Audio",
                        "Top Music Videos Hits 2025",
                        "Chill Indie & Synthwave Mix",
                        "Latin & Rock Essentials");
                break;
        }

        List<CompletableFuture<ShelfSection>> futures = new ArrayList<>();
        for (String q : queries) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    List<MediaItem> items = standardClient.search(q, languageCode, countryCode);
                    List<MediaItem> musicList = new ArrayList<>();
                    for (MediaItem item : items) {
                        item.setMusicItem(true);
                        if (item.getPlaylistId() == null || item.getPlaylistId().isEmpty()) {
                            item.setPlaylistId("RD" + item.getVideoId());
                        }
                        musicList.add(item);
                    }
                    String shelfTitle = q.replace(" Official Audio", "").replace(" 2025", "");
                    ShelfSection section = new ShelfSection(shelfTitle, musicList);
                    section.setSquareCards(true);
                    return section;
                } catch (Exception e) {
                    ShelfSection empty = new ShelfSection(q, new ArrayList<>());
                    empty.setSquareCards(true);
                    return empty;
                }
            }));
        }

        List<ShelfSection> shelves = new ArrayList<>();
        for (CompletableFuture<ShelfSection> f : futures) {
            ShelfSection s = f.join();
            if (s != null && !s.getItems().isEmpty()) {
                shelves.add(s);
            }
        }
        HomeFeedResult res = new HomeFeedResult();
        res.setChips(chips);
        res.setShelves(shelves);
        return res;
    }

    private void collectChipsRecursive(JsonElement node, List<CategoryChip> out) {
        if (node == null || node.isJsonNull() || out.size() >= 10) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("chipCloudChipRenderer")) {
                JsonObject r = obj.getAsJsonObject("chipCloudChipRenderer");
                String label = readRunsText(r.get("text"));
                String params = "";
                if (r.has("navigationEndpoint")
                        && r.getAsJsonObject("navigationEndpoint").has("browseEndpoint")) {
                    JsonObject be = r.getAsJsonObject("navigationEndpoint").getAsJsonObject("browseEndpoint");
                    if (be.has("params")) {
                        params = be.get("params").getAsString();
                    }
                }
                boolean selected = r.has("isSelected") && r.get("isSelected").getAsBoolean();
                if (!label.isEmpty() && !params.isEmpty()) {
                    out.add(new CategoryChip(label, params, selected));
                }
            }
            for (String key : obj.keySet()) {
                collectChipsRecursive(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectChipsRecursive(el, out);
            }
        }
    }

    private void collectMusicShelvesRecursive(JsonElement node, List<ShelfSection> out) {
        if (node == null || node.isJsonNull() || out.size() >= 10) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("musicCarouselShelfRenderer")) {
                JsonObject shelf = obj.getAsJsonObject("musicCarouselShelfRenderer");
                String title = "";
                if (shelf.has("header")
                        && shelf.getAsJsonObject("header").has("musicCarouselShelfBasicHeaderRenderer")) {
                    JsonObject hdr = shelf.getAsJsonObject("header")
                            .getAsJsonObject("musicCarouselShelfBasicHeaderRenderer");
                    title = readRunsText(hdr.get("title"));
                }
                List<MediaItem> items = new ArrayList<>();
                if (shelf.has("contents") && shelf.get("contents").isJsonArray()) {
                    for (JsonElement el : shelf.getAsJsonArray("contents")) {
                        MediaItem item = parseMusicCardItem(el);
                        if (item != null && item.getVideoId() != null && !item.getVideoId().isEmpty()) {
                            items.add(item);
                        }
                    }
                }
                if (!items.isEmpty()) {
                    ShelfSection sec = new ShelfSection(title, items);
                    sec.setSquareCards(true);
                    out.add(sec);
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectMusicShelvesRecursive(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectMusicShelvesRecursive(el, out);
            }
        }
    }

    private MediaItem parseMusicCardItem(JsonElement el) {
        if (el == null || !el.isJsonObject()) {
            return null;
        }
        JsonObject root = el.getAsJsonObject();
        JsonObject twoRow = root.has("musicTwoRowItemRenderer")
                ? root.getAsJsonObject("musicTwoRowItemRenderer") : null;
        if (twoRow != null) {
            MediaItem item = new MediaItem();
            item.setMusicItem(true);
            item.setTitle(readRunsText(twoRow.get("title")));
            item.setChannelName(readRunsText(twoRow.get("subtitle")));
            item.setThumbnailUrl(extractLastThumbnail(twoRow.get("thumbnailRenderer")));
            if (twoRow.has("navigationEndpoint")
                    && twoRow.getAsJsonObject("navigationEndpoint").has("watchEndpoint")) {
                JsonObject we = twoRow.getAsJsonObject("navigationEndpoint").getAsJsonObject("watchEndpoint");
                if (we.has("videoId")) {
                    item.setVideoId(we.get("videoId").getAsString());
                }
                if (we.has("playlistId")) {
                    item.setPlaylistId(we.get("playlistId").getAsString());
                } else if (item.getVideoId() != null) {
                    item.setPlaylistId("RD" + item.getVideoId());
                }
                item.setMusicVideoType(parseMusicVideoType(we));
            }
            return item;
        }

        JsonObject resp = root.has("musicResponsiveListItemRenderer")
                ? root.getAsJsonObject("musicResponsiveListItemRenderer") : null;
        if (resp != null) {
            return parseResponsiveListItem(resp);
        }
        return null;
    }

    private List<MediaItem> parseMusicSearchItems(String json) {
        List<MediaItem> items = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return items;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return items;
        }
        collectResponsiveItemsRecursive(root, items);
        return items;
    }

    private void collectResponsiveItemsRecursive(JsonElement node, List<MediaItem> out) {
        if (node == null || node.isJsonNull() || out.size() >= 10) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("musicResponsiveListItemRenderer")) {
                MediaItem item = parseResponsiveListItem(obj.getAsJsonObject("musicResponsiveListItemRenderer"));
                if (item != null && item.getVideoId() != null && !item.getVideoId().isEmpty()) {
                    out.add(item);
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectResponsiveItemsRecursive(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectResponsiveItemsRecursive(el, out);
            }
        }
    }

    private MediaItem parseResponsiveListItem(JsonObject resp) {
        MediaItem item = new MediaItem();
        item.setMusicItem(true);
        item.setThumbnailUrl(extractLastThumbnail(resp.get("thumbnail")));
        if (resp.has("flexColumns") && resp.get("flexColumns").isJsonArray()) {
            JsonArray cols = resp.getAsJsonArray("flexColumns");
            if (cols.size() > 0 && cols.get(0).getAsJsonObject().has("musicResponsiveListItemFlexColumnRenderer")) {
                JsonObject c0 = cols.get(0).getAsJsonObject()
                        .getAsJsonObject("musicResponsiveListItemFlexColumnRenderer");
                item.setTitle(readRunsText(c0.get("text")));
                if (c0.has("text") && c0.getAsJsonObject("text").has("runs")) {
                    for (JsonElement run : c0.getAsJsonObject("text").getAsJsonArray("runs")) {
                        JsonObject r = run.getAsJsonObject();
                        if (r.has("navigationEndpoint")
                                && r.getAsJsonObject("navigationEndpoint").has("watchEndpoint")) {
                            JsonObject we = r.getAsJsonObject("navigationEndpoint").getAsJsonObject("watchEndpoint");
                            if (we.has("videoId")) {
                                item.setVideoId(we.get("videoId").getAsString());
                            }
                            if (we.has("playlistId")) {
                                item.setPlaylistId(we.get("playlistId").getAsString());
                            }
                            item.setMusicVideoType(parseMusicVideoType(we));
                        }
                    }
                }
            }
            if (cols.size() > 1 && cols.get(1).getAsJsonObject().has("musicResponsiveListItemFlexColumnRenderer")) {
                JsonObject c1 = cols.get(1).getAsJsonObject()
                        .getAsJsonObject("musicResponsiveListItemFlexColumnRenderer");
                item.setChannelName(readRunsText(c1.get("text")));
            }
        }
        if ((item.getVideoId() == null || item.getVideoId().isEmpty()) && resp.has("playlistItemData")) {
            JsonObject pid = resp.getAsJsonObject("playlistItemData");
            if (pid.has("videoId")) {
                item.setVideoId(pid.get("videoId").getAsString());
            }
        }
        return item;
    }

    private void collectPlaylistPanelItems(
            JsonElement node,
            List<MediaItem> tracks,
            Set<String> seenIds,
            MixQueueResult meta
    ) {
        if (node == null || node.isJsonNull()) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("playlistPanelRenderer")) {
                JsonObject panel = obj.getAsJsonObject("playlistPanelRenderer");
                if (panel.has("title")) {
                    String t = panel.get("title").isJsonPrimitive()
                            ? panel.get("title").getAsString()
                            : readRunsText(panel.get("title"));
                    if (!t.isEmpty()) {
                        meta.setTitle(t);
                    }
                }
                if (panel.has("playlistId") && !panel.get("playlistId").getAsString().isEmpty()) {
                    meta.setPlaylistId(panel.get("playlistId").getAsString());
                }
                if (panel.has("currentIndex")) {
                    meta.setCurrentIndex(panel.get("currentIndex").getAsInt());
                }
            }
            if (obj.has("playlistPanelVideoRenderer")) {
                JsonObject vr = obj.getAsJsonObject("playlistPanelVideoRenderer");
                String vid = vr.has("videoId") ? vr.get("videoId").getAsString() : "";
                if (!vid.isEmpty() && seenIds.add(vid)) {
                    MediaItem item = new MediaItem();
                    item.setVideoId(vid);
                    item.setPlaylistId(meta.getPlaylistId());
                    item.setMusicItem(true);
                    item.setTitle(readRunsText(vr.get("title")));
                    item.setChannelName(readRunsText(vr.get("shortBylineText")));
                    if (item.getChannelName() == null || item.getChannelName().isEmpty()) {
                        item.setChannelName(readRunsText(vr.get("longBylineText")));
                    }
                    item.setDurationText(readRunsText(vr.get("lengthText")));
                    item.setThumbnailUrl(extractLastThumbnail(vr.get("thumbnail")));
                    if (vr.has("navigationEndpoint")
                            && vr.getAsJsonObject("navigationEndpoint").has("watchEndpoint")) {
                        item.setMusicVideoType(parseMusicVideoType(
                                vr.getAsJsonObject("navigationEndpoint").getAsJsonObject("watchEndpoint")));
                    }
                    tracks.add(item);
                }
                return;
            }
            if (obj.has("nextRadioContinuationData")) {
                JsonObject cont = obj.getAsJsonObject("nextRadioContinuationData");
                if (cont.has("continuation") && meta.getContinuationToken().isEmpty()) {
                    meta.setContinuationToken(cont.get("continuation").getAsString());
                }
            }
            if (obj.has("nextContinuationData")) {
                JsonObject cont = obj.getAsJsonObject("nextContinuationData");
                if (cont.has("continuation") && meta.getContinuationToken().isEmpty()) {
                    meta.setContinuationToken(cont.get("continuation").getAsString());
                }
            }
            for (String key : obj.keySet()) {
                collectPlaylistPanelItems(obj.get(key), tracks, seenIds, meta);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectPlaylistPanelItems(el, tracks, seenIds, meta);
            }
        }
    }

    private String findLyricsBrowseId(String json) {
        if (json == null || json.isEmpty()) {
            return "";
        }
        int idx = json.indexOf("\"MPLYt");
        if (idx >= 0) {
            int end = json.indexOf('"', idx + 1);
            if (end > idx) {
                return json.substring(idx + 1, end);
            }
        }
        return "";
    }

    private void collectTimedLyricsRecursive(JsonElement node, List<LyricLine> out) {
        if (node == null || node.isJsonNull()) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("lyricLine") && obj.has("cueRange")) {
                String text = obj.get("lyricLine").getAsString().trim();
                JsonObject cue = obj.getAsJsonObject("cueRange");
                long start = cue.has("startTimeMilliseconds") ? Long.parseLong(cue.get("startTimeMilliseconds").getAsString()) : 0L;
                long end = cue.has("endTimeMilliseconds") ? Long.parseLong(cue.get("endTimeMilliseconds").getAsString()) : start + 4000L;
                if (!text.isEmpty()) {
                    out.add(new LyricLine(start, end, text));
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectTimedLyricsRecursive(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectTimedLyricsRecursive(el, out);
            }
        }
    }

    private void collectPlainLyricsRecursive(JsonElement node, List<LyricLine> out) {
        if (node == null || node.isJsonNull() || !out.isEmpty()) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("musicDescriptionShelfRenderer")) {
                JsonObject shelf = obj.getAsJsonObject("musicDescriptionShelfRenderer");
                String body = readRunsText(shelf.get("description"));
                if (!body.isEmpty()) {
                    String[] split = body.split("\\r?\\n");
                    long t = 0L;
                    for (String line : split) {
                        String trimmed = line.trim();
                        if (!trimmed.isEmpty()) {
                            out.add(new LyricLine(t, t + 4000L, trimmed));
                            t += 4000L;
                        }
                    }
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectPlainLyricsRecursive(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectPlainLyricsRecursive(el, out);
            }
        }
    }

    private static MediaItem.MusicVideoType parseMusicVideoType(JsonObject watchEndpoint) {
        if (watchEndpoint != null && watchEndpoint.has("watchEndpointMusicSupportedConfigs")) {
            JsonObject sup = watchEndpoint.getAsJsonObject("watchEndpointMusicSupportedConfigs");
            if (sup.has("watchEndpointMusicConfig")) {
                JsonObject cfg = sup.getAsJsonObject("watchEndpointMusicConfig");
                if (cfg.has("musicVideoType")) {
                    String t = cfg.get("musicVideoType").getAsString();
                    if ("MUSIC_VIDEO_TYPE_ATV".equals(t)) {
                        return MediaItem.MusicVideoType.ATV;
                    }
                    if ("MUSIC_VIDEO_TYPE_OMV".equals(t)) {
                        return MediaItem.MusicVideoType.OMV;
                    }
                    if ("MUSIC_VIDEO_TYPE_UGC".equals(t)) {
                        return MediaItem.MusicVideoType.UGC;
                    }
                }
            }
        }
        return MediaItem.MusicVideoType.NONE;
    }

    private static String readRunsText(JsonElement el) {
        if (el == null || !el.isJsonObject()) {
            return "";
        }
        JsonObject obj = el.getAsJsonObject();
        if (obj.has("simpleText")) {
            return obj.get("simpleText").getAsString();
        }
        if (obj.has("runs") && obj.get("runs").isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement run : obj.getAsJsonArray("runs")) {
                if (run.isJsonObject() && run.getAsJsonObject().has("text")) {
                    sb.append(run.getAsJsonObject().get("text").getAsString());
                }
            }
            return sb.toString().trim();
        }
        return "";
    }

    private static String extractLastThumbnail(JsonElement rootThumb) {
        if (rootThumb == null || !rootThumb.isJsonObject()) {
            return "";
        }
        JsonObject obj = rootThumb.getAsJsonObject();
        if (obj.has("musicThumbnailRenderer")) {
            obj = obj.getAsJsonObject("musicThumbnailRenderer");
        }
        if (obj.has("thumbnail") && obj.getAsJsonObject("thumbnail").has("thumbnails")) {
            JsonArray arr = obj.getAsJsonObject("thumbnail").getAsJsonArray("thumbnails");
            if (arr.size() > 0) {
                return arr.get(arr.size() - 1).getAsJsonObject().get("url").getAsString();
            }
        }
        if (obj.has("thumbnails") && obj.get("thumbnails").isJsonArray()) {
            JsonArray arr = obj.getAsJsonArray("thumbnails");
            if (arr.size() > 0) {
                return arr.get(arr.size() - 1).getAsJsonObject().get("url").getAsString();
            }
        }
        return "";
    }

    private boolean isSyntheticMood(String params) {
        return MOOD_ENERGIZE.equals(params)
                || MOOD_RELAX.equals(params)
                || MOOD_WORKOUT.equals(params)
                || MOOD_FOCUS.equals(params)
                || MOOD_PARTY.equals(params)
                || MOOD_ROCK.equals(params);
    }

    public static List<CategoryChip> defaultMoodChips(String activeParams) {
        String active = activeParams == null ? MOOD_ALL : activeParams;
        return Arrays.asList(
                new CategoryChip("All", MOOD_ALL, MOOD_ALL.equals(active)),
                new CategoryChip("Energize", MOOD_ENERGIZE, MOOD_ENERGIZE.equals(active)),
                new CategoryChip("Relax", MOOD_RELAX, MOOD_RELAX.equals(active)),
                new CategoryChip("Workout", MOOD_WORKOUT, MOOD_WORKOUT.equals(active)),
                new CategoryChip("Focus", MOOD_FOCUS, MOOD_FOCUS.equals(active)),
                new CategoryChip("Party", MOOD_PARTY, MOOD_PARTY.equals(active)),
                new CategoryChip("Rock", MOOD_ROCK, MOOD_ROCK.equals(active))
        );
    }

    private JsonObject buildMusicContextPayload(String languageCode, String countryCode) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "WEB_REMIX");
        client.addProperty("clientVersion", "1.20241127.01.00");
        client.addProperty("hl", languageCode == null || languageCode.isEmpty() ? "en" : languageCode);
        client.addProperty("gl", countryCode == null || countryCode.isEmpty() ? "US" : countryCode.toUpperCase(Locale.ROOT));
        JsonObject context = new JsonObject();
        context.add("client", client);
        JsonObject payload = new JsonObject();
        payload.add("context", context);
        return payload;
    }

    private JsonObject buildWebContextPayload(String languageCode, String countryCode) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "WEB");
        client.addProperty("clientVersion", "2.20241127.01.00");
        client.addProperty("hl", languageCode == null || languageCode.isEmpty() ? "en" : languageCode);
        client.addProperty("gl", countryCode == null || countryCode.isEmpty() ? "US" : countryCode.toUpperCase(Locale.ROOT));
        JsonObject context = new JsonObject();
        context.add("client", client);
        JsonObject payload = new JsonObject();
        payload.add("context", context);
        return payload;
    }

    private String postJson(String url, String jsonBody, String accessToken) throws IOException {
        Request.Builder rb = new Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Origin", url.contains("music.youtube.com")
                        ? "https://music.youtube.com" : "https://www.youtube.com")
                .post(RequestBody.create(jsonBody, JSON_TYPE));
        if (accessToken != null && !accessToken.isEmpty()) {
            rb.header("Authorization", "Bearer " + accessToken);
        }
        try (Response res = httpClient.newCall(rb.build()).execute()) {
            ResponseBody body = res.body();
            if (!res.isSuccessful()) {
                throw new IOException("Music InnerTube HTTP " + res.code());
            }
            return body != null ? body.string() : "";
        }
    }
}
