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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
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
    private static final String WEB_NEXT_URL = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false";

    public static final String MOOD_ALL = "";
    public static final String MOOD_ENERGIZE = "mood_energize";
    public static final String MOOD_RELAX = "mood_relax";
    public static final String MOOD_WORKOUT = "mood_workout";
    public static final String MOOD_FOCUS = "mood_focus";
    public static final String MOOD_PARTY = "mood_party";
    public static final String MOOD_ROCK = "mood_rock";

    private static final MediaType JSON_TYPE = MediaType.get("application/json; charset=utf-8");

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
        HomeFeedResult base = fetchGenericMusicHome(accessToken, chipParams, languageCode, countryCode);
        String mood = chipParams == null ? MOOD_ALL : chipParams;
        if (!mood.isEmpty()) {
            return base;
        }
        List<ShelfSection> personal = buildPersonalMusicShelves(
                accessToken, localMusicHistory, refreshSeed, languageCode, countryCode);
        if (!personal.isEmpty()) {
            List<ShelfSection> merged = new ArrayList<>(personal);
            merged.addAll(base.getShelves());
            base.setShelves(merged);
        }
        return base;
    }

    private List<ShelfSection> buildPersonalMusicShelves(
            String accessToken,
            List<MediaItem> localMusicHistory,
            int refreshSeed,
            String languageCode,
            String countryCode
    ) {
        List<ShelfSection> out = new ArrayList<>();
        List<MediaItem> liked = standardClient.fetchLikedMusicVideos(accessToken, 30);
        List<MediaItem> history = localMusicHistory == null ? new ArrayList<>() : localMusicHistory;
        List<MediaItem> seeds = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (MediaItem m : history) {
            if (m.getVideoId() != null && seen.add(m.getVideoId()) && seeds.size() < 3) {
                seeds.add(m);
            }
        }
        for (int i = 0; i < liked.size() && seeds.size() < 5; i++) {
            MediaItem m = liked.get((i + Math.abs(refreshSeed)) % liked.size());
            if (m.getVideoId() != null && seen.add(m.getVideoId())) {
                seeds.add(m);
            }
        }
        if (!history.isEmpty()) {
            out.add(musicShelf("Recently played", history));
        }
        if (!liked.isEmpty()) {
            out.add(musicShelf("Your liked music", liked));
        }
        List<CompletableFuture<ShelfSection>> futures = new ArrayList<>();
        for (MediaItem seed : seeds) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    MixQueueResult mix = fetchMixQueue(seed.getVideoId(), null, null, languageCode, countryCode);
                    List<MediaItem> tracks = new ArrayList<>();
                    for (MediaItem t : mix.getTracks()) {
                        if (!seed.getVideoId().equals(t.getVideoId())) {
                            tracks.add(t);
                        }
                    }
                    return tracks.isEmpty() ? null : musicShelf("More like " + seed.getTitle(), tracks);
                } catch (Exception e) {
                    return null;
                }
            }));
        }
        for (CompletableFuture<ShelfSection> f : futures) {
            ShelfSection s = f.join();
            if (s != null) {
                out.add(s);
            }
        }
        return out;
    }

    private ShelfSection musicShelf(String title, List<MediaItem> items) {
        List<MediaItem> copy = new ArrayList<>();
        for (MediaItem m : items) {
            m.setMusicItem(true);
            if (m.getPlaylistId() == null || m.getPlaylistId().isEmpty()) {
                m.setPlaylistId("RD" + m.getVideoId());
            }
            copy.add(m);
        }
        ShelfSection s = new ShelfSection(title, copy);
        s.setSquareCards(true);
        return s;
    }

    private HomeFeedResult fetchGenericMusicHome(
            String accessToken,
            String chipParams,
            String languageCode,
            String countryCode
    ) throws IOException {
        String activeMood = chipParams == null ? MOOD_ALL : chipParams;
        if (!isSyntheticMood(activeMood)) {
            try {
                JsonObject payload = buildMusicContextPayload(languageCode, countryCode);
                payload.addProperty("browseId", "FEmusic_home");
                if (!activeMood.isEmpty()) {
                    payload.addProperty("params", activeMood);
                }
                String json = postJson(MUSIC_BROWSE_URL, gson.toJson(payload), accessToken);
                HomeFeedResult parsed = parseMusicBrowseJson(json, activeMood);
                if (!parsed.getShelves().isEmpty()) {
                    if (parsed.getChips().isEmpty()) {
                        parsed.setChips(defaultMoodChips(activeMood));
                    }
                    return parsed;
                }
            } catch (Exception ignored) {
            }
        }
        return buildFallbackMusicHome(activeMood, languageCode, countryCode);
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
