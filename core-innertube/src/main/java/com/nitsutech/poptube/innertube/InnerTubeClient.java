package com.nitsutech.poptube.innertube;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.CategoryChip;
import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.PlaylistSummary;
import com.nitsutech.poptube.model.ShelfSection;
import com.nitsutech.poptube.model.VideoComment;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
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
 * YouTube InnerTube and Data API client supporting both unauthenticated feeds and OAuth Bearer sync.
 */
public class InnerTubeClient {

    public static final String CHIP_ALL = "";
    public static final String CHIP_MUSIC = "chip_music";
    public static final String CHIP_GAMING = "chip_gaming";
    public static final String CHIP_LIVE = "chip_live";
    public static final String CHIP_TECH = "chip_tech";
    public static final String CHIP_SPORTS = "chip_sports";

    private static final String BROWSE_URL = "https://www.youtube.com/youtubei/v1/browse?prettyPrint=false";
    private static final String SEARCH_URL = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false";
    private static final String NEXT_URL = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false";
    private static final String SUGGEST_URL = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=";
    private static final String LIVE_HUB_BROWSE_ID = "UC4R8DWoMoI7CAwX8_LjQHig";
    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final ExecutorService PARALLEL_POOL = Executors.newCachedThreadPool();

    private final OkHttpClient httpClient;
    private final Gson gson = new Gson();
    private final InnerTubeBrowseParser parser = new InnerTubeBrowseParser();

    public InnerTubeClient() {
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build();
    }

    public HomeFeedResult fetchHomeFeed(String chipParams, String languageCode, String countryCode) throws IOException {
        return fetchHomeFeed(null, chipParams, languageCode, countryCode, false, 0);
    }

    public HomeFeedResult fetchHomeFeed(
            String accessToken,
            String chipParams,
            String languageCode,
            String countryCode
    ) throws IOException {
        return fetchHomeFeed(accessToken, chipParams, languageCode, countryCode, false, 0);
    }

    public HomeFeedResult fetchHomeFeed(
            String accessToken,
            String chipParams,
            String languageCode,
            String countryCode,
            boolean hideShorts,
            int refreshSeed
    ) throws IOException {
        return fetchHomeFeed(accessToken, null, chipParams, languageCode, countryCode, hideShorts, refreshSeed);
    }

    public HomeFeedResult fetchHomeFeed(
            String accessToken,
            List<String> historyVideoIds,
            String chipParams,
            String languageCode,
            String countryCode,
            boolean hideShorts,
            int refreshSeed
    ) throws IOException {
        String activeChip = chipParams == null ? CHIP_ALL : chipParams;

        if (accessToken != null && !accessToken.isEmpty() && !isSyntheticChip(activeChip)) {
            HomeFeedResult authHome = buildAuthenticatedHomeFeed(
                    accessToken, historyVideoIds, defaultHomeChips(activeChip),
                    languageCode, countryCode, hideShorts, refreshSeed);
            if (!authHome.getShelves().isEmpty()) {
                return authHome;
            }
        }

        if (!activeChip.isEmpty() && isSyntheticChip(activeChip)) {
            return buildCategoryHomeFeed(activeChip, languageCode, countryCode);
        }

        return buildDefaultUnauthenticatedHome(
                defaultHomeChips(activeChip), languageCode, countryCode, hideShorts, refreshSeed);
    }

    public HomeFeedResult fetchShortsFeed(String languageCode, String countryCode, int refreshSeed) {
        return fetchShortsFeed(null, null, languageCode, countryCode, refreshSeed);
    }

    public HomeFeedResult fetchShortsFeed(
            String accessToken,
            List<String> seedVideoIds,
            String languageCode,
            String countryCode,
            int refreshSeed
    ) {
        HomeFeedResult res = new HomeFeedResult();
        String[] queriesA = {
                "#shorts trending",
                "#shorts humor comedia",
                "#shorts music dance",
                "#shorts curiosidades ciencia"
        };
        String[] queriesB = {
                "#shorts gaming highlights",
                "#shorts tech gadgets",
                "#shorts sports skills",
                "#shorts cine series"
        };
        String q1 = queriesA[Math.abs(refreshSeed) % queriesA.length];
        String q2 = queriesB[Math.abs(refreshSeed) % queriesB.length];

        CompletableFuture<List<MediaItem>> fPersonal = CompletableFuture.supplyAsync(() -> {
            List<MediaItem> pool = new ArrayList<>();
            List<String> seeds = seedVideoIds != null ? seedVideoIds : new ArrayList<>();
            if ((seeds.isEmpty()) && accessToken != null && !accessToken.isEmpty()) {
                List<MediaItem> liked = fetchLikedVideos(accessToken, 8);
                seeds = new ArrayList<>();
                for (MediaItem m : liked) {
                    if (m.getVideoId() != null) {
                        seeds.add(m.getVideoId());
                    }
                }
            }
            List<CompletableFuture<List<MediaItem>>> recFutures = new ArrayList<>();
            int maxSeeds = Math.min(5, seeds.size());
            for (int i = 0; i < maxSeeds; i++) {
                String sid = seeds.get((i + Math.abs(refreshSeed)) % seeds.size());
                recFutures.add(CompletableFuture.supplyAsync(
                        () -> filterStrictShorts(fetchRelatedNextItems(sid, languageCode, countryCode)),
                        PARALLEL_POOL));
            }
            if (accessToken != null && !accessToken.isEmpty()) {
                List<ChannelSubscription> subs = fetchSubscribedChannels(accessToken, 12);
                int subCap = Math.min(8, subs.size());
                for (int i = 0; i < subCap; i++) {
                    String up = toUploadsPlaylistId(subs.get(i).channelId);
                    if (!up.isEmpty()) {
                        recFutures.add(CompletableFuture.supplyAsync(
                                () -> filterStrictShorts(fetchPlaylistVideos(accessToken, up, 8)),
                                PARALLEL_POOL));
                    }
                }
            }
            List<List<MediaItem>> lists = new ArrayList<>();
            for (CompletableFuture<List<MediaItem>> rf : recFutures) {
                lists.add(rf.join());
            }
            return interleaveDiverseItems(lists, 2, 30);
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> f1 = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = filterStrictShorts(search(q1, languageCode, countryCode));
                return items.isEmpty() ? null : new ShelfSection("Shorts \u00B7 Trending", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);
        CompletableFuture<ShelfSection> f2 = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = filterStrictShorts(search(q2, languageCode, countryCode));
                return items.isEmpty() ? null : new ShelfSection("Shorts \u00B7 Highlights", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        List<ShelfSection> shelves = new ArrayList<>();
        List<MediaItem> forYou = fPersonal.join();
        if (!forYou.isEmpty()) {
            shelves.add(new ShelfSection("Shorts \u00B7 For You", forYou));
        }
        ShelfSection s1 = f1.join();
        ShelfSection s2 = f2.join();
        if (s1 != null) shelves.add(s1);
        if (s2 != null) shelves.add(s2);
        res.setShelves(shelves);
        return res;
    }

    public HomeFeedResult fetchPlaylistsFeed(
            String accessToken,
            String languageCode,
            String countryCode,
            int refreshSeed
    ) {
        HomeFeedResult res = new HomeFeedResult();
        List<ShelfSection> shelves = new ArrayList<>();
        if (accessToken != null && !accessToken.isEmpty()) {
            CompletableFuture<List<PlaylistSummary>> fPlaylists = CompletableFuture.supplyAsync(
                    () -> fetchUserPlaylists(accessToken), PARALLEL_POOL);
            CompletableFuture<List<MediaItem>> fLiked = CompletableFuture.supplyAsync(
                    () -> fetchLikedVideos(accessToken, 25), PARALLEL_POOL);
            List<PlaylistSummary> userPlaylists = fPlaylists.join();
            List<CompletableFuture<ShelfSection>> playlistFutures = new ArrayList<>();
            int maxPlaylists = Math.min(6, userPlaylists.size());
            for (int i = 0; i < maxPlaylists; i++) {
                PlaylistSummary pl = userPlaylists.get(i);
                playlistFutures.add(CompletableFuture.supplyAsync(() -> {
                    List<MediaItem> items = fetchPlaylistVideos(accessToken, pl.getPlaylistId(), 25);
                    if (items.isEmpty()) {
                        return null;
                    }
                    ShelfSection sec = new ShelfSection(pl.getTitle(), items);
                    sec.setBrowseId(pl.getPlaylistId());
                    return sec;
                }, PARALLEL_POOL));
            }
            for (CompletableFuture<ShelfSection> pf : playlistFutures) {
                ShelfSection sec = pf.join();
                if (sec != null) {
                    shelves.add(sec);
                }
            }
            List<MediaItem> likedItems = fLiked.join();
            if (!likedItems.isEmpty()) {
                shelves.add(new ShelfSection("Liked Videos", likedItems));
            }
        }
        if (shelves.size() < 2) {
            String[] playlistQueries = {"top music playlist mix", "best coding documentary series"};
            String pq = playlistQueries[Math.abs(refreshSeed) % playlistQueries.length];
            try {
                List<MediaItem> featured = search(pq, languageCode, countryCode);
                if (!featured.isEmpty()) {
                    shelves.add(new ShelfSection("Featured Playlists & Mixes", featured));
                }
            } catch (Exception ignored) {
            }
        }
        res.setShelves(shelves);
        return res;
    }

    public HomeFeedResult fetchSubscriptionsFeed(
            String accessToken,
            String languageCode,
            String countryCode
    ) throws IOException {
        HomeFeedResult result = new HomeFeedResult();
        if (accessToken == null || accessToken.isEmpty()) {
            return result;
        }
        List<ChannelSubscription> subs = fetchSubscribedChannels(accessToken, 40);
        List<ShelfSection> shelves = new ArrayList<>();
        if (!subs.isEmpty()) {
            int maxChannels = Math.min(24, subs.size());
            List<CompletableFuture<ShelfSection>> channelFutures = new ArrayList<>();
            for (int i = 0; i < maxChannels; i++) {
                ChannelSubscription sub = subs.get(i);
                String uploadsId = toUploadsPlaylistId(sub.channelId);
                if (uploadsId.isEmpty()) {
                    continue;
                }
                channelFutures.add(CompletableFuture.supplyAsync(() -> {
                    List<MediaItem> uploads = fetchPlaylistVideos(accessToken, uploadsId, 6);
                    return uploads.isEmpty() ? null : new ShelfSection(sub.title, uploads);
                }, PARALLEL_POOL));
            }
            List<ShelfSection> perChannelShelves = new ArrayList<>();
            List<MediaItem> mergedVideos = new ArrayList<>();
            List<MediaItem> mergedShorts = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            for (CompletableFuture<ShelfSection> cf : channelFutures) {
                ShelfSection sec = cf.join();
                if (sec != null && !sec.getItems().isEmpty()) {
                    perChannelShelves.add(sec);
                    for (MediaItem item : sec.getItems()) {
                        if (item.getVideoId() != null && seen.add(item.getVideoId())) {
                            if (item.isShortForm()) {
                                mergedShorts.add(item);
                            } else {
                                mergedVideos.add(item);
                            }
                        }
                    }
                }
            }
            sortNewestFirst(mergedVideos);
            sortNewestFirst(mergedShorts);
            List<MediaItem> diverseLatest = applyPerChannelCap(mergedVideos, 3, 36);
            if (!diverseLatest.isEmpty()) {
                shelves.add(new ShelfSection("Latest from Subscriptions", diverseLatest));
            }
            if (!mergedShorts.isEmpty()) {
                shelves.add(new ShelfSection("Shorts from Subscriptions",
                        new ArrayList<>(mergedShorts.subList(0, Math.min(24, mergedShorts.size())))));
            }
            int channelRowCap = Math.min(10, perChannelShelves.size());
            for (int i = 0; i < channelRowCap; i++) {
                shelves.add(perChannelShelves.get(i));
            }
        }
        if (shelves.isEmpty()) {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("browseId", "FEsubscriptions");
            String json = postJson(BROWSE_URL, gson.toJson(payload), accessToken);
            result = parser.parseBrowseResponse(json);
            if (result.getShelves().size() == 1 && result.getShelves().get(0).getItems().size() > 20) {
                result.setShelves(splitIntoTvShelves(result.getShelves().get(0).getItems()));
            }
            return result;
        }
        result.setShelves(shelves);
        return result;
    }

    public HomeFeedResult fetchAccountLibrary(
            String accessToken,
            String languageCode,
            String countryCode
    ) throws IOException {
        HomeFeedResult result = new HomeFeedResult();
        if (accessToken == null || accessToken.isEmpty()) {
            return result;
        }
        CompletableFuture<ShelfSection> fHistory = CompletableFuture.supplyAsync(() -> {
            String histPlaylist = fetchChannelWatchHistoryPlaylistId(accessToken);
            if (histPlaylist.isEmpty()) {
                return null;
            }
            List<MediaItem> items = fetchPlaylistVideos(accessToken, histPlaylist, 25);
            return items.isEmpty() ? null : new ShelfSection("Watch History", items);
        }, PARALLEL_POOL);
        CompletableFuture<ShelfSection> fLiked = CompletableFuture.supplyAsync(() -> {
            List<MediaItem> items = fetchLikedVideos(accessToken, 25);
            return items.isEmpty() ? null : new ShelfSection("Liked Videos", items);
        }, PARALLEL_POOL);
        CompletableFuture<List<ShelfSection>> fPlaylists = CompletableFuture.supplyAsync(() -> {
            List<PlaylistSummary> userPlaylists = fetchUserPlaylists(accessToken);
            List<ShelfSection> out = new ArrayList<>();
            int maxPl = Math.min(3, userPlaylists.size());
            List<CompletableFuture<ShelfSection>> tasks = new ArrayList<>();
            for (int i = 0; i < maxPl; i++) {
                PlaylistSummary pl = userPlaylists.get(i);
                tasks.add(CompletableFuture.supplyAsync(() -> {
                    List<MediaItem> items = fetchPlaylistVideos(accessToken, pl.getPlaylistId(), 20);
                    return items.isEmpty() ? null : new ShelfSection(pl.getTitle(), items);
                }, PARALLEL_POOL));
            }
            for (CompletableFuture<ShelfSection> t : tasks) {
                ShelfSection sec = t.join();
                if (sec != null) {
                    out.add(sec);
                }
            }
            return out;
        }, PARALLEL_POOL);

        List<ShelfSection> shelves = new ArrayList<>();
        ShelfSection history = fHistory.join();
        if (history != null && !history.getItems().isEmpty()) {
            shelves.add(history);
        }
        ShelfSection liked = fLiked.join();
        if (liked != null && !liked.getItems().isEmpty()) {
            shelves.add(liked);
        }
        shelves.addAll(fPlaylists.join());
        result.setShelves(shelves);
        return result;
    }

    public List<PlaylistSummary> fetchUserPlaylists(String accessToken) {
        List<PlaylistSummary> out = new ArrayList<>();
        if (accessToken == null || accessToken.isEmpty()) {
            return out;
        }
        String body = getJson(
                "https://www.googleapis.com/youtube/v3/playlists?part=snippet,contentDetails&mine=true&maxResults=25",
                accessToken);
        if (body.isEmpty()) {
            return out;
        }
        try {
            JsonObject root = gson.fromJson(body, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("items")) {
                    JsonObject obj = el.getAsJsonObject();
                    String id = obj.has("id") ? obj.get("id").getAsString() : "";
                    JsonObject snip = obj.getAsJsonObject("snippet");
                    String title = snip != null && snip.has("title") ? snip.get("title").getAsString() : "";
                    int count = 0;
                    if (obj.has("contentDetails") && obj.getAsJsonObject("contentDetails").has("itemCount")) {
                        count = obj.getAsJsonObject("contentDetails").get("itemCount").getAsInt();
                    }
                    out.add(new PlaylistSummary(id, title, count + " videos", ""));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private HomeFeedResult buildAuthenticatedHomeFeed(
            String accessToken,
            List<String> historyVideoIds,
            List<CategoryChip> chips,
            String languageCode,
            String countryCode,
            boolean hideShorts,
            int refreshSeed
    ) {
        CompletableFuture<List<ChannelSubscription>> fSubs = CompletableFuture.supplyAsync(
                () -> fetchSubscribedChannels(accessToken, 40), PARALLEL_POOL);
        CompletableFuture<List<MediaItem>> fLiked = CompletableFuture.supplyAsync(
                () -> fetchLikedVideos(accessToken, 20), PARALLEL_POOL);
        CompletableFuture<HomeFeedResult> fDiscovery = CompletableFuture.supplyAsync(
                () -> buildDefaultUnauthenticatedHome(chips, languageCode, countryCode, hideShorts, refreshSeed),
                PARALLEL_POOL);

        List<ChannelSubscription> subs = fSubs.join();
        List<MediaItem> liked = fLiked.join();
        List<ShelfSection> personalShelves = new ArrayList<>();
        Set<String> usedTitles = new LinkedHashSet<>();

        List<MediaItem> subVideos = new ArrayList<>();
        List<MediaItem> subShorts = new ArrayList<>();
        if (!subs.isEmpty()) {
            int maxChannels = Math.min(10, subs.size());
            int offset = subs.size() > maxChannels ? Math.abs(refreshSeed * 3) % subs.size() : 0;
            List<CompletableFuture<List<MediaItem>>> subFutures = new ArrayList<>();
            for (int i = 0; i < maxChannels; i++) {
                ChannelSubscription sub = subs.get((i + offset) % subs.size());
                String uploadsId = toUploadsPlaylistId(sub.channelId);
                if (!uploadsId.isEmpty()) {
                    subFutures.add(CompletableFuture.supplyAsync(
                            () -> fetchPlaylistVideos(accessToken, uploadsId, 6), PARALLEL_POOL));
                }
            }
            Set<String> seenIds = new LinkedHashSet<>();
            for (CompletableFuture<List<MediaItem>> sf : subFutures) {
                for (MediaItem item : sf.join()) {
                    if (item.getVideoId() != null && seenIds.add(item.getVideoId())) {
                        if (item.isShortForm()) {
                            subShorts.add(item);
                        } else {
                            subVideos.add(item);
                        }
                    }
                }
            }
            sortNewestFirst(subVideos);
            sortNewestFirst(subShorts);
        }

        // Seed YouTube's /next recommender from History + Likes + Subscribed uploads for true variety
        List<String> seeds = new ArrayList<>();
        Set<String> seedSet = new LinkedHashSet<>();
        if (historyVideoIds != null) {
            for (String hid : historyVideoIds) {
                if (hid != null && !hid.isEmpty() && seedSet.add(hid) && seeds.size() < 4) {
                    seeds.add(hid);
                }
            }
        }
        for (int i = 0; i < liked.size() && seeds.size() < 6; i++) {
            String lid = liked.get((i + Math.abs(refreshSeed)) % liked.size()).getVideoId();
            if (lid != null && !lid.isEmpty() && seedSet.add(lid)) {
                seeds.add(lid);
            }
        }
        for (int i = 0; i < subVideos.size() && seeds.size() < 8; i++) {
            String sid = subVideos.get(i).getVideoId();
            if (sid != null && !sid.isEmpty() && seedSet.add(sid)) {
                seeds.add(sid);
            }
        }

        List<CompletableFuture<List<MediaItem>>> nextFutures = new ArrayList<>();
        for (String sid : seeds) {
            nextFutures.add(CompletableFuture.supplyAsync(
                    () -> fetchRelatedNextItems(sid, languageCode, countryCode), PARALLEL_POOL));
        }
        List<List<MediaItem>> recVideoLists = new ArrayList<>();
        List<List<MediaItem>> recShortLists = new ArrayList<>();
        List<Boolean> recFromHistory = new ArrayList<>();
        int nfIdx = 0;
        for (CompletableFuture<List<MediaItem>> nf : nextFutures) {
            boolean fromHistory = historyVideoIds != null && historyVideoIds.contains(seeds.get(nfIdx++));
            List<MediaItem> raw = nf.join();
            List<MediaItem> vids = new ArrayList<>();
            List<MediaItem> shs = new ArrayList<>();
            for (MediaItem m : raw) {
                if (m.isShortForm()) {
                    shs.add(m);
                } else if (!seedSet.contains(m.getVideoId())) {
                    vids.add(m);
                }
            }
            if (!vids.isEmpty()) {
                recVideoLists.add(vids);
                recFromHistory.add(fromHistory);
            }
            if (!shs.isEmpty()) {
                recShortLists.add(shs);
            }
        }

        List<List<MediaItem>> histLists = new ArrayList<>();
        List<List<MediaItem>> otherLists = new ArrayList<>();
        for (int i = 0; i < recVideoLists.size(); i++) {
            (recFromHistory.get(i) ? histLists : otherLists).add(recVideoLists.get(i));
        }
        List<MediaItem> becauseWatched = interleaveDiverseItems(histLists, 2, 24);
        Set<String> bwIds = new LinkedHashSet<>();
        if (becauseWatched.size() >= 6) {
            for (MediaItem m : becauseWatched) {
                bwIds.add(m.getVideoId());
            }
            personalShelves.add(new ShelfSection("Because You Watched", becauseWatched));
            usedTitles.add("because you watched");
        }
        // Recommended For You: built from likes/subscription seeds and never repeats the shelf above
        List<List<MediaItem>> recSources = otherLists.isEmpty() ? histLists : otherLists;
        List<List<MediaItem>> dedupedSources = new ArrayList<>();
        for (List<MediaItem> src : recSources) {
            List<MediaItem> d = new ArrayList<>();
            for (MediaItem m : src) {
                if (!bwIds.contains(m.getVideoId())) {
                    d.add(m);
                }
            }
            dedupedSources.add(d);
        }
        List<MediaItem> recommended = interleaveDiverseItems(dedupedSources, 2, 40);
        if (!recommended.isEmpty()) {
            personalShelves.add(new ShelfSection("Recommended For You", recommended));
            usedTitles.add("recommended for you");
        }

        List<MediaItem> diverseSubs = applyPerChannelCap(subVideos, 3, 30);
        if (!diverseSubs.isEmpty()) {
            personalShelves.add(new ShelfSection("Recently Uploaded", diverseSubs));
            usedTitles.add("recently uploaded");
            usedTitles.add("from your subscriptions");
        }

        if (!hideShorts) {
            if (!subShorts.isEmpty()) {
                recShortLists.add(0, subShorts);
            }
            List<MediaItem> personalShorts = filterStrictShorts(interleaveDiverseItems(recShortLists, 2, 24));
            if (!personalShorts.isEmpty()) {
                personalShelves.add(new ShelfSection("Shorts", personalShorts));
                usedTitles.add("shorts");
            }
        }

        if (!liked.isEmpty()) {
            personalShelves.add(new ShelfSection("Liked Videos", liked));
            usedTitles.add("liked videos");
        }

        HomeFeedResult discovery = fDiscovery.join();
        for (ShelfSection sec : discovery.getShelves()) {
            String titleKey = sec.getTitle() != null ? sec.getTitle().toLowerCase(Locale.ROOT) : "";
            if (!usedTitles.contains(titleKey)) {
                personalShelves.add(sec);
                usedTitles.add(titleKey);
            }
        }
        HomeFeedResult out = new HomeFeedResult();
        out.setChips(chips);
        out.setShelves(personalShelves);
        return out;
    }

    private List<MediaItem> fetchRelatedNextItems(String videoId, String languageCode, String countryCode) {
        if (videoId == null || videoId.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("videoId", videoId);
            String json = postJson(NEXT_URL, gson.toJson(payload), null);
            return parser.parseSearchResponse(json);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * Fetches additional related items (used to extend a shelf row while the user scrolls it).
     * Items already in {@code existingIds} are skipped.
     */
    public List<MediaItem> fetchMoreRelated(
            List<String> seedVideoIds,
            Set<String> existingIds,
            boolean shortsOnly,
            String languageCode,
            String countryCode,
            int maxItems
    ) {
        List<CompletableFuture<List<MediaItem>>> futures = new ArrayList<>();
        for (String sid : seedVideoIds) {
            futures.add(CompletableFuture.supplyAsync(
                    () -> fetchRelatedNextItems(sid, languageCode, countryCode), PARALLEL_POOL));
        }
        List<List<MediaItem>> lists = new ArrayList<>();
        for (CompletableFuture<List<MediaItem>> f : futures) {
            List<MediaItem> filtered = new ArrayList<>();
            for (MediaItem m : f.join()) {
                if (m.getVideoId() == null || existingIds.contains(m.getVideoId())
                        || m.isShortForm() != shortsOnly) {
                    continue;
                }
                filtered.add(m);
            }
            lists.add(filtered);
        }
        return interleaveDiverseItems(lists, 3, maxItems);
    }

    private static List<MediaItem> applyPerChannelCap(List<MediaItem> source, int maxPerChannel, int totalCap) {
        List<MediaItem> out = new ArrayList<>();
        if (source == null) {
            return out;
        }
        Map<String, Integer> perChannelCounts = new HashMap<>();
        for (MediaItem item : source) {
            if (out.size() >= totalCap) {
                break;
            }
            String chKey = item.getChannelName() != null ? item.getChannelName().toLowerCase(Locale.ROOT) : "";
            int cur = chKey.isEmpty() ? 0 : perChannelCounts.getOrDefault(chKey, 0);
            if (!chKey.isEmpty() && cur >= maxPerChannel) {
                continue;
            }
            if (!chKey.isEmpty()) {
                perChannelCounts.put(chKey, cur + 1);
            }
            out.add(item);
        }
        return out;
    }

    private static List<MediaItem> interleaveDiverseItems(
            List<List<MediaItem>> sources,
            int maxPerChannel,
            int totalCap
    ) {
        List<MediaItem> out = new ArrayList<>();
        if (sources == null || sources.isEmpty()) {
            return out;
        }
        Set<String> seenIds = new LinkedHashSet<>();
        Map<String, Integer> channelCounts = new HashMap<>();
        int maxLen = 0;
        for (List<MediaItem> s : sources) {
            if (s != null && s.size() > maxLen) {
                maxLen = s.size();
            }
        }
        for (int idx = 0; idx < maxLen && out.size() < totalCap; idx++) {
            for (List<MediaItem> list : sources) {
                if (out.size() >= totalCap) {
                    break;
                }
                if (list == null || idx >= list.size()) {
                    continue;
                }
                MediaItem item = list.get(idx);
                if (item == null || item.getVideoId() == null || !seenIds.add(item.getVideoId())) {
                    continue;
                }
                String chKey = item.getChannelName() != null ? item.getChannelName().toLowerCase(Locale.ROOT) : "";
                int cur = chKey.isEmpty() ? 0 : channelCounts.getOrDefault(chKey, 0);
                if (!chKey.isEmpty() && cur >= maxPerChannel) {
                    continue;
                }
                if (!chKey.isEmpty()) {
                    channelCounts.put(chKey, cur + 1);
                }
                out.add(item);
            }
        }
        return out;
    }

    private List<ChannelSubscription> fetchSubscribedChannels(String accessToken, int maxResults) {
        List<ChannelSubscription> out = new ArrayList<>();
        Set<String> seenChannels = new LinkedHashSet<>();
        int remaining = Math.min(80, Math.max(1, maxResults));
        String pageToken = "";
        String activeOrder = "unread";
        for (int page = 0; page < 2 && remaining > 0; page++) {
            String url = "https://www.googleapis.com/youtube/v3/subscriptions?part=snippet&mine=true&maxResults="
                    + Math.min(50, remaining) + "&order=" + activeOrder
                    + (pageToken.isEmpty() ? "" : "&pageToken=" + pageToken);
            String json = getJson(url, accessToken);
            if (json.isEmpty() && page == 0 && "unread".equals(activeOrder)) {
                activeOrder = "relevance";
                url = "https://www.googleapis.com/youtube/v3/subscriptions?part=snippet&mine=true&maxResults="
                        + Math.min(50, remaining) + "&order=" + activeOrder;
                json = getJson(url, accessToken);
            }
            if (json.isEmpty()) {
                break;
            }
            try {
                JsonObject root = gson.fromJson(json, JsonObject.class);
                if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                    for (JsonElement el : root.getAsJsonArray("items")) {
                        JsonObject obj = el.getAsJsonObject();
                        if (!obj.has("snippet") || !obj.get("snippet").isJsonObject()) {
                            continue;
                        }
                        JsonObject snip = obj.getAsJsonObject("snippet");
                        String title = snip.has("title") ? snip.get("title").getAsString() : "";
                        String channelId = "";
                        if (snip.has("resourceId") && snip.get("resourceId").isJsonObject()) {
                            JsonObject resId = snip.getAsJsonObject("resourceId");
                            channelId = resId.has("channelId") ? resId.get("channelId").getAsString() : "";
                        }
                        if (!channelId.isEmpty() && !title.isEmpty() && seenChannels.add(channelId)) {
                            out.add(new ChannelSubscription(channelId, title));
                            remaining--;
                        }
                    }
                }
                pageToken = root != null && root.has("nextPageToken")
                        ? root.get("nextPageToken").getAsString() : "";
                if (pageToken.isEmpty()) {
                    break;
                }
            } catch (Exception ignored) {
                break;
            }
        }
        return out;
    }

    public List<MediaItem> fetchLikedMusicVideos(String accessToken, int maxResults) {
        if (accessToken == null || accessToken.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            String url = "https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics"
                    + "&myRating=like&maxResults=50";
            String json = getJson(url, accessToken);
            if (json.isEmpty()) {
                return new ArrayList<>();
            }
            JsonObject root = gson.fromJson(json, JsonObject.class);
            JsonArray items = root.has("items") ? root.getAsJsonArray("items") : new JsonArray();
            JsonArray kept = new JsonArray();
            for (JsonElement el : items) {
                JsonObject snip = el.getAsJsonObject().has("snippet")
                        ? el.getAsJsonObject().getAsJsonObject("snippet") : null;
                if (snip != null && snip.has("categoryId") && "10".equals(snip.get("categoryId").getAsString())) {
                    kept.add(el);
                }
            }
            root.add("items", kept);
            List<MediaItem> all = parseDataApiVideosList(gson.toJson(root));
            return all.size() > maxResults ? new ArrayList<>(all.subList(0, maxResults)) : all;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<MediaItem> fetchLikedVideos(String accessToken, int maxResults) {
        String url = "https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics"
                + "&myRating=like&maxResults=" + Math.min(50, Math.max(1, maxResults));
        String json = getJson(url, accessToken);
        if (json.isEmpty()) {
            return new ArrayList<>();
        }
        return parseDataApiVideosList(json);
    }

    public List<MediaItem> fetchPlaylistVideos(String accessToken, String playlistId, int maxResults) {
        List<MediaItem> items = new ArrayList<>();
        if (accessToken == null || accessToken.isEmpty() || playlistId == null || playlistId.isEmpty()) {
            return items;
        }
        String url = "https://www.googleapis.com/youtube/v3/playlistItems?part=snippet,contentDetails&playlistId="
                + playlistId + "&maxResults=" + Math.min(50, Math.max(1, maxResults));
        String json = getJson(url, accessToken);
        if (json.isEmpty()) {
            return items;
        }
        List<String> videoIds = new ArrayList<>();
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("items")) {
                    JsonObject obj = el.getAsJsonObject();
                    MediaItem parsed = parseDataApiPlaylistItem(obj);
                    if (parsed != null && parsed.getVideoId() != null && !parsed.getVideoId().isEmpty()) {
                        items.add(parsed);
                        videoIds.add(parsed.getVideoId());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (!videoIds.isEmpty()) {
            Map<String, MediaItem> details = fetchVideosByIds(accessToken, videoIds);
            for (MediaItem item : items) {
                MediaItem rich = details.get(item.getVideoId());
                if (rich != null) {
                    item.setDurationSeconds(rich.getDurationSeconds());
                    item.setDurationText(rich.getDurationText());
                    item.setViewCountText(rich.getViewCountText());
                    item.setLive(rich.isLive());
                    item.setShortForm(rich.isShortForm());
                    if ((item.getChannelName() == null || item.getChannelName().isEmpty())
                            && rich.getChannelName() != null) {
                        item.setChannelName(rich.getChannelName());
                    }
                }
            }
        }
        return items;
    }

    private Map<String, MediaItem> fetchVideosByIds(String accessToken, List<String> videoIds) {
        Map<String, MediaItem> out = new HashMap<>();
        if (videoIds == null || videoIds.isEmpty()) {
            return out;
        }
        int end = Math.min(50, videoIds.size());
        String joined = String.join(",", videoIds.subList(0, end));
        String url = "https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&id=" + joined;
        String json = getJson(url, accessToken);
        if (json.isEmpty()) {
            return out;
        }
        for (MediaItem m : parseDataApiVideosList(json)) {
            if (m.getVideoId() != null) {
                out.put(m.getVideoId(), m);
            }
        }
        return out;
    }

    private String fetchChannelWatchHistoryPlaylistId(String accessToken) {
        String json = getJson(
                "https://www.googleapis.com/youtube/v3/channels?part=contentDetails&mine=true",
                accessToken);
        if (json.isEmpty()) {
            return "";
        }
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                JsonArray arr = root.getAsJsonArray("items");
                if (arr.size() > 0) {
                    JsonObject ch = arr.get(0).getAsJsonObject();
                    if (ch.has("contentDetails") && ch.getAsJsonObject("contentDetails").has("relatedPlaylists")) {
                        JsonObject rp = ch.getAsJsonObject("contentDetails").getAsJsonObject("relatedPlaylists");
                        if (rp.has("watchHistory") && rp.get("watchHistory").isJsonPrimitive()) {
                            return rp.get("watchHistory").getAsString();
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private List<MediaItem> parseDataApiVideosList(String json) {
        List<MediaItem> out = new ArrayList<>();
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("items")) {
                    MediaItem m = parseDataApiVideo(el.getAsJsonObject());
                    if (m != null) {
                        out.add(m);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private MediaItem parseDataApiPlaylistItem(JsonObject obj) {
        if (obj == null || !obj.has("snippet") || !obj.get("snippet").isJsonObject()) {
            return null;
        }
        JsonObject snip = obj.getAsJsonObject("snippet");
        String title = snip.has("title") ? snip.get("title").getAsString() : "";
        if ("Private video".equalsIgnoreCase(title) || "Deleted video".equalsIgnoreCase(title)) {
            return null;
        }
        String videoId = "";
        if (obj.has("contentDetails") && obj.getAsJsonObject("contentDetails").has("videoId")) {
            videoId = obj.getAsJsonObject("contentDetails").get("videoId").getAsString();
        }
        if (videoId.isEmpty() && snip.has("resourceId") && snip.getAsJsonObject("resourceId").has("videoId")) {
            videoId = snip.getAsJsonObject("resourceId").get("videoId").getAsString();
        }
        if (videoId.isEmpty()) {
            return null;
        }
        MediaItem item = new MediaItem();
        item.setVideoId(videoId);
        item.setTitle(title);
        String channelTitle = snip.has("videoOwnerChannelTitle")
                ? snip.get("videoOwnerChannelTitle").getAsString()
                : (snip.has("channelTitle") ? snip.get("channelTitle").getAsString() : "");
        item.setChannelName(channelTitle);
        String channelId = snip.has("videoOwnerChannelId")
                ? snip.get("videoOwnerChannelId").getAsString()
                : (snip.has("channelId") ? snip.get("channelId").getAsString() : "");
        item.setChannelId(channelId);
        String publishedAt = "";
        if (obj.has("contentDetails") && obj.getAsJsonObject("contentDetails").has("videoPublishedAt")) {
            publishedAt = obj.getAsJsonObject("contentDetails").get("videoPublishedAt").getAsString();
        } else if (snip.has("publishedAt")) {
            publishedAt = snip.get("publishedAt").getAsString();
        }
        item.setPublishedTimeText(publishedAt);
        item.setThumbnailUrl(pickDataApiThumbnail(snip.get("thumbnails"), videoId));
        return item;
    }

    private MediaItem parseDataApiVideo(JsonObject obj) {
        if (obj == null) {
            return null;
        }
        String videoId = obj.has("id") && obj.get("id").isJsonPrimitive() ? obj.get("id").getAsString() : "";
        if (videoId.isEmpty() || !obj.has("snippet") || !obj.get("snippet").isJsonObject()) {
            return null;
        }
        JsonObject snip = obj.getAsJsonObject("snippet");
        MediaItem item = new MediaItem();
        item.setVideoId(videoId);
        String title = snip.has("title") ? snip.get("title").getAsString() : "";
        item.setTitle(title);
        item.setChannelName(snip.has("channelTitle") ? snip.get("channelTitle").getAsString() : "");
        item.setChannelId(snip.has("channelId") ? snip.get("channelId").getAsString() : "");
        item.setPublishedTimeText(snip.has("publishedAt") ? snip.get("publishedAt").getAsString() : "");
        item.setThumbnailUrl(pickDataApiThumbnail(snip.get("thumbnails"), videoId));
        String liveBroadcast = snip.has("liveBroadcastContent") ? snip.get("liveBroadcastContent").getAsString() : "";
        item.setLive("live".equalsIgnoreCase(liveBroadcast));

        if (obj.has("contentDetails") && obj.getAsJsonObject("contentDetails").has("duration")) {
            String iso = obj.getAsJsonObject("contentDetails").get("duration").getAsString();
            long secs = parseIsoDurationSeconds(iso);
            item.setDurationSeconds(secs);
            if (!item.isLive() && secs > 0) {
                item.setDurationText(formatDurationText(secs));
            }
            if (!item.isLive() && secs > 0 && secs <= 60) {
                item.setShortForm(true);
            }
        }
        if (obj.has("statistics") && obj.getAsJsonObject("statistics").has("viewCount")) {
            String rawViews = obj.getAsJsonObject("statistics").get("viewCount").getAsString();
            item.setViewCountText(formatCompactViews(rawViews));
        }
        return item;
    }

    private static String pickDataApiThumbnail(JsonElement thumbsEl, String videoId) {
        if (thumbsEl != null && thumbsEl.isJsonObject()) {
            JsonObject t = thumbsEl.getAsJsonObject();
            for (String key : Arrays.asList("maxres", "standard", "high", "medium", "default")) {
                if (t.has(key) && t.get(key).isJsonObject() && t.getAsJsonObject(key).has("url")) {
                    return t.getAsJsonObject(key).get("url").getAsString();
                }
            }
        }
        return "https://i.ytimg.com/vi/" + videoId + "/hq720.jpg";
    }

    static String toUploadsPlaylistId(String channelId) {
        if (channelId != null && channelId.startsWith("UC") && channelId.length() > 2) {
            return "UU" + channelId.substring(2);
        }
        return "";
    }

    static List<MediaItem> filterStrictShorts(List<MediaItem> raw) {
        List<MediaItem> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        for (MediaItem item : raw) {
            if (item == null || item.getVideoId() == null || item.getVideoId().isEmpty()) {
                continue;
            }
            if (item.isShortForm() && !item.isLive()
                    && (item.getDurationSeconds() <= 0 || item.getDurationSeconds() <= 180)) {
                out.add(item);
            }
        }
        return out;
    }

    static long parseIsoDurationSeconds(String iso) {
        if (iso == null || !iso.startsWith("PT")) {
            return 0L;
        }
        long total = 0L;
        long current = 0L;
        for (int i = 2; i < iso.length(); i++) {
            char c = iso.charAt(i);
            if (c >= '0' && c <= '9') {
                current = current * 10L + (c - '0');
            } else if (c == 'H') {
                total += current * 3600L;
                current = 0L;
            } else if (c == 'M') {
                total += current * 60L;
                current = 0L;
            } else if (c == 'S') {
                total += current;
                current = 0L;
            }
        }
        return total;
    }

    static String formatDurationText(long totalSeconds) {
        if (totalSeconds <= 0) {
            return "";
        }
        long h = totalSeconds / 3600L;
        long m = (totalSeconds % 3600L) / 60L;
        long s = totalSeconds % 60L;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    private static String formatCompactViews(String raw) {
        try {
            long count = Long.parseLong(raw);
            if (count >= 1_000_000L) {
                return String.format(Locale.US, "%.1fM views", count / 1_000_000.0);
            }
            if (count >= 1_000L) {
                return String.format(Locale.US, "%.0fK views", count / 1_000.0);
            }
            return count + " views";
        } catch (Exception ignored) {
            return "";
        }
    }

    private static void sortNewestFirst(List<MediaItem> items) {
        items.sort((a, b) -> {
            String pa = a.getPublishedTimeText() != null ? a.getPublishedTimeText() : "";
            String pb = b.getPublishedTimeText() != null ? b.getPublishedTimeText() : "";
            return pb.compareTo(pa);
        });
    }

    private String getJson(String url, String accessToken) {
        Request.Builder builder = new Request.Builder().url(url);
        if (accessToken != null && !accessToken.isEmpty()) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        try (Response response = httpClient.newCall(builder.build()).execute()) {
            ResponseBody responseBody = response.body();
            if (!response.isSuccessful() || responseBody == null) {
                return "";
            }
            return responseBody.string();
        } catch (Exception e) {
            return "";
        }
    }

    private static final class ChannelSubscription {
        final String channelId;
        final String title;

        ChannelSubscription(String channelId, String title) {
            this.channelId = channelId;
            this.title = title;
        }
    }

    public boolean rateVideo(String accessToken, String videoId, String rating) {
        if (accessToken == null || accessToken.isEmpty() || videoId == null || videoId.isEmpty()) {
            return false;
        }
        String url = "https://www.googleapis.com/youtube/v3/videos/rate?id="
                + videoId + "&rating=" + rating;
        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create(new byte[0], null))
                .header("Authorization", "Bearer " + accessToken)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            return response.isSuccessful();
        } catch (Exception e) {
            return false;
        }
    }

    public boolean addVideoToPlaylist(String accessToken, String playlistId, String videoId) {
        if (accessToken == null || accessToken.isEmpty() || playlistId == null || videoId == null) {
            return false;
        }
        JsonObject resourceId = new JsonObject();
        resourceId.addProperty("kind", "youtube#video");
        resourceId.addProperty("videoId", videoId);
        JsonObject snippet = new JsonObject();
        snippet.addProperty("playlistId", playlistId);
        snippet.add("resourceId", resourceId);
        JsonObject body = new JsonObject();
        body.add("snippet", snippet);

        Request request = new Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/playlistItems?part=snippet")
                .post(RequestBody.create(gson.toJson(body), JSON_MEDIA_TYPE))
                .header("Authorization", "Bearer " + accessToken)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            return response.isSuccessful();
        } catch (Exception e) {
            return false;
        }
    }

    public List<VideoComment> fetchVideoComments(String videoId, String languageCode, String countryCode) {
        List<VideoComment> comments = new ArrayList<>();
        try {
            JsonObject nextPayload = buildWebContextPayload(languageCode, countryCode);
            nextPayload.addProperty("videoId", videoId);
            String nextJson = postJson(NEXT_URL, gson.toJson(nextPayload), null);
            String token = findCommentsContinuation(nextJson);
            if (token.isEmpty()) {
                return comments;
            }
            JsonObject contPayload = buildWebContextPayload(languageCode, countryCode);
            contPayload.addProperty("continuation", token);
            String commentsJson = postJson(NEXT_URL, gson.toJson(contPayload), null);
            parseCommentThreads(commentsJson, comments);
        } catch (Exception ignored) {
        }
        return comments;
    }

    String findCommentsContinuation(String json) {
        if (json == null || json.isEmpty()) {
            return "";
        }
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null) {
                String astToken = findCommentsTokenRecursive(root);
                if (!astToken.isEmpty()) {
                    return astToken;
                }
            }
        } catch (Exception ignored) {
        }
        int idx = json.indexOf("comments-section");
        if (idx < 0) {
            idx = json.indexOf("comment-item-section");
        }
        if (idx < 0) {
            return "";
        }
        int subStart = Math.max(0, idx - 1400);
        int subEnd = Math.min(json.length(), idx + 1400);
        String slice = json.substring(subStart, subEnd);
        int tokIdx = slice.lastIndexOf("\"token\":\"");
        if (tokIdx < 0) {
            tokIdx = slice.indexOf("\"continuation\":\"");
            if (tokIdx >= 0) {
                int start = tokIdx + 16;
                int end = slice.indexOf('"', start);
                if (end > start) {
                    return slice.substring(start, end);
                }
            }
            return "";
        }
        int start = tokIdx + 9;
        int end = slice.indexOf('"', start);
        if (end > start) {
            return slice.substring(start, end);
        }
        return "";
    }

    private String findCommentsTokenRecursive(JsonElement node) {
        if (node == null || node.isJsonNull()) {
            return "";
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            String sectionId = obj.has("sectionIdentifier") ? obj.get("sectionIdentifier").getAsString() : "";
            String targetId = obj.has("targetId") ? obj.get("targetId").getAsString() : "";
            String panelId = obj.has("panelIdentifier") ? obj.get("panelIdentifier").getAsString() : "";
            if ("comment-item-section".equals(sectionId)
                    || "comments-section".equals(targetId)
                    || "engagement-panel-comments-section".equals(panelId)
                    || "engagement-panel-comments-section".equals(targetId)) {
                String token = extractContinuationTokenRecursive(obj);
                if (!token.isEmpty()) {
                    return token;
                }
            }
            for (String key : obj.keySet()) {
                String found = findCommentsTokenRecursive(obj.get(key));
                if (!found.isEmpty()) {
                    return found;
                }
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                String found = findCommentsTokenRecursive(el);
                if (!found.isEmpty()) {
                    return found;
                }
            }
        }
        return "";
    }

    private String extractContinuationTokenRecursive(JsonElement node) {
        if (node == null || node.isJsonNull()) {
            return "";
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("continuationCommand") && obj.get("continuationCommand").isJsonObject()) {
                JsonObject cc = obj.getAsJsonObject("continuationCommand");
                if (cc.has("token")) {
                    return cc.get("token").getAsString();
                }
            }
            if (obj.has("nextContinuationData") && obj.get("nextContinuationData").isJsonObject()) {
                JsonObject ncd = obj.getAsJsonObject("nextContinuationData");
                if (ncd.has("continuation")) {
                    return ncd.get("continuation").getAsString();
                }
            }
            for (String key : obj.keySet()) {
                String found = extractContinuationTokenRecursive(obj.get(key));
                if (!found.isEmpty()) {
                    return found;
                }
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                String found = extractContinuationTokenRecursive(el);
                if (!found.isEmpty()) {
                    return found;
                }
            }
        }
        return "";
    }

    void parseCommentThreads(String json, List<VideoComment> out) {
        if (json == null || json.isEmpty()) {
            return;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return;
        }
        collectCommentsRecursive(root, out);
    }

    private void collectCommentsRecursive(JsonElement node, List<VideoComment> out) {
        if (node == null || node.isJsonNull() || out.size() >= 40) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("commentEntityPayload")) {
                JsonObject payload = obj.getAsJsonObject("commentEntityPayload");
                JsonObject props = payload.getAsJsonObject("properties");
                JsonObject author = payload.getAsJsonObject("author");
                JsonObject toolbar = payload.getAsJsonObject("toolbar");
                if (props != null) {
                    String text = "";
                    if (props.has("content") && props.get("content").isJsonObject()) {
                        JsonObject contentObj = props.getAsJsonObject("content");
                        if (contentObj.has("content")) {
                            text = contentObj.get("content").getAsString();
                        }
                    }
                    String published = props.has("publishedTime") ? props.get("publishedTime").getAsString() : "";
                    String authorName = author != null && author.has("displayName")
                            ? author.get("displayName").getAsString() : "";
                    String likes = toolbar != null && toolbar.has("likeCountNotliked")
                            ? toolbar.get("likeCountNotliked").getAsString() : "";
                    if (!text.isEmpty()) {
                        out.add(new VideoComment(authorName, published, text, likes));
                    }
                }
                return;
            }
            if (obj.has("commentRenderer")) {
                JsonObject cr = obj.getAsJsonObject("commentRenderer");
                String authorName = readLegacyText(cr.get("authorText"));
                String published = readLegacyText(cr.get("publishedTimeText"));
                String text = readLegacyText(cr.get("contentText"));
                String likes = readLegacyText(cr.get("voteCount"));
                if (!text.isEmpty()) {
                    out.add(new VideoComment(authorName, published, text, likes));
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectCommentsRecursive(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectCommentsRecursive(el, out);
            }
        }
    }

    private String readLegacyText(JsonElement el) {
        if (el == null || el.isJsonNull() || !el.isJsonObject()) {
            return "";
        }
        JsonObject obj = el.getAsJsonObject();
        if (obj.has("simpleText")) {
            return obj.get("simpleText").getAsString();
        }
        if (obj.has("runs") && obj.get("runs").isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement runEl : obj.getAsJsonArray("runs")) {
                if (runEl.isJsonObject() && runEl.getAsJsonObject().has("text")) {
                    sb.append(runEl.getAsJsonObject().get("text").getAsString());
                }
            }
            return sb.toString();
        }
        return "";
    }

    public HomeFeedResult fetchLiveHubFeed(String languageCode, String countryCode) throws IOException {
        JsonObject payload = buildWebContextPayload(languageCode, countryCode);
        payload.addProperty("browseId", LIVE_HUB_BROWSE_ID);
        String responseJson = postJson(BROWSE_URL, gson.toJson(payload), null);
        HomeFeedResult result = parser.parseBrowseResponse(responseJson);
        if (result.getShelves().size() == 1 && result.getShelves().get(0).getItems().size() > 10) {
            List<MediaItem> liveItems = result.getShelves().get(0).getItems();
            List<ShelfSection> shelves = new ArrayList<>();
            shelves.add(new ShelfSection("Live Now", liveItems.subList(0, Math.min(24, liveItems.size()))));
            if (liveItems.size() > 24) {
                shelves.add(new ShelfSection("More Live Streams", liveItems.subList(24, Math.min(48, liveItems.size()))));
            }
            result.setShelves(shelves);
        }
        return result;
    }

    public HomeFeedResult fetchMusicPreviewFeed(String languageCode, String countryCode) throws IOException {
        HomeFeedResult result = new HomeFeedResult();
        List<MediaItem> picks = search("official music video", languageCode, countryCode);
        List<MediaItem> mixes = search("youtube music mix playlist", languageCode, countryCode);
        List<ShelfSection> shelves = new ArrayList<>();
        if (!picks.isEmpty()) {
            ShelfSection quickPicks = new ShelfSection("Quick Picks", picks);
            quickPicks.setSquareCards(true);
            shelves.add(quickPicks);
        }
        if (!mixes.isEmpty()) {
            ShelfSection mixShelf = new ShelfSection("Music Mixes & Live Sessions", mixes);
            mixShelf.setSquareCards(true);
            shelves.add(mixShelf);
        }
        result.setShelves(shelves);
        return result;
    }

    public static final class SearchPageResult {
        private final List<MediaItem> items;
        private final String continuationToken;

        public SearchPageResult(List<MediaItem> items, String continuationToken) {
            this.items = items == null ? new ArrayList<>() : items;
            this.continuationToken = continuationToken;
        }

        public List<MediaItem> getItems() {
            return items;
        }

        public String getContinuationToken() {
            return continuationToken;
        }
    }

    public List<MediaItem> search(String query, String languageCode, String countryCode) throws IOException {
        return searchFirstPage(query, languageCode, countryCode).getItems();
    }

    public SearchPageResult searchFirstPage(String query, String languageCode, String countryCode) throws IOException {
        return searchFirstPage(query, languageCode, countryCode, 30);
    }

    public SearchPageResult searchFirstPage(
            String query,
            String languageCode,
            String countryCode,
            int minItems
    ) throws IOException {
        JsonObject payload = buildWebContextPayload(languageCode, countryCode);
        payload.addProperty("query", query);
        String responseJson = postJson(SEARCH_URL, gson.toJson(payload), null);
        List<MediaItem> items = new ArrayList<>(parser.parseSearchResponse(responseJson));
        String nextToken = extractContinuationTokenRecursive(gson.fromJson(responseJson, JsonObject.class));
        for (int page = 0; page < 2 && items.size() < minItems && nextToken != null && !nextToken.isEmpty(); page++) {
            try {
                SearchPageResult pageResult = searchMore(nextToken, languageCode, countryCode);
                int before = items.size();
                for (MediaItem extra : pageResult.getItems()) {
                    if (!containsVideoId(items, extra.getVideoId())) {
                        items.add(extra);
                    }
                }
                nextToken = pageResult.getContinuationToken();
                if (items.size() == before) {
                    break;
                }
            } catch (Exception ignored) {
                break;
            }
        }
        return new SearchPageResult(items, nextToken);
    }

    public SearchPageResult searchMore(String continuationToken, String languageCode, String countryCode) throws IOException {
        if (continuationToken == null || continuationToken.isEmpty()) {
            return new SearchPageResult(new ArrayList<>(), null);
        }
        JsonObject contPayload = buildWebContextPayload(languageCode, countryCode);
        contPayload.addProperty("continuation", continuationToken);
        String nextJson = postJson(SEARCH_URL, gson.toJson(contPayload), null);
        List<MediaItem> items = new ArrayList<>(parser.parseSearchResponse(nextJson));
        String nextCont = extractContinuationTokenRecursive(gson.fromJson(nextJson, JsonObject.class));
        return new SearchPageResult(items, nextCont);
    }

    private static boolean containsVideoId(List<MediaItem> list, String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return true;
        }
        for (MediaItem m : list) {
            if (videoId.equals(m.getVideoId())) {
                return true;
            }
        }
        return false;
    }

    public List<String> fetchSearchSuggestions(String query) throws IOException {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>();
        }
        String encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name());
        Request request = new Request.Builder()
                .url(SUGGEST_URL + encoded)
                .header("User-Agent", "Mozilla/5.0")
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return new ArrayList<>();
            }
            return parser.parseSearchSuggestions(body.string());
        }
    }

    private HomeFeedResult buildDefaultUnauthenticatedHome(
            List<CategoryChip> chips,
            String languageCode,
            String countryCode,
            boolean hideShorts,
            int refreshSeed
    ) {
        HomeFeedResult out = new HomeFeedResult();
        out.setChips(chips);
        String regionLabel = countryCode != null && !countryCode.isEmpty() ? countryCode : "US";
        String[] popVariants = {"trending videos " + regionLabel, "popular videos today " + regionLabel, "viral videos " + regionLabel};
        String popQuery = popVariants[Math.abs(refreshSeed) % popVariants.length];

        CompletableFuture<ShelfSection> fPopular = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search(popQuery, languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Recommended", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fShorts = hideShorts
                ? CompletableFuture.completedFuture(null)
                : CompletableFuture.supplyAsync(() -> {
                    try {
                        String sq = refreshSeed % 2 == 0 ? "#shorts trending" : "#shorts viral funny";
                        List<MediaItem> items = filterStrictShorts(search(sq, languageCode, countryCode));
                        return items.isEmpty() ? null : new ShelfSection("Shorts", items);
                    } catch (Exception e) {
                        return null;
                    }
                }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fLive = CompletableFuture.supplyAsync(() -> {
            try {
                HomeFeedResult liveHub = fetchLiveHubFeed(languageCode, countryCode);
                return liveHub.getShelves().isEmpty() ? null : liveHub.getShelves().get(0);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fMusic = CompletableFuture.supplyAsync(() -> {
            try {
                String mq = refreshSeed % 2 == 0 ? "official music video" : "top hits music 2026";
                List<MediaItem> items = search(mq, languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Music", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fGaming = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search("gaming highlights", languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Gaming", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fTech = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search("technology hardware review", languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Technology & Reviews", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fEntertainment = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search("viral documentary podcast", languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Entertainment & Podcasts", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fSports = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search("sports highlights goals", languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Sports", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        List<ShelfSection> shelves = new ArrayList<>();
        for (CompletableFuture<ShelfSection> f : Arrays.asList(
                fPopular, fShorts, fLive, fMusic, fGaming, fTech, fEntertainment, fSports)) {
            ShelfSection s = f.join();
            if (s != null) {
                shelves.add(s);
            }
        }
        out.setShelves(shelves);
        return out;
    }

    private HomeFeedResult buildCategoryHomeFeed(
            String chipKey,
            String languageCode,
            String countryCode
    ) throws IOException {
        HomeFeedResult result = new HomeFeedResult();
        result.setChips(defaultHomeChips(chipKey));

        if (CHIP_LIVE.equals(chipKey)) {
            HomeFeedResult live = fetchLiveHubFeed(languageCode, countryCode);
            result.setShelves(live.getShelves());
            if (result.getShelves().isEmpty()) {
                List<MediaItem> fallback = search("live stream", languageCode, countryCode);
                if (!fallback.isEmpty()) {
                    result.setShelves(splitIntoTvShelves(fallback));
                }
            }
            return result;
        }

        String primaryQuery;
        String secondaryQuery;
        String primaryTitle;
        String secondaryTitle;
        switch (chipKey) {
            case CHIP_MUSIC:
                primaryQuery = "official music video";
                secondaryQuery = "live music session acoustic";
                primaryTitle = "Top Music Videos";
                secondaryTitle = "Live Sessions & Performances";
                break;
            case CHIP_GAMING:
                primaryQuery = "gaming gameplay walkthrough";
                secondaryQuery = "esports tournament highlights";
                primaryTitle = "Gaming";
                secondaryTitle = "Esports & Highlights";
                break;
            case CHIP_TECH:
                primaryQuery = "technology review 4k";
                secondaryQuery = "software engineering hardware";
                primaryTitle = "Tech & Reviews";
                secondaryTitle = "Hardware & Science";
                break;
            case CHIP_SPORTS:
                primaryQuery = "sports highlights today";
                secondaryQuery = "football goals highlights";
                primaryTitle = "Sports Highlights";
                secondaryTitle = "Top Plays";
                break;
            default:
                return buildDefaultUnauthenticatedHome(
                        result.getChips(), languageCode, countryCode, false, 0);
        }

        CompletableFuture<ShelfSection> fPrimary = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search(primaryQuery, languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection(primaryTitle, items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fSecondary = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search(secondaryQuery, languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection(secondaryTitle, items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        CompletableFuture<ShelfSection> fTertiary = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search(primaryQuery + " 4k", languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection(primaryTitle + " \u00B7 More", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);

        List<ShelfSection> shelves = new ArrayList<>();
        ShelfSection s1 = fPrimary.join();
        ShelfSection s2 = fSecondary.join();
        ShelfSection s3 = fTertiary.join();
        if (s1 != null) {
            shelves.add(s1);
        }
        if (s2 != null) {
            shelves.add(s2);
        }
        if (s3 != null) {
            shelves.add(s3);
        }
        result.setShelves(shelves);
        return result;
    }

    private static boolean isSyntheticChip(String chipParams) {
        return CHIP_MUSIC.equals(chipParams)
                || CHIP_GAMING.equals(chipParams)
                || CHIP_LIVE.equals(chipParams)
                || CHIP_TECH.equals(chipParams)
                || CHIP_SPORTS.equals(chipParams);
    }

    private String postJson(String url, String jsonBody, String accessToken) throws IOException {
        RequestBody body = RequestBody.create(jsonBody, JSON_MEDIA_TYPE);
        Request.Builder builder = new Request.Builder()
                .url(url)
                .post(body)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36");
        if (accessToken != null && !accessToken.isEmpty()) {
            builder.header("Authorization", "Bearer " + accessToken);
        }

        try (Response response = httpClient.newCall(builder.build()).execute()) {
            ResponseBody responseBody = response.body();
            if (!response.isSuccessful() || responseBody == null) {
                return "";
            }
            return responseBody.string();
        }
    }

    private JsonObject buildWebContextPayload(String languageCode, String countryCode) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "WEB");
        client.addProperty("clientVersion", "2.20260101.00.00");
        client.addProperty("hl", languageCode != null && !languageCode.isEmpty() ? languageCode : "en");
        client.addProperty("gl", countryCode != null && !countryCode.isEmpty() ? countryCode : "US");

        JsonObject context = new JsonObject();
        context.add("client", client);

        JsonObject payload = new JsonObject();
        payload.add("context", context);
        return payload;
    }

    private static List<ShelfSection> splitIntoTvShelves(List<MediaItem> flatItems) {
        List<ShelfSection> shelves = new ArrayList<>();
        int chunkSize = 20;
        for (int i = 0; i < flatItems.size(); i += chunkSize) {
            int end = Math.min(i + chunkSize, flatItems.size());
            String title = i == 0 ? "Recommended" : (i == chunkSize ? "Trending Now" : "More to Watch");
            shelves.add(new ShelfSection(title, flatItems.subList(i, end)));
        }
        return shelves;
    }

    public static List<CategoryChip> defaultHomeChips(String activeParams) {
        return Arrays.asList(
                new CategoryChip("All", CHIP_ALL, activeParams == null || activeParams.isEmpty()),
                new CategoryChip("Music", CHIP_MUSIC, CHIP_MUSIC.equals(activeParams)),
                new CategoryChip("Gaming", CHIP_GAMING, CHIP_GAMING.equals(activeParams)),
                new CategoryChip("Live", CHIP_LIVE, CHIP_LIVE.equals(activeParams)),
                new CategoryChip("Tech", CHIP_TECH, CHIP_TECH.equals(activeParams)),
                new CategoryChip("Sports", CHIP_SPORTS, CHIP_SPORTS.equals(activeParams))
        );
    }
}
