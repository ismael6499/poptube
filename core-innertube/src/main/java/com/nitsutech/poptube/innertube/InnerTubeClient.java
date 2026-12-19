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

import okhttp3.Dispatcher;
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

    private static final String BROWSE_URL = "https://youtubei.googleapis.com/youtubei/v1/browse?prettyPrint=false";
    private static final String SEARCH_URL = "https://youtubei.googleapis.com/youtubei/v1/search?prettyPrint=false";
    private static final String NEXT_URL = "https://youtubei.googleapis.com/youtubei/v1/next?prettyPrint=false";
    private static final String PLAYER_URL = "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false";
    private static final String VISITOR_ID_URL = "https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false";
    private static final String INNERTUBE_API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8";
    private static final String COBALT_USER_AGENT = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)";
    private static final String SUGGEST_URL = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=";
    private static final String LIVE_HUB_BROWSE_ID = "UC4R8DWoMoI7CAwX8_LjQHig";
    private static final String SEARCH_PARAMS_PLAYLISTS = "EgIQAw==";
    private static final String SEARCH_PARAMS_LIVE = "EgJAAQ==";
    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final ExecutorService PARALLEL_POOL = Executors.newCachedThreadPool();

    private final OkHttpClient httpClient;
    private final Gson gson = new Gson();
    private final InnerTubeBrowseParser parser = new InnerTubeBrowseParser();
    private final HomePersonalizationEngine personalization = new HomePersonalizationEngine();
    private final Map<String, String> cachedVideoCategories = new HashMap<>();
    private volatile String cachedCategoryLocale = "";
    private volatile String cachedVisitorData = "";

    private static final long ACCOUNT_SIGNAL_CACHE_TTL_MS = 5 * 60 * 1000L;
    private final Object accountSignalLock = new Object();
    private String cachedSignalsTokenKey = "";
    private long cachedSubsTimestampMs = 0L;
    private List<ChannelSubscription> cachedSubs = new ArrayList<>();
    private long cachedLikedTimestampMs = 0L;
    private List<HomePersonalizationEngine.VideoSignal> cachedLikedSignals = new ArrayList<>();
    private final Map<String, String> cachedChannelAvatars = new HashMap<>();

    public InnerTubeClient() {
        Dispatcher dispatcher = new Dispatcher();
        dispatcher.setMaxRequests(12);
        dispatcher.setMaxRequestsPerHost(4);
        this.httpClient = new OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .protocols(Arrays.asList(okhttp3.Protocol.HTTP_1_1))
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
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
        return fetchHomeFeed(
                accessToken, historyVideoIds, null, null,
                chipParams, languageCode, countryCode, hideShorts, refreshSeed);
    }

    public interface PartialHomeListener {
        void onInitialShelvesReady(HomeFeedResult partialResult);
    }

    public HomeFeedResult fetchHomeFeed(
            String accessToken,
            List<String> historyVideoIds,
            List<MediaItem> historyItems,
            List<String> searchHistory,
            String chipParams,
            String languageCode,
            String countryCode,
            boolean hideShorts,
            int refreshSeed
    ) throws IOException {
        return fetchHomeFeed(
                accessToken, historyVideoIds, historyItems, searchHistory,
                chipParams, languageCode, countryCode, hideShorts, refreshSeed, null);
    }

    public HomeFeedResult fetchHomeFeed(
            String accessToken,
            List<String> historyVideoIds,
            List<MediaItem> historyItems,
            List<String> searchHistory,
            String chipParams,
            String languageCode,
            String countryCode,
            boolean hideShorts,
            int refreshSeed,
            PartialHomeListener partialListener
    ) throws IOException {
        String activeChip = chipParams == null ? CHIP_ALL : chipParams;

        if (!activeChip.isEmpty() && isSyntheticChip(activeChip)) {
            return buildCategoryHomeFeed(activeChip, languageCode, countryCode);
        }

        if ((accessToken != null && !accessToken.isEmpty())
                || (historyItems != null && !historyItems.isEmpty())
                || (searchHistory != null && !searchHistory.isEmpty())) {
            HomeFeedResult personalHome = buildAuthenticatedHomeFeed(
                    accessToken, historyVideoIds, historyItems, searchHistory,
                    defaultHomeChips(activeChip), languageCode, countryCode, hideShorts, refreshSeed, partialListener);
            if (!personalHome.getShelves().isEmpty()) {
                return personalHome;
            }
        }

        return buildDefaultUnauthenticatedHome(
                defaultHomeChips(activeChip), languageCode, countryCode, hideShorts, refreshSeed);
    }

    public HomeFeedResult fetchShortsFeed(String languageCode, String countryCode, int refreshSeed) {
        return fetchShortsFeed(null, null, null, null, languageCode, countryCode, refreshSeed);
    }

    public HomeFeedResult fetchShortsFeed(
            String accessToken,
            List<String> seedVideoIds,
            String languageCode,
            String countryCode,
            int refreshSeed
    ) {
        return fetchShortsFeed(accessToken, seedVideoIds, null, null, languageCode, countryCode, refreshSeed);
    }

    public HomeFeedResult fetchShortsFeed(
            String accessToken,
            List<String> seedVideoIds,
            List<MediaItem> historyItems,
            List<String> searchHistory,
            String languageCode,
            String countryCode,
            int refreshSeed
    ) {
        HomeFeedResult res = new HomeFeedResult();
        boolean hasToken = accessToken != null && !accessToken.isEmpty();

        CompletableFuture<List<HomePersonalizationEngine.VideoSignal>> fLikedSignals = hasToken
                ? CompletableFuture.supplyAsync(() -> fetchLikedVideoSignalsCached(accessToken, 50), PARALLEL_POOL)
                : CompletableFuture.completedFuture(new ArrayList<>());
        CompletableFuture<List<ChannelSubscription>> fSubs = hasToken
                ? CompletableFuture.supplyAsync(() -> fetchSubscribedChannelsCached(accessToken, 36), PARALLEL_POOL)
                : CompletableFuture.completedFuture(new ArrayList<>());

        List<HomePersonalizationEngine.VideoSignal> likedSignals = fLikedSignals.join();
        List<ChannelSubscription> subs = fSubs.join();

        List<String> seeds = new ArrayList<>();
        Set<String> seedSet = new LinkedHashSet<>();
        if (seedVideoIds != null) {
            for (String s : seedVideoIds) {
                if (s != null && !s.isEmpty() && seedSet.add(s) && seeds.size() < 4) {
                    seeds.add(s);
                }
            }
        }
        for (int i = 0; i < likedSignals.size() && seeds.size() < 7; i++) {
            String vid = likedSignals.get((i + Math.abs(refreshSeed)) % likedSignals.size()).item.getVideoId();
            if (vid != null && seedSet.add(vid)) {
                seeds.add(vid);
            }
        }

        List<CompletableFuture<List<MediaItem>>> recFutures = new ArrayList<>();
        for (String sid : seeds) {
            recFutures.add(CompletableFuture.supplyAsync(
                    () -> filterStrictShorts(fetchRelatedNextItems(sid, languageCode, countryCode)),
                    PARALLEL_POOL));
        }
        int subCap = Math.min(10, subs.size());
        for (int i = 0; i < subCap; i++) {
            String up = toUploadsPlaylistId(subs.get(i).channelId);
            if (!up.isEmpty()) {
                recFutures.add(CompletableFuture.supplyAsync(
                        () -> filterStrictShorts(fetchPlaylistVideos(accessToken, up, 8)),
                        PARALLEL_POOL));
            }
        }

        List<HomePersonalizationEngine.ChannelSubscriptionInfo> subInfos = new ArrayList<>();
        for (ChannelSubscription cs : subs) {
            subInfos.add(new HomePersonalizationEngine.ChannelSubscriptionInfo(cs.channelId, cs.title, cs.avatarUrl));
        }
        List<HomePersonalizationEngine.TopicCluster> clusters = personalization.buildTopicClusters(
                historyItems, searchHistory, likedSignals, new ArrayList<>(),
                personalization.rankTopChannels(historyItems, likedSignals, subInfos, 12),
                refreshSeed);

        List<CompletableFuture<ShelfSection>> topicShortsFutures = new ArrayList<>();
        int topicLimit = Math.min(3, clusters.size());
        for (int i = 0; i < topicLimit; i++) {
            HomePersonalizationEngine.TopicCluster tc = clusters.get(i);
            topicShortsFutures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    List<MediaItem> found = filterStrictShorts(
                            search("#shorts " + tc.displayLabel, languageCode, countryCode));
                    if (found.isEmpty()) {
                        return null;
                    }
                    ShelfSection sec = new ShelfSection("Shorts \u00B7 " + tc.displayLabel, found);
                    sec.setCardStyle(ShelfSection.CardStyle.SHORTS_VERTICAL);
                    return sec;
                } catch (Exception e) {
                    return null;
                }
            }, PARALLEL_POOL));
        }

        List<List<MediaItem>> recLists = new ArrayList<>();
        for (CompletableFuture<List<MediaItem>> rf : recFutures) {
            recLists.add(rf.join());
        }
        List<MediaItem> forYou = interleaveDiverseItems(recLists, 2, 36);

        List<ShelfSection> shelves = new ArrayList<>();
        if (!forYou.isEmpty()) {
            ShelfSection fy = new ShelfSection("Shorts \u00B7 For You", forYou);
            fy.setCardStyle(ShelfSection.CardStyle.SHORTS_VERTICAL);
            shelves.add(fy);
        }
        for (CompletableFuture<ShelfSection> tf : topicShortsFutures) {
            ShelfSection sec = tf.join();
            if (sec != null && !sec.getItems().isEmpty()) {
                shelves.add(sec);
            }
        }
        if (shelves.isEmpty()) {
            String[] queries = {"#shorts trending", "#shorts science curiosities"};
            for (String q : queries) {
                try {
                    List<MediaItem> items = filterStrictShorts(search(q, languageCode, countryCode));
                    if (!items.isEmpty()) {
                        ShelfSection sec = new ShelfSection("Shorts \u00B7 Trending", items);
                        sec.setCardStyle(ShelfSection.CardStyle.SHORTS_VERTICAL);
                        shelves.add(sec);
                    }
                } catch (Exception ignored) {
                }
            }
        }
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
            return fetchWatchHistoryShelf(accessToken, languageCode, countryCode);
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

    public ShelfSection fetchWatchHistoryShelf(String accessToken, String languageCode, String countryCode) {
        if (accessToken == null || accessToken.isEmpty()) {
            return null;
        }
        List<MediaItem> collected = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        try {
            JsonObject tvPayload = buildTvContextPayload(languageCode, countryCode);
            tvPayload.addProperty("browseId", "FEhistory");
            String tvJson = postJson(BROWSE_URL, gson.toJson(tvPayload), accessToken);
            HomeFeedResult tvParsed = parser.parseBrowseResponse(tvJson);
            for (ShelfSection s : tvParsed.getShelves()) {
                if (s.getItems() == null) {
                    continue;
                }
                for (MediaItem m : s.getItems()) {
                    if (m != null && m.getVideoId() != null && seen.add(m.getVideoId())) {
                        collected.add(m);
                    }
                }
            }
            if (collected.isEmpty()) {
                JsonObject webPayload = buildWebContextPayload(languageCode, countryCode);
                webPayload.addProperty("browseId", "FEhistory");
                String webJson = postJson(BROWSE_URL, gson.toJson(webPayload), accessToken);
                HomeFeedResult webParsed = parser.parseBrowseResponse(webJson);
                for (ShelfSection s : webParsed.getShelves()) {
                    if (s.getItems() == null) {
                        continue;
                    }
                    for (MediaItem m : s.getItems()) {
                        if (m != null && m.getVideoId() != null && seen.add(m.getVideoId())) {
                            collected.add(m);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return collected.isEmpty() ? null : new ShelfSection("Watch History", collected);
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
            List<MediaItem> historyItems,
            List<String> searchHistory,
            List<CategoryChip> chips,
            String languageCode,
            String countryCode,
            boolean hideShorts,
            int refreshSeed,
            PartialHomeListener partialListener
    ) {
        boolean hasToken = accessToken != null && !accessToken.isEmpty();
        long startMs = System.currentTimeMillis();
        if (cachedVisitorData.isEmpty()) {
            ensureVisitorData(languageCode, countryCode);
        }

        // Batch 1 (t = 0): Fire Data API signals (cached across Home/Shorts/Music navigations)
        // AND early /next recommendations from local watch history simultaneously!
        CompletableFuture<List<ChannelSubscription>> fSubs = hasToken
                ? CompletableFuture.supplyAsync(() -> fetchSubscribedChannelsCached(accessToken, 36), PARALLEL_POOL)
                : CompletableFuture.completedFuture(new ArrayList<>());
        CompletableFuture<List<HomePersonalizationEngine.VideoSignal>> fLikedSignals = hasToken
                ? CompletableFuture.supplyAsync(() -> fetchLikedVideoSignalsCached(accessToken, 50), PARALLEL_POOL)
                : CompletableFuture.completedFuture(new ArrayList<>());
        CompletableFuture<List<HomePersonalizationEngine.VideoSignal>> fHistorySignals = (hasToken && historyVideoIds != null && !historyVideoIds.isEmpty())
                ? CompletableFuture.supplyAsync(() -> fetchVideoSignalsByIds(
                        accessToken, historyVideoIds.subList(0, Math.min(12, historyVideoIds.size()))), PARALLEL_POOL)
                : CompletableFuture.completedFuture(new ArrayList<>());
        CompletableFuture<Map<String, String>> fCategories = hasToken
                ? CompletableFuture.supplyAsync(() -> fetchVideoCategoryLabels(accessToken, languageCode, countryCode), PARALLEL_POOL)
                : CompletableFuture.completedFuture(new HashMap<>());

        List<String> seeds = new ArrayList<>();
        Set<String> seedSet = new LinkedHashSet<>();
        List<CompletableFuture<List<MediaItem>>> nextFutures = new ArrayList<>();
        if (historyVideoIds != null) {
            for (String hid : historyVideoIds) {
                if (hid != null && !hid.isEmpty() && seedSet.add(hid) && seeds.size() < 4) {
                    seeds.add(hid);
                    nextFutures.add(CompletableFuture.supplyAsync(
                            () -> fetchRelatedNextItems(hid, languageCode, countryCode), PARALLEL_POOL));
                }
            }
        }
        final int earlyNextCount = nextFutures.size();

        // Launch fast Stage-1 discovery queries in parallel with fSubs so Recommended is ALWAYS Row 0
        List<CompletableFuture<List<MediaItem>>> s1PreFutures = new ArrayList<>();
        List<String> s1PreQueries = new ArrayList<>();
        if (historyItems != null) {
            for (int i = 0; i < Math.min(3, historyItems.size()); i++) {
                MediaItem hi = historyItems.get(i);
                String q = hi.getChannelName() != null && !hi.getChannelName().trim().isEmpty()
                        ? hi.getChannelName().trim() : hi.getTitle();
                if (q != null && !q.trim().isEmpty() && !s1PreQueries.contains(q.trim())) {
                    s1PreQueries.add(q.trim());
                }
            }
        }
        if (searchHistory != null && !searchHistory.isEmpty() && s1PreQueries.size() < 4) {
            String sq = searchHistory.get(0);
            if (sq != null && !sq.trim().isEmpty() && !s1PreQueries.contains(sq.trim())) {
                s1PreQueries.add(sq.trim());
            }
        }
        if (s1PreQueries.isEmpty()) {
            s1PreQueries.add(isSpanishCountry(countryCode) ? "tendencias hoy" : "trending");
        }
        for (String q : s1PreQueries) {
            s1PreFutures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return filterNonShorts(searchSinglePage(q, languageCode, countryCode));
                } catch (Exception ignored) {
                    return new ArrayList<>();
                }
            }, PARALLEL_POOL));
        }

        // Wait ONLY for subscriptions first so we can launch subFutures and emit Stage 1 immediately
        // without blocking on liked/history/category Data APIs or topic clustering!
        List<ChannelSubscription> subs = joinWithTimeout(fSubs, 1800L, new ArrayList<>());
        Set<String> subscribedChannelNames = new LinkedHashSet<>();
        for (ChannelSubscription sub : subs) {
            if (sub.title != null && !sub.title.isEmpty()) {
                subscribedChannelNames.add(sub.title.toLowerCase(Locale.ROOT));
            }
        }

        List<CompletableFuture<List<MediaItem>>> subFutures = new ArrayList<>();
        if (hasToken && !subs.isEmpty()) {
            int maxChannels = Math.min(10, subs.size());
            int offset = subs.size() > maxChannels ? Math.abs(refreshSeed * 3) % subs.size() : 0;
            for (int i = 0; i < maxChannels; i++) {
                ChannelSubscription sub = subs.get((i + offset) % subs.size());
                String uploadsId = toUploadsPlaylistId(sub.channelId);
                if (!uploadsId.isEmpty()) {
                    subFutures.add(CompletableFuture.supplyAsync(
                            () -> fetchPlaylistVideos(accessToken, uploadsId, 4), PARALLEL_POOL));
                }
            }
        }

        List<List<MediaItem>> nextResults = new ArrayList<>(nextFutures.size());
        for (int i = 0; i < nextFutures.size(); i++) {
            nextResults.add(null);
        }
        List<List<MediaItem>> subResults = new ArrayList<>(subFutures.size());
        for (int i = 0; i < subFutures.size(); i++) {
            subResults.add(null);
        }

        // Stage 1 (two-stage progressive render): emit immediately visible above-the-fold rows
        // (Recommended + fast Recently Uploaded) within ~1.0-2.0s so the user can browse right away!
        if (partialListener != null) {
            long stage1DeadlineMs = startMs + 2000L;
            for (int i = 0; i < nextFutures.size(); i++) {
                CompletableFuture<List<MediaItem>> nf = nextFutures.get(i);
                if (i < earlyNextCount || nf.isDone()) {
                    long rem = nf.isDone() ? 50L : Math.max(200L, stage1DeadlineMs - System.currentTimeMillis());
                    nextResults.set(i, joinWithTimeoutOrNull(nf, rem));
                }
            }
            int stage1SubCap = Math.min(5, subFutures.size());
            long stage1SubDeadlineMs = Math.max(stage1DeadlineMs, System.currentTimeMillis() + 1100L);
            for (int i = 0; i < subFutures.size(); i++) {
                CompletableFuture<List<MediaItem>> sf = subFutures.get(i);
                if (sf.isDone()) {
                    subResults.set(i, joinWithTimeoutOrNull(sf, 50L));
                } else if (i < stage1SubCap) {
                    long rem = stage1SubDeadlineMs - System.currentTimeMillis();
                    if (rem > 140L) {
                        subResults.set(i, joinWithTimeoutOrNull(sf, rem));
                    }
                }
            }

            List<List<MediaItem>> stage1RecLists = new ArrayList<>();
            for (List<MediaItem> raw : nextResults) {
                if (raw == null) continue;
                List<MediaItem> vids = new ArrayList<>();
                for (MediaItem m : raw) {
                    if (!m.isShortForm() && !seedSet.contains(m.getVideoId())) {
                        vids.add(m);
                    }
                }
                if (!vids.isEmpty()) stage1RecLists.add(vids);
            }
            List<MediaItem> stage1Recommended = interleaveDiverseItems(stage1RecLists, 2, 36);
            if (stage1Recommended.size() < 8) {
                List<List<MediaItem>> stage1FallbackSources = new ArrayList<>(stage1RecLists);
                for (CompletableFuture<List<MediaItem>> ff : s1PreFutures) {
                    long waitMs = ff.isDone() ? 50L : 900L;
                    List<MediaItem> fb = joinWithTimeout(ff, waitMs, new ArrayList<>());
                    if (!fb.isEmpty()) {
                        stage1FallbackSources.add(fb);
                    }
                }
                List<MediaItem> mergedS1 = interleaveDiverseItems(stage1FallbackSources, 2, 36);
                if (!mergedS1.isEmpty()) {
                    stage1Recommended = mergedS1;
                }
            }

            List<MediaItem> stage1SubVideos = new ArrayList<>();
            Set<String> stage1SeenSubIds = new LinkedHashSet<>();
            for (List<MediaItem> raw : subResults) {
                if (raw == null) continue;
                for (MediaItem item : raw) {
                    if (item.getVideoId() != null && !item.isShortForm() && stage1SeenSubIds.add(item.getVideoId())) {
                        stage1SubVideos.add(item);
                    }
                }
            }
            sortNewestFirst(stage1SubVideos);
            List<MediaItem> stage1DiverseSubs = applyPerChannelCap(stage1SubVideos, 2, 30);

            List<ShelfSection> stage1Shelves = new ArrayList<>();
            if (!stage1Recommended.isEmpty()) {
                stage1Shelves.add(new ShelfSection("Recommended", stage1Recommended));
            }
            if (!stage1DiverseSubs.isEmpty()) {
                stage1Shelves.add(new ShelfSection("Recently Uploaded", stage1DiverseSubs));
            }
            if (!stage1Shelves.isEmpty()) {
                System.out.println("[PopTube/Home] Stage1 ready in " + (System.currentTimeMillis() - startMs)
                        + "ms: shelves=" + stage1Shelves.size()
                        + ", rec=" + stage1Recommended.size()
                        + ", subs=" + stage1DiverseSubs.size()
                        + ", country=" + countryCode);
                HomeFeedResult partialOut = new HomeFeedResult();
                partialOut.setChips(chips);
                partialOut.setShelves(stage1Shelves);
                try {
                    partialListener.onInitialShelvesReady(partialOut);
                } catch (Exception ignored) {
                }
            }
        }

        // Now join remaining Batch 1 personalization signals & build Stage 2 topic/music/playlist/live shelves
        List<HomePersonalizationEngine.VideoSignal> likedSignals = joinWithTimeout(fLikedSignals, 2200L, new ArrayList<>());
        List<HomePersonalizationEngine.VideoSignal> historySignals = joinWithTimeout(fHistorySignals, 1800L, new ArrayList<>());
        Map<String, String> categoryLabels = joinWithTimeout(fCategories, 1500L, new HashMap<>());

        List<HomePersonalizationEngine.ChannelSubscriptionInfo> subInfos = new ArrayList<>();
        for (ChannelSubscription s : subs) {
            subInfos.add(new HomePersonalizationEngine.ChannelSubscriptionInfo(s.channelId, s.title, s.avatarUrl));
        }
        List<HomePersonalizationEngine.ChannelSignal> topChannelSignals = personalization.rankTopChannels(
                historyItems, likedSignals, subInfos, 14);
        List<HomePersonalizationEngine.TopicCluster> topicClusters = personalization.buildTopicClusters(
                historyItems, searchHistory, likedSignals, historySignals, topChannelSignals, categoryLabels, refreshSeed);

        // Fetch missing channel avatars concurrently (never synchronously!)
        CompletableFuture<Map<String, String>> fAvatars = CompletableFuture.completedFuture(new HashMap<>());
        if (hasToken) {
            List<String> missingAvatarIds = new ArrayList<>();
            for (HomePersonalizationEngine.ChannelSignal cs : topChannelSignals) {
                if ((cs.avatarUrl == null || cs.avatarUrl.isEmpty()) && cs.channelId != null && !cs.channelId.isEmpty()) {
                    missingAvatarIds.add(cs.channelId);
                }
            }
            if (!missingAvatarIds.isEmpty()) {
                fAvatars = CompletableFuture.supplyAsync(
                        () -> fetchChannelAvatarsCached(accessToken, missingAvatarIds), PARALLEL_POOL);
            }
        }

        // Seed additional /next recommenders from Liked videos in parallel (capped to avoid WAF bursts)
        for (int i = 0; i < likedSignals.size() && seeds.size() < 3; i++) {
            String lid = likedSignals.get((i + Math.abs(refreshSeed)) % likedSignals.size()).item.getVideoId();
            if (lid != null && !lid.isEmpty() && seedSet.add(lid)) {
                seeds.add(lid);
                nextFutures.add(CompletableFuture.supplyAsync(
                        () -> fetchRelatedNextItems(lid, languageCode, countryCode), PARALLEL_POOL));
                nextResults.add(null);
            }
        }

        List<HomePersonalizationEngine.TopicCluster> nonMusicTopics = new ArrayList<>();
        HomePersonalizationEngine.TopicCluster primaryMusicTopic = null;
        for (HomePersonalizationEngine.TopicCluster tc : topicClusters) {
            if (tc.musicTopic) {
                if (primaryMusicTopic == null) {
                    primaryMusicTopic = tc;
                }
            } else {
                nonMusicTopics.add(tc);
            }
        }

        CompletableFuture<List<MediaItem>> fRecommendedPlaylists = CompletableFuture.supplyAsync(() -> {
            List<MediaItem> plOut = new ArrayList<>();
            Set<String> seenPl = new LinkedHashSet<>();
            List<CompletableFuture<List<MediaItem>>> searchPlFutures = new ArrayList<>();
            if (hasToken) {
                for (int i = 0; i < Math.min(3, topChannelSignals.size()); i++) {
                    String cid = topChannelSignals.get(i).channelId;
                    if (cid != null && !cid.isEmpty()) {
                        searchPlFutures.add(CompletableFuture.supplyAsync(
                                () -> fetchChannelPlaylists(accessToken, cid, 4), PARALLEL_POOL));
                    }
                }
            }
            if (!nonMusicTopics.isEmpty()) {
                String q = nonMusicTopics.get(0).displayLabel + " series playlist";
                searchPlFutures.add(CompletableFuture.supplyAsync(
                        () -> searchPlaylists(q, languageCode, countryCode), PARALLEL_POOL));
            } else {
                searchPlFutures.add(CompletableFuture.supplyAsync(
                        () -> searchPlaylists("documentary series episodes", languageCode, countryCode), PARALLEL_POOL));
            }
            for (CompletableFuture<List<MediaItem>> sf : searchPlFutures) {
                for (MediaItem pl : joinWithTimeout(sf, 2600L, new ArrayList<>())) {
                    if (pl.getPlaylistId() != null && seenPl.add(pl.getPlaylistId())) {
                        plOut.add(pl);
                    }
                }
            }
            return plOut.size() > 18 ? new ArrayList<>(plOut.subList(0, 18)) : plOut;
        }, PARALLEL_POOL);

        CompletableFuture<List<MediaItem>> fLivePersonal = CompletableFuture.supplyAsync(() -> {
            List<List<MediaItem>> liveLists = new ArrayList<>();
            List<CompletableFuture<List<MediaItem>>> channelLiveFutures = new ArrayList<>();
            Set<String> targetChannelNames = new LinkedHashSet<>();
            for (int i = 0; i < Math.min(4, topChannelSignals.size()); i++) {
                String chName = topChannelSignals.get(i).channelName;
                if (chName != null && !chName.isEmpty()) {
                    targetChannelNames.add(chName.toLowerCase(Locale.ROOT));
                    channelLiveFutures.add(CompletableFuture.supplyAsync(
                            () -> searchLiveStreams(chName, languageCode, countryCode), PARALLEL_POOL));
                }
            }
            List<CompletableFuture<List<MediaItem>>> topicLiveFutures = new ArrayList<>();
            int topicLiveCount = 0;
            for (HomePersonalizationEngine.TopicCluster tc : topicClusters) {
                if (topicLiveCount >= 3) break;
                if (!tc.fromStrongSignal) continue;
                String q = tc.displayLabel;
                topicLiveCount++;
                topicLiveFutures.add(CompletableFuture.supplyAsync(
                        () -> searchLiveStreams(q, languageCode, countryCode), PARALLEL_POOL));
            }
            for (CompletableFuture<List<MediaItem>> lf : channelLiveFutures) {
                List<MediaItem> filtered = new ArrayList<>();
                for (MediaItem m : joinWithTimeout(lf, 2200L, new ArrayList<>())) {
                    String mCh = m.getChannelName() != null ? m.getChannelName().toLowerCase(Locale.ROOT) : "";
                    if (!m.isShortForm() && (!mCh.isEmpty() && (targetChannelNames.contains(mCh) || isActiveLiveStream(m)))) {
                        filtered.add(m);
                    }
                }
                if (!filtered.isEmpty()) liveLists.add(filtered);
            }
            for (CompletableFuture<List<MediaItem>> lf : topicLiveFutures) {
                List<MediaItem> filtered = new ArrayList<>();
                for (MediaItem m : joinWithTimeout(lf, 2200L, new ArrayList<>())) {
                    if (!m.isShortForm() && isActiveLiveStream(m)) {
                        filtered.add(m);
                    }
                }
                if (!filtered.isEmpty()) liveLists.add(filtered);
            }
            List<MediaItem> combinedLive = interleaveDiverseItems(liveLists, 2, 20);
            if (combinedLive.size() < 4) {
                String regionLiveQ = isSpanishCountry(countryCode) ? "en vivo noticias" : "live news stream";
                List<MediaItem> fallbackLive = new ArrayList<>();
                for (MediaItem m : searchLiveStreams(regionLiveQ, languageCode, countryCode)) {
                    if (!m.isShortForm() && isActiveLiveStream(m)) {
                        fallbackLive.add(m);
                    }
                }
                if (!fallbackLive.isEmpty()) {
                    liveLists.add(fallbackLive);
                    combinedLive = interleaveDiverseItems(liveLists, 2, 20);
                }
            }
            System.out.println("[PopTube/Home] LivePersonal count=" + combinedLive.size() + " (country=" + countryCode + ")");
            return combinedLive;
        }, PARALLEL_POOL);

        // Multi-interest Recommended supplements (top channels + top strong topics) for rich TV Home variety
        List<CompletableFuture<List<MediaItem>>> recBoostFutures = new ArrayList<>();
        for (int i = 0; i < Math.min(3, topChannelSignals.size()); i++) {
            final HomePersonalizationEngine.ChannelSignal cs = topChannelSignals.get(i);
            recBoostFutures.add(CompletableFuture.supplyAsync(() -> {
                if (hasToken && cs.channelId != null && !cs.channelId.isEmpty()) {
                    String up = toUploadsPlaylistId(cs.channelId);
                    if (!up.isEmpty()) {
                        return filterNonShorts(fetchPlaylistVideos(accessToken, up, 5));
                    }
                }
                try {
                    return filterNonShorts(searchSinglePage(cs.channelName, languageCode, countryCode));
                } catch (Exception ignored) {
                    return new ArrayList<>();
                }
            }, PARALLEL_POOL));
        }
        for (int i = 0; i < Math.min(4, nonMusicTopics.size()); i++) {
            final String tQuery = nonMusicTopics.get(i).searchQuery;
            recBoostFutures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return filterNonShorts(searchSinglePage(tQuery, languageCode, countryCode));
                } catch (Exception ignored) {
                    return new ArrayList<>();
                }
            }, PARALLEL_POOL));
        }

        // Up to 8 crisp topic shelves in parallel using fast single-page search + 1 /next seed
        int maxTopicShelves = Math.min(8, nonMusicTopics.size());
        List<CompletableFuture<ShelfSection>> topicShelfFutures = new ArrayList<>();
        for (int i = 0; i < maxTopicShelves; i++) {
            final HomePersonalizationEngine.TopicCluster tc = nonMusicTopics.get(i);
            topicShelfFutures.add(CompletableFuture.supplyAsync(
                    () -> buildTopicShelf(tc, languageCode, countryCode), PARALLEL_POOL));
        }

        final HomePersonalizationEngine.TopicCluster musicCluster = primaryMusicTopic;
        CompletableFuture<ShelfSection> fHomeMusic = CompletableFuture.supplyAsync(() -> {
            List<MediaItem> seedsForMusic = new ArrayList<>();
            for (HomePersonalizationEngine.VideoSignal vs : likedSignals) {
                if ("10".equals(vs.categoryId)) {
                    seedsForMusic.add(vs.item);
                    if (seedsForMusic.size() >= 10) break;
                }
            }
            String title = musicCluster != null ? musicCluster.shelfTitle : "Music";
            List<List<MediaItem>> mLists = new ArrayList<>();
            List<CompletableFuture<List<MediaItem>>> mf = new ArrayList<>();
            for (int i = 0; i < Math.min(1, seedsForMusic.size()); i++) {
                String sid = seedsForMusic.get((i + Math.abs(refreshSeed)) % seedsForMusic.size()).getVideoId();
                mf.add(CompletableFuture.supplyAsync(
                        () -> fetchRelatedNextItems(sid, languageCode, countryCode), PARALLEL_POOL));
            }
            for (CompletableFuture<List<MediaItem>> f : mf) {
                List<MediaItem> res = new ArrayList<>();
                for (MediaItem m : joinWithTimeout(f, 2400L, new ArrayList<>())) {
                    if (!m.isShortForm()) {
                        m.setMusicItem(true);
                        res.add(m);
                    }
                }
                if (!res.isEmpty()) mLists.add(res);
            }
            List<MediaItem> combined = interleaveDiverseItems(mLists, 2, 22);
            if (combined.size() < 6 && musicCluster != null) {
                try {
                    List<MediaItem> searched = searchSinglePage(musicCluster.searchQuery, languageCode, countryCode);
                    for (MediaItem m : searched) {
                        if (!m.isShortForm()) {
                            m.setMusicItem(true);
                            combined.add(m);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (combined.isEmpty()) {
                return null;
            }
            ShelfSection sec = new ShelfSection(title, combined);
            sec.setShowMusicLogo(true);
            return sec;
        }, PARALLEL_POOL);

        // Personal Shorts supplements launched IN PARALLEL: top watched channels' Shorts + watched Shorts channels + top topics
        List<CompletableFuture<List<MediaItem>>> fPersonalTopicShorts = new ArrayList<>();
        if (!hideShorts) {
            Set<String> shortQueries = new LinkedHashSet<>();
            if (historyItems != null) {
                for (MediaItem hi : historyItems) {
                    if (hi.isShortForm() && hi.getChannelName() != null && !hi.getChannelName().trim().isEmpty()) {
                        shortQueries.add("#shorts " + hi.getChannelName().trim());
                        if (shortQueries.size() >= 2) break;
                    }
                }
            }
            for (HomePersonalizationEngine.ChannelSignal cs : topChannelSignals) {
                if (shortQueries.size() >= 4) break;
                if (cs.channelName != null && !cs.channelName.trim().isEmpty()) {
                    shortQueries.add("#shorts " + cs.channelName.trim());
                }
            }
            for (HomePersonalizationEngine.TopicCluster tc : topicClusters) {
                if (shortQueries.size() >= 6) break;
                if (tc.displayLabel != null && !tc.displayLabel.trim().isEmpty()) {
                    shortQueries.add("#shorts " + tc.displayLabel.trim());
                }
            }
            for (String sq : shortQueries) {
                fPersonalTopicShorts.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        return filterStrictShorts(searchSinglePage(sq, languageCode, countryCode));
                    } catch (Exception e) {
                        return new ArrayList<>();
                    }
                }, PARALLEL_POOL));
            }
        }

        // Stage 2: Finish remaining shelves under a bounded deadline so slow endpoints never stall Home,
        // while giving topicShelfFutures (2600ms internal timeout) enough room on cold start.
        long batchDeadlineMs = Math.max(System.currentTimeMillis() + 3400L, startMs + 6000L);

        List<MediaItem> subVideos = new ArrayList<>();
        List<MediaItem> subShorts = new ArrayList<>();
        Set<String> seenSubIds = new LinkedHashSet<>();
        for (int i = 0; i < subFutures.size(); i++) {
            List<MediaItem> items = subResults.get(i);
            if (items == null) {
                long rem = Math.max(200L, batchDeadlineMs - System.currentTimeMillis());
                items = joinWithTimeout(subFutures.get(i), rem, new ArrayList<>());
            }
            for (MediaItem item : items) {
                if (item.getVideoId() != null && seenSubIds.add(item.getVideoId())) {
                    if (item.isShortForm()) subShorts.add(item);
                    else subVideos.add(item);
                }
            }
        }
        sortNewestFirst(subVideos);
        sortNewestFirst(subShorts);

        Map<String, String> avatars = joinWithTimeout(fAvatars, Math.max(200L, batchDeadlineMs - System.currentTimeMillis()), new HashMap<>());
        for (HomePersonalizationEngine.ChannelSignal cs : topChannelSignals) {
            if ((cs.avatarUrl == null || cs.avatarUrl.isEmpty()) && avatars.containsKey(cs.channelId)) {
                cs.avatarUrl = avatars.get(cs.channelId);
            }
        }

        // Collect /next results (reusing Stage 1 results without re-waiting)
        List<List<MediaItem>> recVideoLists = new ArrayList<>();
        List<List<MediaItem>> recShortLists = new ArrayList<>();
        for (int i = 0; i < nextFutures.size(); i++) {
            List<MediaItem> raw = nextResults.get(i);
            if (raw == null) {
                long rem = Math.max(200L, batchDeadlineMs - System.currentTimeMillis());
                raw = joinWithTimeout(nextFutures.get(i), rem, new ArrayList<>());
            }
            List<MediaItem> vids = new ArrayList<>();
            List<MediaItem> shs = new ArrayList<>();
            for (MediaItem m : raw) {
                if (m.isShortForm()) {
                    shs.add(m);
                } else if (!seedSet.contains(m.getVideoId())) {
                    vids.add(m);
                }
            }
            if (!vids.isEmpty()) recVideoLists.add(vids);
            if (!shs.isEmpty()) recShortLists.add(shs);
        }

        // Track watched channel names for "New to you" exclusion
        Set<String> familiarChannels = new LinkedHashSet<>(subscribedChannelNames);
        if (historyItems != null) {
            for (MediaItem h : historyItems) {
                if (h.getChannelName() != null && !h.getChannelName().isEmpty()) {
                    familiarChannels.add(h.getChannelName().toLowerCase(Locale.ROOT));
                }
            }
        }

        Set<String> usedHomeVideoIds = new LinkedHashSet<>();
        List<ShelfSection> personalShelves = new ArrayList<>();

        // Row 1: Recommended (always first in YouTube TV Home; NO Liked Videos shelf in Home)
        List<List<MediaItem>> combinedRecSources = new ArrayList<>(recVideoLists);
        for (CompletableFuture<List<MediaItem>> rbf : recBoostFutures) {
            long rem = Math.max(150L, batchDeadlineMs - System.currentTimeMillis());
            List<MediaItem> boostItems = joinWithTimeout(rbf, rem, new ArrayList<>());
            List<MediaItem> nonSeed = new ArrayList<>();
            for (MediaItem m : boostItems) {
                if (m.getVideoId() != null && !seedSet.contains(m.getVideoId())) {
                    nonSeed.add(m);
                }
            }
            if (!nonSeed.isEmpty()) {
                combinedRecSources.add(nonSeed);
            }
        }
        List<MediaItem> recommended = interleaveDiverseItems(combinedRecSources, 2, 40);
        if (!recommended.isEmpty()) {
            for (MediaItem m : recommended) usedHomeVideoIds.add(m.getVideoId());
            personalShelves.add(new ShelfSection("Recommended", recommended));
        }
        System.out.println("[PopTube/Home] Stage2 Recommended=" + recommended.size()
                + " (nextSources=" + recVideoLists.size() + ", boostSources=" + recBoostFutures.size()
                + ", topics=" + topicClusters.size() + ")");

        // Row 2: Recently Uploaded (from subscribed channels)
        List<MediaItem> diverseSubs = applyPerChannelCap(subVideos, 2, 30);
        if (!diverseSubs.isEmpty()) {
            personalShelves.add(new ShelfSection("Recently Uploaded", diverseSubs));
        }

        // Join topic shelves respecting deadline
        List<ShelfSection> builtTopicShelves = new ArrayList<>();
        for (CompletableFuture<ShelfSection> tf : topicShelfFutures) {
            long rem = Math.max(150L, batchDeadlineMs - System.currentTimeMillis());
            ShelfSection sec = joinWithTimeout(tf, rem, null);
            if (sec != null && !sec.getItems().isEmpty()) {
                List<MediaItem> deduped = filterOutVideoIds(sec.getItems(), usedHomeVideoIds);
                if (deduped.size() >= 4) {
                    sec.setItems(deduped);
                    for (MediaItem m : deduped) usedHomeVideoIds.add(m.getVideoId());
                    builtTopicShelves.add(sec);
                }
            }
        }

        // Prepare vertical Shorts shelves from subs + /next + parallel fallback topic shorts
        List<MediaItem> primaryShorts = new ArrayList<>();
        List<MediaItem> secondaryShorts = new ArrayList<>();
        if (!hideShorts) {
            List<List<MediaItem>> sSources = new ArrayList<>();
            if (!subShorts.isEmpty()) sSources.add(subShorts);
            sSources.addAll(recShortLists);
            for (CompletableFuture<List<MediaItem>> sf : fPersonalTopicShorts) {
                List<MediaItem> res = joinWithTimeout(sf, 800L, new ArrayList<>());
                if (!res.isEmpty()) {
                    sSources.add(res);
                }
            }
            List<MediaItem> allPersonalShorts = filterStrictShorts(interleaveDiverseItems(sSources, 2, 40));
            System.out.println("[PopTube/Home] PersonalShorts total=" + allPersonalShorts.size()
                    + " (subShorts=" + subShorts.size() + ", querySources=" + fPersonalTopicShorts.size() + ")");
            int splitAt = Math.min(18, allPersonalShorts.size());
            if (splitAt > 0) {
                primaryShorts = new ArrayList<>(allPersonalShorts.subList(0, splitAt));
            }
            if (allPersonalShorts.size() > splitAt + 4) {
                secondaryShorts = new ArrayList<>(allPersonalShorts.subList(splitAt, allPersonalShorts.size()));
            }
        }

        // Row 3: Topic Shelf #1 (if available)
        int topicCursor = 0;
        if (topicCursor < builtTopicShelves.size()) {
            personalShelves.add(builtTopicShelves.get(topicCursor++));
        }

        // Row 4: Shorts (Vertical Portrait Cards in Home!)
        if (!hideShorts && !primaryShorts.isEmpty()) {
            ShelfSection shortsShelf = new ShelfSection("Shorts", primaryShorts);
            shortsShelf.setCardStyle(ShelfSection.CardStyle.SHORTS_VERTICAL);
            personalShelves.add(shortsShelf);
        }

        // Row 5: Topic Shelf #2
        if (topicCursor < builtTopicShelves.size()) {
            personalShelves.add(builtTopicShelves.get(topicCursor++));
        }

        // Row 6: Top channels you watch (Circular Channel Avatars opening Channel View!)
        if (!topChannelSignals.isEmpty()) {
            List<MediaItem> channelCards = new ArrayList<>();
            for (HomePersonalizationEngine.ChannelSignal cs : topChannelSignals) {
                MediaItem chCard = new MediaItem();
                chCard.setCardKind(MediaItem.CardKind.CHANNEL);
                chCard.setVideoId("ch_" + (!cs.channelId.isEmpty() ? cs.channelId : cs.channelName.hashCode()));
                chCard.setChannelId(cs.channelId);
                chCard.setChannelName(cs.channelName);
                chCard.setTitle(cs.channelName);
                chCard.setChannelAvatarUrl(cs.avatarUrl);
                chCard.setThumbnailUrl(cs.avatarUrl);
                channelCards.add(chCard);
            }
            ShelfSection chShelf = new ShelfSection("Top channels you watch", channelCards);
            chShelf.setCardStyle(ShelfSection.CardStyle.CHANNEL_CIRCLE);
            chShelf.setExtendable(false);
            personalShelves.add(chShelf);
        }

        // Row 7: Recommended shows & playlists
        List<MediaItem> recPlaylists = joinWithTimeout(fRecommendedPlaylists, 400L, new ArrayList<>());
        if (!recPlaylists.isEmpty()) {
            ShelfSection plShelf = new ShelfSection("Recommended shows & playlists", recPlaylists);
            plShelf.setExtendable(false);
            personalShelves.add(plShelf);
        }

        // Row 8: More Shorts (2nd vertical Shorts shelf!)
        if (!hideShorts && !secondaryShorts.isEmpty()) {
            ShelfSection moreShorts = new ShelfSection("More Shorts", secondaryShorts);
            moreShorts.setCardStyle(ShelfSection.CardStyle.SHORTS_VERTICAL);
            personalShelves.add(moreShorts);
        }

        // Row 9: Topic Shelf #3
        if (topicCursor < builtTopicShelves.size()) {
            personalShelves.add(builtTopicShelves.get(topicCursor++));
        }

        // Row 10: Music row with YouTube Music logo badge on title
        ShelfSection homeMusic = joinWithTimeout(fHomeMusic, 400L, null);
        if (homeMusic != null && !homeMusic.getItems().isEmpty()) {
            personalShelves.add(homeMusic);
        }

        // Row 11: Live recommendations (strictly live streams: subscribed live + channel/topic live)
        List<MediaItem> liveRecs = new ArrayList<>();
        Set<String> seenLiveIds = new LinkedHashSet<>();
        for (MediaItem subItem : subVideos) {
            if (subItem.isLive() && subItem.getVideoId() != null && seenLiveIds.add(subItem.getVideoId())) {
                liveRecs.add(subItem);
            }
        }
        for (MediaItem lr : joinWithTimeout(fLivePersonal, 400L, new ArrayList<>())) {
            if (lr.isLive() && lr.getVideoId() != null && seenLiveIds.add(lr.getVideoId())) {
                liveRecs.add(lr);
            }
        }
        if (!liveRecs.isEmpty()) {
            personalShelves.add(new ShelfSection("Live recommendations", liveRecs));
        }

        // Row 12: New to you (strictly creators not subscribed or watched before, across /next + topics)
        List<List<MediaItem>> newToYouSources = new ArrayList<>();
        for (List<MediaItem> src : combinedRecSources) {
            List<MediaItem> fresh = new ArrayList<>();
            for (MediaItem m : src) {
                String chLower = m.getChannelName() != null ? m.getChannelName().toLowerCase(Locale.ROOT) : "";
                if (!usedHomeVideoIds.contains(m.getVideoId())
                        && (chLower.isEmpty() || !familiarChannels.contains(chLower))) {
                    fresh.add(m);
                }
            }
            if (!fresh.isEmpty()) newToYouSources.add(fresh);
        }
        for (ShelfSection ts : builtTopicShelves) {
            List<MediaItem> fresh = new ArrayList<>();
            for (MediaItem m : ts.getItems()) {
                String chLower = m.getChannelName() != null ? m.getChannelName().toLowerCase(Locale.ROOT) : "";
                if (!usedHomeVideoIds.contains(m.getVideoId())
                        && (chLower.isEmpty() || !familiarChannels.contains(chLower))) {
                    fresh.add(m);
                }
            }
            if (!fresh.isEmpty()) newToYouSources.add(fresh);
        }
        List<MediaItem> newToYou = interleaveDiverseItems(newToYouSources, 1, 24);
        if (newToYou.size() >= 3) {
            for (MediaItem m : newToYou) usedHomeVideoIds.add(m.getVideoId());
            personalShelves.add(new ShelfSection("New to you", newToYou));
        }
        System.out.println("[PopTube/Home] Stage2 done in " + (System.currentTimeMillis() - startMs)
                + "ms: shelves=" + personalShelves.size() + ", live=" + liveRecs.size() + ", newToYou=" + newToYou.size());

        // Rows 13+: Remaining "<Topic> and more" personal topic shelves
        while (topicCursor < builtTopicShelves.size()) {
            personalShelves.add(builtTopicShelves.get(topicCursor++));
        }

        // Row N-1: Explore more topics (Search deep-dive cards)
        List<MediaItem> exploreCards = personalization.buildExploreTopicCards(
                topicClusters, searchHistory, refreshSeed);
        if (!exploreCards.isEmpty()) {
            ShelfSection exploreShelf = new ShelfSection("Explore more topics", exploreCards);
            exploreShelf.setCardStyle(ShelfSection.CardStyle.TOPIC_CHIPS);
            exploreShelf.setExtendable(false);
            personalShelves.add(exploreShelf);
        }

        // Row N: Large "Refresh home" action row at the bottom
        MediaItem refreshCard = new MediaItem();
        refreshCard.setCardKind(MediaItem.CardKind.REFRESH_HOME);
        refreshCard.setVideoId("action_refresh_home");
        refreshCard.setTitle("Refresh home");
        ShelfSection refreshShelf = new ShelfSection("", Arrays.asList(refreshCard));
        refreshShelf.setCardStyle(ShelfSection.CardStyle.REFRESH_FOOTER);
        refreshShelf.setExtendable(false);
        personalShelves.add(refreshShelf);

        HomeFeedResult out = new HomeFeedResult();
        out.setChips(chips);
        out.setShelves(personalShelves);
        return out;
    }

    private ShelfSection buildTopicShelf(
            HomePersonalizationEngine.TopicCluster tc,
            String languageCode,
            String countryCode
    ) {
        List<List<MediaItem>> sources = new ArrayList<>();
        List<CompletableFuture<List<MediaItem>>> futures = new ArrayList<>();
        if (!tc.seedVideoIds.isEmpty()) {
            String sid = tc.seedVideoIds.get(0);
            futures.add(CompletableFuture.supplyAsync(
                    () -> filterNonShorts(fetchRelatedNextItems(sid, languageCode, countryCode)), PARALLEL_POOL));
        }
        int seedQueryCap = Math.min(2, tc.seedQueries.size());
        for (int i = 0; i < seedQueryCap; i++) {
            final String sq = tc.seedQueries.get(i);
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return filterTopicResults(filterNonShorts(searchSinglePage(sq, languageCode, countryCode)), tc.musicTopic);
                } catch (Exception e) {
                    return new ArrayList<>();
                }
            }, PARALLEL_POOL));
        }
        futures.add(CompletableFuture.supplyAsync(() -> {
            try {
                return filterTopicResults(filterNonShorts(searchSinglePage(tc.searchQuery, languageCode, countryCode)), tc.musicTopic);
            } catch (Exception e) {
                return new ArrayList<>();
            }
        }, PARALLEL_POOL));
        for (CompletableFuture<List<MediaItem>> f : futures) {
            List<MediaItem> res = joinWithTimeout(f, 2600L, new ArrayList<>());
            if (!res.isEmpty()) {
                sources.add(res);
            }
        }
        List<MediaItem> merged = interleaveDiverseItems(sources, 2, 22);
        if (merged.isEmpty()) {
            return null;
        }
        ShelfSection sec = new ShelfSection(tc.shelfTitle, merged);
        if (tc.musicTopic) {
            sec.setShowMusicLogo(true);
            for (MediaItem m : merged) {
                m.setMusicItem(true);
            }
        }
        return sec;
    }

    private static List<MediaItem> filterTopicResults(List<MediaItem> items, boolean musicTopic) {
        if (items == null || items.isEmpty() || musicTopic) {
            return items != null ? items : new ArrayList<>();
        }
        List<MediaItem> filtered = new ArrayList<>();
        for (MediaItem m : items) {
            if (m == null) continue;
            if (m.isMusicItem()) continue;
            String title = m.getTitle() != null ? m.getTitle().toLowerCase(Locale.ROOT) : "";
            if (title.contains("official music video") || title.contains("official video")
                    || title.contains("official audio") || title.contains("lyric video")
                    || title.contains("(lyrics)") || title.contains("[lyrics]")) {
                continue;
            }
            filtered.add(m);
        }
        return filtered.isEmpty() ? items : filtered;
    }

    private static <T> T joinWithTimeout(CompletableFuture<T> future, long timeoutMs, T fallback) {
        try {
            return future.get(Math.max(50L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static <T> T joinWithTimeoutOrNull(CompletableFuture<T> future, long timeoutMs) {
        try {
            return future.get(Math.max(50L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (Exception ignored) {
            return null;
        }
    }

    private List<ChannelSubscription> fetchSubscribedChannelsCached(String accessToken, int maxResults) {
        if (accessToken == null || accessToken.isEmpty()) {
            return new ArrayList<>();
        }
        long now = System.currentTimeMillis();
        synchronized (accountSignalLock) {
            if (accessToken.equals(cachedSignalsTokenKey)
                    && !cachedSubs.isEmpty()
                    && (now - cachedSubsTimestampMs) < ACCOUNT_SIGNAL_CACHE_TTL_MS) {
                return cachedSubs.size() > maxResults
                        ? new ArrayList<>(cachedSubs.subList(0, maxResults))
                        : new ArrayList<>(cachedSubs);
            }
        }
        List<ChannelSubscription> fresh = fetchSubscribedChannels(accessToken, maxResults);
        if (!fresh.isEmpty()) {
            synchronized (accountSignalLock) {
                if (!accessToken.equals(cachedSignalsTokenKey)) {
                    cachedLikedSignals.clear();
                    cachedChannelAvatars.clear();
                    cachedLikedTimestampMs = 0L;
                }
                cachedSignalsTokenKey = accessToken;
                cachedSubs = new ArrayList<>(fresh);
                cachedSubsTimestampMs = System.currentTimeMillis();
            }
        }
        return fresh;
    }

    private List<HomePersonalizationEngine.VideoSignal> fetchLikedVideoSignalsCached(String accessToken, int maxResults) {
        if (accessToken == null || accessToken.isEmpty()) {
            return new ArrayList<>();
        }
        long now = System.currentTimeMillis();
        synchronized (accountSignalLock) {
            if (accessToken.equals(cachedSignalsTokenKey)
                    && !cachedLikedSignals.isEmpty()
                    && (now - cachedLikedTimestampMs) < ACCOUNT_SIGNAL_CACHE_TTL_MS) {
                return cachedLikedSignals.size() > maxResults
                        ? new ArrayList<>(cachedLikedSignals.subList(0, maxResults))
                        : new ArrayList<>(cachedLikedSignals);
            }
        }
        List<HomePersonalizationEngine.VideoSignal> fresh = fetchLikedVideoSignals(accessToken, maxResults);
        if (!fresh.isEmpty()) {
            synchronized (accountSignalLock) {
                cachedSignalsTokenKey = accessToken;
                cachedLikedSignals = new ArrayList<>(fresh);
                cachedLikedTimestampMs = System.currentTimeMillis();
            }
        }
        return fresh;
    }

    private Map<String, String> fetchChannelAvatarsCached(String accessToken, List<String> channelIds) {
        Map<String, String> out = new HashMap<>();
        List<String> toFetch = new ArrayList<>();
        synchronized (accountSignalLock) {
            for (String cid : channelIds) {
                if (cid == null || cid.isEmpty()) continue;
                String cached = cachedChannelAvatars.get(cid);
                if (cached != null && !cached.isEmpty()) {
                    out.put(cid, cached);
                } else {
                    toFetch.add(cid);
                }
            }
        }
        if (!toFetch.isEmpty()) {
            Map<String, String> fetched = fetchChannelAvatars(accessToken, toFetch);
            synchronized (accountSignalLock) {
                cachedChannelAvatars.putAll(fetched);
            }
            out.putAll(fetched);
        }
        return out;
    }

    private static List<MediaItem> filterNonShorts(List<MediaItem> raw) {
        List<MediaItem> out = new ArrayList<>();
        if (raw == null) return out;
        for (MediaItem m : raw) {
            if (m != null && !m.isShortForm() && m.getVideoId() != null && !m.getVideoId().isEmpty()) {
                out.add(m);
            }
        }
        return out;
    }

    private static List<MediaItem> filterOutVideoIds(List<MediaItem> items, Set<String> exclude) {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem m : items) {
            if (m.getVideoId() == null || !exclude.contains(m.getVideoId())) {
                out.add(m);
            }
        }
        return out;
    }

    private List<MediaItem> fetchRelatedNextItems(String videoId, String languageCode, String countryCode) {
        if (videoId == null || videoId.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("videoId", videoId);
            String json = postJson(NEXT_URL, gson.toJson(payload), null, false);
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
        for (int page = 0; page < 2 && remaining > 0; page++) {
            String url = "https://www.googleapis.com/youtube/v3/subscriptions?part=snippet&mine=true&maxResults="
                    + Math.min(50, remaining) + "&order=relevance"
                    + (pageToken.isEmpty() ? "" : "&pageToken=" + pageToken);
            String json = getJson(url, accessToken);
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
                        String avatarUrl = pickThumbnailUrlOnly(snip.get("thumbnails"));
                        if (!channelId.isEmpty() && !title.isEmpty() && seenChannels.add(channelId)) {
                            out.add(new ChannelSubscription(channelId, title, avatarUrl));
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
        List<MediaItem> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        String pageToken = "";
        int target = Math.max(1, maxResults);
        try {
            // Scan up to 4 pages (200 recent liked items) so music taste stays rich even if latest likes are non-music
            for (int page = 0; page < 4 && out.size() < target; page++) {
                String url = "https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics"
                        + "&myRating=like&maxResults=50"
                        + (pageToken.isEmpty() ? "" : "&pageToken=" + pageToken);
                String json = getJson(url, accessToken);
                if (json.isEmpty()) {
                    break;
                }
                JsonObject root = gson.fromJson(json, JsonObject.class);
                if (root == null || !root.has("items") || !root.get("items").isJsonArray()) {
                    break;
                }
                for (JsonElement el : root.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    JsonObject snip = obj.has("snippet") && obj.get("snippet").isJsonObject()
                            ? obj.getAsJsonObject("snippet") : null;
                    if (snip != null && snip.has("categoryId") && "10".equals(snip.get("categoryId").getAsString())) {
                        MediaItem m = parseDataApiVideo(obj);
                        if (m != null && m.getVideoId() != null && seen.add(m.getVideoId())) {
                            m.setMusicItem(true);
                            out.add(m);
                            if (out.size() >= target) {
                                break;
                            }
                        }
                    }
                }
                pageToken = root.has("nextPageToken") ? root.get("nextPageToken").getAsString() : "";
                if (pageToken.isEmpty()) {
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private List<MediaItem> fetchLikedVideos(String accessToken, int maxResults) {
        List<HomePersonalizationEngine.VideoSignal> signals = fetchLikedVideoSignals(accessToken, maxResults);
        List<MediaItem> out = new ArrayList<>();
        for (HomePersonalizationEngine.VideoSignal s : signals) {
            if (s != null && s.item != null) {
                out.add(s.item);
            }
        }
        return out;
    }

    private List<HomePersonalizationEngine.VideoSignal> fetchLikedVideoSignals(String accessToken, int maxResults) {
        List<HomePersonalizationEngine.VideoSignal> out = new ArrayList<>();
        if (accessToken == null || accessToken.isEmpty()) {
            return out;
        }
        int remaining = Math.min(150, Math.max(1, maxResults));
        String pageToken = "";
        for (int page = 0; page < 3 && remaining > 0; page++) {
            String url = "https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics,topicDetails"
                    + "&myRating=like&maxResults=" + Math.min(50, remaining)
                    + (pageToken.isEmpty() ? "" : "&pageToken=" + pageToken);
            String json = getJson(url, accessToken);
            if (json.isEmpty()) {
                break;
            }
            try {
                JsonObject root = gson.fromJson(json, JsonObject.class);
                if (root == null || !root.has("items") || !root.get("items").isJsonArray()) {
                    break;
                }
                for (JsonElement el : root.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    HomePersonalizationEngine.VideoSignal sig = parseDataApiVideoSignal(el.getAsJsonObject());
                    if (sig != null) {
                        out.add(sig);
                        remaining--;
                        if (remaining <= 0) break;
                    }
                }
                pageToken = root.has("nextPageToken") ? root.get("nextPageToken").getAsString() : "";
                if (pageToken.isEmpty()) {
                    break;
                }
            } catch (Exception ignored) {
                break;
            }
        }
        return out;
    }

    private List<HomePersonalizationEngine.VideoSignal> fetchVideoSignalsByIds(String accessToken, List<String> videoIds) {
        List<HomePersonalizationEngine.VideoSignal> out = new ArrayList<>();
        if (accessToken == null || accessToken.isEmpty() || videoIds == null || videoIds.isEmpty()) {
            return out;
        }
        List<String> validIds = new ArrayList<>();
        for (String id : videoIds) {
            if (id != null && !id.isEmpty() && !validIds.contains(id) && validIds.size() < 30) {
                validIds.add(id);
            }
        }
        if (validIds.isEmpty()) {
            return out;
        }
        String url = "https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics,topicDetails&id="
                + String.join(",", validIds);
        String json = getJson(url, accessToken);
        if (json.isEmpty()) {
            return out;
        }
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("items")) {
                    if (el.isJsonObject()) {
                        HomePersonalizationEngine.VideoSignal sig = parseDataApiVideoSignal(el.getAsJsonObject());
                        if (sig != null) {
                            out.add(sig);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private HomePersonalizationEngine.VideoSignal parseDataApiVideoSignal(JsonObject obj) {
        MediaItem item = parseDataApiVideo(obj);
        if (item == null) {
            return null;
        }
        String categoryId = "";
        List<String> tags = new ArrayList<>();
        if (obj.has("snippet") && obj.get("snippet").isJsonObject()) {
            JsonObject snip = obj.getAsJsonObject("snippet");
            if (snip.has("categoryId")) {
                categoryId = snip.get("categoryId").getAsString();
            }
            if (snip.has("tags") && snip.get("tags").isJsonArray()) {
                for (JsonElement t : snip.getAsJsonArray("tags")) {
                    if (t.isJsonPrimitive()) {
                        tags.add(t.getAsString());
                    }
                }
            }
        }
        List<String> topicUrls = new ArrayList<>();
        if (obj.has("topicDetails") && obj.getAsJsonObject("topicDetails").has("topicCategories")) {
            JsonElement tc = obj.getAsJsonObject("topicDetails").get("topicCategories");
            if (tc.isJsonArray()) {
                for (JsonElement u : tc.getAsJsonArray()) {
                    if (u.isJsonPrimitive()) {
                        topicUrls.add(u.getAsString());
                    }
                }
            }
        }
        return new HomePersonalizationEngine.VideoSignal(item, categoryId, tags, topicUrls);
    }

    private Map<String, String> fetchVideoCategoryLabels(String accessToken, String languageCode, String countryCode) {
        String region = countryCode != null && !countryCode.isEmpty() ? countryCode.toUpperCase(Locale.ROOT) : "US";
        String hl = languageCode != null && !languageCode.isEmpty() ? languageCode : "en";
        String cacheKey = region + ":" + hl;
        synchronized (cachedVideoCategories) {
            if (cacheKey.equals(cachedCategoryLocale) && !cachedVideoCategories.isEmpty()) {
                return new HashMap<>(cachedVideoCategories);
            }
        }
        Map<String, String> out = new HashMap<>();
        if (accessToken == null || accessToken.isEmpty()) {
            return out;
        }
        String url = "https://www.googleapis.com/youtube/v3/videoCategories?part=snippet&regionCode="
                + region + "&hl=" + hl;
        String json = getJson(url, accessToken);
        if (json.isEmpty()) {
            return out;
        }
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    String id = obj.has("id") ? obj.get("id").getAsString() : "";
                    JsonObject snip = obj.has("snippet") && obj.get("snippet").isJsonObject()
                            ? obj.getAsJsonObject("snippet") : null;
                    String title = snip != null && snip.has("title") ? snip.get("title").getAsString() : "";
                    if (!id.isEmpty() && !title.isEmpty()) {
                        out.put(id, title);
                    }
                }
            }
            if (!out.isEmpty()) {
                synchronized (cachedVideoCategories) {
                    cachedVideoCategories.clear();
                    cachedVideoCategories.putAll(out);
                    cachedCategoryLocale = cacheKey;
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private Map<String, String> fetchChannelAvatars(String accessToken, List<String> channelIds) {
        Map<String, String> out = new HashMap<>();
        if (accessToken == null || accessToken.isEmpty() || channelIds == null || channelIds.isEmpty()) {
            return out;
        }
        List<String> cleanIds = new ArrayList<>();
        for (String id : channelIds) {
            if (id != null && !id.isEmpty() && !cleanIds.contains(id) && cleanIds.size() < 45) {
                cleanIds.add(id);
            }
        }
        if (cleanIds.isEmpty()) {
            return out;
        }
        String url = "https://www.googleapis.com/youtube/v3/channels?part=snippet&id="
                + String.join(",", cleanIds);
        String json = getJson(url, accessToken);
        if (json.isEmpty()) {
            return out;
        }
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    String id = obj.has("id") ? obj.get("id").getAsString() : "";
                    JsonObject snip = obj.has("snippet") && obj.get("snippet").isJsonObject()
                            ? obj.getAsJsonObject("snippet") : null;
                    String thumb = snip != null ? pickThumbnailUrlOnly(snip.get("thumbnails")) : "";
                    if (!id.isEmpty() && !thumb.isEmpty()) {
                        out.put(id, thumb);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private List<MediaItem> fetchChannelPlaylists(String accessToken, String channelId, int maxResults) {
        List<MediaItem> out = new ArrayList<>();
        if (accessToken == null || accessToken.isEmpty() || channelId == null || channelId.isEmpty()) {
            return out;
        }
        String url = "https://www.googleapis.com/youtube/v3/playlists?part=snippet,contentDetails&channelId="
                + channelId + "&maxResults=" + Math.min(25, Math.max(1, maxResults));
        String json = getJson(url, accessToken);
        if (json.isEmpty()) {
            return out;
        }
        try {
            JsonObject root = gson.fromJson(json, JsonObject.class);
            if (root != null && root.has("items") && root.get("items").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    String pid = obj.has("id") ? obj.get("id").getAsString() : "";
                    JsonObject snip = obj.has("snippet") && obj.get("snippet").isJsonObject()
                            ? obj.getAsJsonObject("snippet") : null;
                    if (pid.isEmpty() || snip == null) continue;
                    String title = snip.has("title") ? snip.get("title").getAsString() : "";
                    String chName = snip.has("channelTitle") ? snip.get("channelTitle").getAsString() : "";
                    String thumb = pickThumbnailUrlOnly(snip.get("thumbnails"));
                    int count = 0;
                    if (obj.has("contentDetails") && obj.getAsJsonObject("contentDetails").has("itemCount")) {
                        count = obj.getAsJsonObject("contentDetails").get("itemCount").getAsInt();
                    }
                    if (!title.isEmpty() && count >= 2) {
                        MediaItem pl = new MediaItem();
                        pl.setCardKind(MediaItem.CardKind.PLAYLIST);
                        pl.setPlaylistId(pid);
                        pl.setVideoId("pl_" + pid);
                        pl.setTitle(title);
                        pl.setChannelName(chName);
                        pl.setChannelId(channelId);
                        pl.setThumbnailUrl(thumb);
                        pl.setPlaylistCountText(count + " videos");
                        out.add(pl);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private List<MediaItem> searchPlaylists(String query, String languageCode, String countryCode) {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("query", query.trim());
            payload.addProperty("params", SEARCH_PARAMS_PLAYLISTS);
            String json = postJson(SEARCH_URL, gson.toJson(payload), null);
            return parser.parsePlaylistSearchResponse(json);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<MediaItem> searchLiveStreams(String query, String languageCode, String countryCode) {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("query", query.trim());
            payload.addProperty("params", SEARCH_PARAMS_LIVE);
            String json = postJson(SEARCH_URL, gson.toJson(payload), null);
            List<MediaItem> parsed = parser.parseSearchResponse(json);
            List<MediaItem> liveOnly = new ArrayList<>();
            for (MediaItem m : parsed) {
                if (m.isLive()) {
                    liveOnly.add(m);
                }
            }
            return liveOnly;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static boolean isActiveLiveStream(MediaItem m) {
        if (m == null || !m.isLive()) return false;
        String vc = m.getViewCountText() != null ? m.getViewCountText().trim().toLowerCase(Locale.ROOT) : "";
        if (vc.isEmpty()) return false;
        return !vc.startsWith("0 ") && !vc.startsWith("1 ") && !vc.startsWith("2 ");
    }

    private static boolean isSpanishCountry(String countryCode) {
        if (countryCode == null) return false;
        String cc = countryCode.trim().toUpperCase(Locale.ROOT);
        return "AR".equals(cc) || "ES".equals(cc) || "MX".equals(cc) || "CL".equals(cc)
                || "CO".equals(cc) || "UY".equals(cc) || "PE".equals(cc) || "EC".equals(cc)
                || "VE".equals(cc) || "PY".equals(cc) || "BO".equals(cc) || "CR".equals(cc);
    }

    public HomeFeedResult fetchChannelFeed(
            String accessToken,
            String channelId,
            String channelTitle,
            String languageCode,
            String countryCode
    ) {
        HomeFeedResult result = new HomeFeedResult();
        List<ShelfSection> shelves = new ArrayList<>();
        boolean hasToken = accessToken != null && !accessToken.isEmpty();
        String titleLabel = (channelTitle != null && !channelTitle.isEmpty()) ? channelTitle : "Channel";

        if (hasToken && channelId != null && !channelId.isEmpty()) {
            String uploadsId = toUploadsPlaylistId(channelId);
            CompletableFuture<List<MediaItem>> fUploads = uploadsId.isEmpty()
                    ? CompletableFuture.completedFuture(new ArrayList<>())
                    : CompletableFuture.supplyAsync(() -> fetchPlaylistVideos(accessToken, uploadsId, 30), PARALLEL_POOL);
            CompletableFuture<List<MediaItem>> fPlaylists = CompletableFuture.supplyAsync(
                    () -> fetchChannelPlaylists(accessToken, channelId, 12), PARALLEL_POOL);

            List<MediaItem> uploads = fUploads.join();
            List<MediaItem> playlists = fPlaylists.join();

            List<MediaItem> regularVideos = filterNonShorts(uploads);
            List<MediaItem> channelShorts = filterStrictShorts(uploads);

            if (!regularVideos.isEmpty()) {
                sortNewestFirst(regularVideos);
                shelves.add(new ShelfSection("Videos \u00B7 " + titleLabel, regularVideos));
            }
            if (!channelShorts.isEmpty()) {
                ShelfSection sh = new ShelfSection("Shorts \u00B7 " + titleLabel, channelShorts);
                sh.setCardStyle(ShelfSection.CardStyle.SHORTS_VERTICAL);
                shelves.add(sh);
            }
            if (!playlists.isEmpty()) {
                ShelfSection pl = new ShelfSection("Playlists \u00B7 " + titleLabel, playlists);
                pl.setExtendable(false);
                shelves.add(pl);
            }
        }

        if (shelves.isEmpty() && channelId != null && !channelId.isEmpty()) {
            try {
                JsonObject payload = buildWebContextPayload(languageCode, countryCode);
                payload.addProperty("browseId", channelId);
                String json = postJson(BROWSE_URL, gson.toJson(payload), null);
                HomeFeedResult browsed = parser.parseBrowseResponse(json);
                if (!browsed.getShelves().isEmpty()) {
                    shelves.addAll(browsed.getShelves());
                } else {
                    List<MediaItem> searched = parser.parseSearchResponse(json);
                    if (!searched.isEmpty()) {
                        shelves.add(new ShelfSection(titleLabel, searched));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (shelves.isEmpty() && channelTitle != null && !channelTitle.isEmpty()) {
            try {
                List<MediaItem> searched = search(channelTitle, languageCode, countryCode);
                if (!searched.isEmpty()) {
                    shelves.add(new ShelfSection(titleLabel, searched));
                }
            } catch (Exception ignored) {
            }
        }
        result.setShelves(shelves);
        return result;
    }
    public List<MediaItem> fetchPlaylistVideosWithFallback(
            String accessToken,
            String playlistId,
            int maxResults,
            String languageCode,
            String countryCode
    ) {
        if (playlistId == null || playlistId.isEmpty()) {
            return new ArrayList<>();
        }
        List<MediaItem> apiItems = fetchPlaylistVideos(accessToken, playlistId, maxResults);
        if (!apiItems.isEmpty()) {
            return apiItems;
        }
        try {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("browseId", playlistId.startsWith("VL") ? playlistId : "VL" + playlistId);
            String json = postJson(BROWSE_URL, gson.toJson(payload), null);
            List<MediaItem> parsed = parser.parseSearchResponse(json);
            for (MediaItem m : parsed) {
                if (m.getPlaylistId() == null || m.getPlaylistId().isEmpty()) {
                    m.setPlaylistId(playlistId);
                }
            }
            return parsed;
        } catch (Exception e) {
            return new ArrayList<>();
        }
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
        String found = pickThumbnailUrlOnly(thumbsEl);
        if (!found.isEmpty()) {
            return found;
        }
        return (videoId != null && !videoId.isEmpty())
                ? "https://i.ytimg.com/vi/" + videoId + "/hq720.jpg" : "";
    }

    private static String pickThumbnailUrlOnly(JsonElement thumbsEl) {
        if (thumbsEl != null && thumbsEl.isJsonObject()) {
            JsonObject t = thumbsEl.getAsJsonObject();
            for (String key : Arrays.asList("maxres", "standard", "high", "medium", "default")) {
                if (t.has(key) && t.get(key).isJsonObject() && t.getAsJsonObject(key).has("url")) {
                    return t.getAsJsonObject(key).get("url").getAsString();
                }
            }
        }
        return "";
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
            if (count <= 0L) {
                return "";
            }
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
                if (response.code() == 403) {
                    httpClient.connectionPool().evictAll();
                }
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
        final String avatarUrl;

        ChannelSubscription(String channelId, String title, String avatarUrl) {
            this.channelId = channelId;
            this.title = title;
            this.avatarUrl = avatarUrl != null ? avatarUrl : "";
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

    public boolean isChannelSubscribed(String accessToken, String channelId) {
        return fetchSubscriptionResourceId(accessToken, channelId) != null;
    }

    public boolean setChannelSubscribed(String accessToken, String channelId, boolean subscribe) {
        if (accessToken == null || accessToken.isEmpty() || channelId == null || channelId.isEmpty()) {
            return false;
        }
        if (subscribe) {
            JsonObject resourceId = new JsonObject();
            resourceId.addProperty("kind", "youtube#channel");
            resourceId.addProperty("channelId", channelId);
            JsonObject snippet = new JsonObject();
            snippet.add("resourceId", resourceId);
            JsonObject body = new JsonObject();
            body.add("snippet", snippet);

            Request request = new Request.Builder()
                    .url("https://www.googleapis.com/youtube/v3/subscriptions?part=snippet")
                    .post(RequestBody.create(gson.toJson(body), JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer " + accessToken)
                    .build();
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful()) {
                    synchronized (accountSignalLock) {
                        cachedSubs = new ArrayList<>();
                        cachedSubsTimestampMs = 0L;
                    }
                    return true;
                }
                return false;
            } catch (Exception e) {
                return false;
            }
        } else {
            String subId = fetchSubscriptionResourceId(accessToken, channelId);
            if (subId == null || subId.isEmpty()) {
                return false;
            }
            Request request = new Request.Builder()
                    .url("https://www.googleapis.com/youtube/v3/subscriptions?id=" + subId)
                    .delete()
                    .header("Authorization", "Bearer " + accessToken)
                    .build();
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful()) {
                    synchronized (accountSignalLock) {
                        cachedSubs = new ArrayList<>();
                        cachedSubsTimestampMs = 0L;
                    }
                    return true;
                }
                return false;
            } catch (Exception e) {
                return false;
            }
        }
    }

    private String fetchSubscriptionResourceId(String accessToken, String channelId) {
        if (accessToken == null || accessToken.isEmpty() || channelId == null || channelId.isEmpty()) {
            return null;
        }
        String url = "https://www.googleapis.com/youtube/v3/subscriptions?part=id&mine=true&forChannelId=" + channelId;
        Request request = new Request.Builder()
                .url(url)
                .get()
                .header("Authorization", "Bearer " + accessToken)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                return null;
            }
            JsonObject root = gson.fromJson(response.body().string(), JsonObject.class);
            if (root == null || !root.has("items") || !root.get("items").isJsonArray()) {
                return null;
            }
            JsonArray items = root.getAsJsonArray("items");
            if (items.size() == 0 || !items.get(0).isJsonObject()) {
                return null;
            }
            JsonObject first = items.get(0).getAsJsonObject();
            return first.has("id") ? first.get("id").getAsString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    public List<VideoComment> fetchVideoComments(String videoId, String languageCode, String countryCode) {
        List<VideoComment> comments = new ArrayList<>();
        try {
            JsonObject nextPayload = buildCleanWebContextPayload(languageCode, countryCode);
            nextPayload.addProperty("videoId", videoId);
            String nextJson = postJson(NEXT_URL, gson.toJson(nextPayload), null, false);
            String token = findCommentsContinuation(nextJson);
            if (token.isEmpty()) {
                return comments;
            }
            JsonObject contPayload = buildCleanWebContextPayload(languageCode, countryCode);
            contPayload.addProperty("continuation", token);
            String commentsJson = postJson(NEXT_URL, gson.toJson(contPayload), null, false);
            if (commentsJson.isEmpty()) {
                JsonObject tvCont = buildTvContextPayload(languageCode, countryCode);
                tvCont.addProperty("continuation", token);
                commentsJson = postJson(NEXT_URL, gson.toJson(tvCont), null, false);
            }
            parseCommentThreads(commentsJson, comments);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return comments;
    }

    public List<VideoComment> fetchCommentReplies(String repliesToken, String languageCode, String countryCode) {
        List<VideoComment> replies = new ArrayList<>();
        if (repliesToken == null || repliesToken.isEmpty()) {
            return replies;
        }
        try {
            JsonObject contPayload = buildCleanWebContextPayload(languageCode, countryCode);
            contPayload.addProperty("continuation", repliesToken);
            String repliesJson = postJson(NEXT_URL, gson.toJson(contPayload), null, false);
            if (repliesJson.isEmpty()) {
                JsonObject tvCont = buildTvContextPayload(languageCode, countryCode);
                tvCont.addProperty("continuation", repliesToken);
                repliesJson = postJson(NEXT_URL, gson.toJson(tvCont), null, false);
            }
            parseCommentThreads(repliesJson, replies);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return replies;
    }

    public boolean performCommentAction(String accessToken, String actionParams, String languageCode, String countryCode) {
        if (accessToken == null || accessToken.isEmpty() || actionParams == null || actionParams.isEmpty()) {
            return false;
        }
        try {
            JsonObject payload = buildCleanWebContextPayload(languageCode, countryCode);
            JsonArray actions = new JsonArray();
            actions.add(actionParams);
            payload.add("actions", actions);
            String res = postJson("https://youtubei.googleapis.com/youtubei/v1/comment/perform_comment_action",
                    gson.toJson(payload), accessToken);
            return res != null && !res.isEmpty() && !res.contains("\"error\"");
        } catch (Exception ignored) {
            return false;
        }
    }

    private JsonObject buildCleanWebContextPayload(String languageCode, String countryCode) {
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
        Map<String, String> keyToRepliesToken = new LinkedHashMap<>();
        collectReplyTokensRecursive(root, keyToRepliesToken);
        collectCommentsRecursive(root, out, keyToRepliesToken);
    }

    private void collectReplyTokensRecursive(JsonElement node, Map<String, String> keyToRepliesToken) {
        if (node == null || node.isJsonNull()) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("commentThreadRenderer") && obj.get("commentThreadRenderer").isJsonObject()) {
                JsonObject ctr = obj.getAsJsonObject("commentThreadRenderer");
                String commentKey = "";
                if (ctr.has("commentViewModel") && ctr.get("commentViewModel").isJsonObject()) {
                    JsonObject cvmWrap = ctr.getAsJsonObject("commentViewModel");
                    if (cvmWrap.has("commentViewModel") && cvmWrap.get("commentViewModel").isJsonObject()) {
                        JsonObject cvm = cvmWrap.getAsJsonObject("commentViewModel");
                        if (cvm.has("commentKey")) {
                            commentKey = cvm.get("commentKey").getAsString();
                        }
                    }
                }
                if (!commentKey.isEmpty() && ctr.has("replies") && ctr.get("replies").isJsonObject()) {
                    String rTok = extractContinuationTokenRecursive(ctr.get("replies"));
                    if (!rTok.isEmpty()) {
                        keyToRepliesToken.put(commentKey, rTok);
                    }
                }
            }
            for (String key : obj.keySet()) {
                collectReplyTokensRecursive(obj.get(key), keyToRepliesToken);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectReplyTokensRecursive(el, keyToRepliesToken);
            }
        }
    }

    private void collectCommentsRecursive(
            JsonElement node,
            List<VideoComment> out,
            Map<String, String> keyToRepliesToken
    ) {
        if (node == null || node.isJsonNull() || out.size() >= 40) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("commentEntityPayload")) {
                JsonObject payload = obj.getAsJsonObject("commentEntityPayload");
                String entityKey = payload.has("key") && !payload.get("key").isJsonNull()
                        ? payload.get("key").getAsString() : "";
                JsonObject props = payload.has("properties") && payload.get("properties").isJsonObject()
                        ? payload.getAsJsonObject("properties") : null;
                JsonObject author = payload.has("author") && payload.get("author").isJsonObject()
                        ? payload.getAsJsonObject("author") : null;
                JsonObject toolbar = payload.has("toolbar") && payload.get("toolbar").isJsonObject()
                        ? payload.getAsJsonObject("toolbar") : null;
                if (props != null) {
                    String commentId = props.has("commentId") && !props.get("commentId").isJsonNull()
                            ? props.get("commentId").getAsString() : "";
                    String text = "";
                    List<String> gifUrls = new ArrayList<>();
                    if (props.has("content") && props.get("content").isJsonObject()) {
                        JsonObject contentObj = props.getAsJsonObject("content");
                        if (contentObj.has("content") && !contentObj.get("content").isJsonNull()) {
                            text = contentObj.get("content").getAsString();
                        }
                        if (contentObj.has("attachmentRuns") && contentObj.get("attachmentRuns").isJsonArray()) {
                            collectGifUrlsFromAttachmentRuns(contentObj.getAsJsonArray("attachmentRuns"), gifUrls);
                        }
                    }
                    String published = props.has("publishedTime") && !props.get("publishedTime").isJsonNull()
                            ? props.get("publishedTime").getAsString() : "";
                    String authorName = author != null && author.has("displayName") && !author.get("displayName").isJsonNull()
                            ? author.get("displayName").getAsString() : "";
                    String avatarUrl = author != null && author.has("avatarThumbnailUrl") && !author.get("avatarThumbnailUrl").isJsonNull()
                            ? author.get("avatarThumbnailUrl").getAsString() : "";
                    String likes = toolbar != null && toolbar.has("likeCountNotliked") && !toolbar.get("likeCountNotliked").isJsonNull()
                            ? toolbar.get("likeCountNotliked").getAsString() : "";
                    String replyCount = toolbar != null && toolbar.has("replyCount") && !toolbar.get("replyCount").isJsonNull()
                            ? toolbar.get("replyCount").getAsString() : "";
                    if (!text.isEmpty() || !gifUrls.isEmpty()) {
                        VideoComment vc = new VideoComment(authorName, published, text, likes);
                        vc.setCommentId(commentId);
                        vc.setAuthorAvatarUrl(avatarUrl);
                        vc.setReplyCountText(replyCount);
                        vc.setGifUrls(gifUrls);
                        String rTok = keyToRepliesToken.get(entityKey);
                        if (rTok != null && !rTok.isEmpty()) {
                            vc.setRepliesToken(rTok);
                        }
                        out.add(vc);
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
                String commentId = cr.has("commentId") && !cr.get("commentId").isJsonNull()
                        ? cr.get("commentId").getAsString() : "";
                if (!text.isEmpty()) {
                    VideoComment vc = new VideoComment(authorName, published, text, likes);
                    vc.setCommentId(commentId);
                    out.add(vc);
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectCommentsRecursive(obj.get(key), out, keyToRepliesToken);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectCommentsRecursive(el, out, keyToRepliesToken);
            }
        }
    }

    private void collectGifUrlsFromAttachmentRuns(JsonArray runs, List<String> out) {
        if (runs == null) {
            return;
        }
        for (JsonElement el : runs) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject run = el.getAsJsonObject();
            if (!run.has("element") || !run.get("element").isJsonObject()) {
                continue;
            }
            String url = findFirstImageUrlRecursive(run.getAsJsonObject("element"));
            if (!url.isEmpty() && !out.contains(url) && out.size() < 4) {
                out.add(url);
            }
        }
    }

    private String findFirstImageUrlRecursive(JsonElement node) {
        if (node == null || node.isJsonNull()) {
            return "";
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("url") && !obj.get("url").isJsonNull() && obj.get("url").isJsonPrimitive()) {
                String u = obj.get("url").getAsString();
                if (u.startsWith("http")) {
                    return u;
                }
            }
            for (String key : obj.keySet()) {
                String found = findFirstImageUrlRecursive(obj.get(key));
                if (!found.isEmpty()) {
                    return found;
                }
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                String found = findFirstImageUrlRecursive(el);
                if (!found.isEmpty()) {
                    return found;
                }
            }
        }
        return "";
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

    public List<MediaItem> searchSinglePage(String query, String languageCode, String countryCode) throws IOException {
        return searchFirstPage(query, languageCode, countryCode, 1).getItems();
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
        JsonObject payload = buildCleanWebContextPayload(languageCode, countryCode);
        payload.addProperty("query", query);
        String responseJson = postJson(SEARCH_URL, gson.toJson(payload), null, false);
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

    private String postCleanWebJson(String url, String jsonBody) throws IOException {
        return postJson(url, jsonBody, null, true);
    }

    private String postJson(String url, String jsonBody, String accessToken) throws IOException {
        return postJson(url, jsonBody, accessToken, true);
    }

    private String postJson(String url, String jsonBody, String accessToken, boolean includeVisitorData) throws IOException {
        String targetUrl = url;
        boolean hasToken = accessToken != null && !accessToken.isEmpty();
        if (!hasToken && targetUrl.contains("/youtubei/v1/") && !targetUrl.contains("key=")) {
            targetUrl = targetUrl + (targetUrl.contains("?") ? "&" : "?") + "key=" + INNERTUBE_API_KEY;
        }
        RequestBody body = RequestBody.create(jsonBody, JSON_MEDIA_TYPE);
        Request.Builder builder = new Request.Builder()
                .url(targetUrl)
                .post(body)
                .header("Content-Type", "application/json")
                .header("User-Agent", COBALT_USER_AGENT)
                .header("Referer", "https://www.youtube.com/tv");
        if (includeVisitorData && !targetUrl.contains("/visitor_id")) {
            String visitor = cachedVisitorData;
            if (visitor != null && !visitor.isEmpty()) {
                builder.header("X-Goog-Visitor-Id", visitor);
            }
        }
        if (hasToken) {
            builder.header("Authorization", "Bearer " + accessToken);
        }

        try (Response response = httpClient.newCall(builder.build()).execute()) {
            ResponseBody responseBody = response.body();
            if (!response.isSuccessful() || responseBody == null) {
                if (response.code() == 403) {
                    httpClient.connectionPool().evictAll();
                }
                return "";
            }
            return responseBody.string();
        }
    }

    private void ensureVisitorData(String languageCode, String countryCode) {
        if (!cachedVisitorData.isEmpty()) {
            return;
        }
        try {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            String json = postJson(VISITOR_ID_URL, gson.toJson(payload), null);
            if (!json.isEmpty()) {
                JsonObject root = gson.fromJson(json, JsonObject.class);
                if (root != null && root.has("responseContext") && root.get("responseContext").isJsonObject()) {
                    JsonObject rc = root.getAsJsonObject("responseContext");
                    String vd = rc.has("visitorData") && !rc.get("visitorData").isJsonNull()
                            ? rc.get("visitorData").getAsString() : "";
                    if (!vd.isEmpty()) {
                        cachedVisitorData = vd;
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static final class PlaybackTrackingSession {
        public final String videoId;
        public final String cpn;
        public final String playbackUrl;
        public final String watchtimeUrl;
        public final long durationSeconds;
        public final String languageCode;
        public final String countryCode;
        public volatile long lastWatchtimeSec;

        PlaybackTrackingSession(String videoId, String cpn, String playbackUrl, String watchtimeUrl,
                long durationSeconds, String languageCode, String countryCode) {
            this.videoId = videoId;
            this.cpn = cpn;
            this.playbackUrl = playbackUrl;
            this.watchtimeUrl = watchtimeUrl;
            this.durationSeconds = durationSeconds;
            this.languageCode = languageCode;
            this.countryCode = countryCode;
        }
    }

    public static final class TvPoTokenSession {
        public final String poToken;
        public final String visitorData;
        public final String livingRoomPoTokenId;
        public final int signatureTimestamp;

        public TvPoTokenSession(String poToken, String visitorData, String livingRoomPoTokenId, int signatureTimestamp) {
            this.poToken = poToken;
            this.visitorData = visitorData;
            this.livingRoomPoTokenId = livingRoomPoTokenId;
            this.signatureTimestamp = signatureTimestamp;
        }
    }

    public interface TvPoTokenSupplier {
        TvPoTokenSession getTvPoTokenSession();
    }

    private volatile TvPoTokenSupplier tvPoTokenSupplier;

    public void setTvPoTokenSupplier(TvPoTokenSupplier supplier) {
        this.tvPoTokenSupplier = supplier;
    }

    public PlaybackTrackingSession startPlaybackTracking(
            String accessToken,
            String videoId,
            long durationSeconds,
            String languageCode,
            String countryCode) {
        if (accessToken == null || accessToken.trim().isEmpty()
                || videoId == null || videoId.trim().isEmpty()) {
            return null;
        }
        try {
            String hl = languageCode != null && !languageCode.isEmpty() ? languageCode : "en";
            String gl = countryCode != null && !countryCode.isEmpty() ? countryCode : "US";
            String cpn = generateCpn();
            String wwwPlayerUrl = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false";
            JsonObject tracking = null;

            TvPoTokenSupplier supplier = this.tvPoTokenSupplier;
            TvPoTokenSession potSession = supplier != null ? supplier.getTvPoTokenSession() : null;
            if (potSession != null && potSession.poToken != null && !potSession.poToken.isEmpty()) {
                String tvClientVersion = "7.20261216.16.00";
                JsonObject tvAppInfo = new JsonObject();
                tvAppInfo.addProperty("appQuality", "TV_APP_QUALITY_FULL_ANIMATION");
                tvAppInfo.addProperty("zylonLeftNav", true);
                if (potSession.livingRoomPoTokenId != null && !potSession.livingRoomPoTokenId.isEmpty()) {
                    tvAppInfo.addProperty("livingRoomPoTokenId", potSession.livingRoomPoTokenId);
                }
                JsonObject potTvClient = new JsonObject();
                potTvClient.addProperty("clientName", "TVHTML5");
                potTvClient.addProperty("clientVersion", tvClientVersion);
                potTvClient.addProperty("clientScreen", "WATCH");
                potTvClient.addProperty("userAgent", COBALT_USER_AGENT);
                potTvClient.addProperty("browserName", "Cobalt");
                potTvClient.addProperty("browserVersion", "25.lts.30.1034943-gold");
                potTvClient.addProperty("osName", "Macintosh");
                potTvClient.addProperty("osVersion", "10_15_7");
                potTvClient.addProperty("hl", hl);
                potTvClient.addProperty("gl", gl);
                if (potSession.visitorData != null && !potSession.visitorData.isEmpty()) {
                    potTvClient.addProperty("visitorData", potSession.visitorData);
                }
                potTvClient.add("tvAppInfo", tvAppInfo);
                JsonObject potUser = new JsonObject();
                potUser.addProperty("enableSafetyMode", false);
                potUser.addProperty("lockedSafetyMode", false);
                JsonObject potCtx = new JsonObject();
                potCtx.add("client", potTvClient);
                potCtx.add("user", potUser);
                int tclSts = potSession.signatureTimestamp > 0 ? potSession.signatureTimestamp : 20802001;
                JsonObject potContentPlayback = new JsonObject();
                potContentPlayback.addProperty("html5Preference", "HTML5_PREF_WANTS");
                potContentPlayback.addProperty("lactMilliseconds", 60000);
                potContentPlayback.addProperty("isInlinePlaybackNoAd", true);
                potContentPlayback.addProperty("signatureTimestamp", tclSts);
                JsonObject potDeviceCaps = new JsonObject();
                potDeviceCaps.addProperty("supportsVp9Encoding", true);
                potDeviceCaps.addProperty("supportXhr", false);
                JsonObject potPlaybackCtx = new JsonObject();
                potPlaybackCtx.add("contentPlaybackContext", potContentPlayback);
                potPlaybackCtx.add("devicePlaybackCapabilities", potDeviceCaps);
                JsonObject serviceIntegrity = new JsonObject();
                serviceIntegrity.addProperty("poToken", potSession.poToken);
                JsonObject potPayload = new JsonObject();
                potPayload.add("context", potCtx);
                potPayload.add("playbackContext", potPlaybackCtx);
                potPayload.add("serviceIntegrityDimensions", serviceIntegrity);
                potPayload.addProperty("videoId", videoId);
                potPayload.addProperty("cpn", cpn);
                potPayload.addProperty("racyCheckOk", true);
                potPayload.addProperty("contentCheckOk", true);

                Request.Builder potReqBuilder = new Request.Builder()
                        .url(wwwPlayerUrl)
                        .post(RequestBody.create(gson.toJson(potPayload), JSON_MEDIA_TYPE))
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("User-Agent", COBALT_USER_AGENT)
                        .header("Referer", "https://www.youtube.com/tv#/watch?v=" + videoId)
                        .header("Origin", "https://www.youtube.com")
                        .header("X-YouTube-Client-Name", "7")
                        .header("X-YouTube-Client-Version", tvClientVersion);
                if (potSession.visitorData != null && !potSession.visitorData.isEmpty()) {
                    potReqBuilder.header("X-Goog-Visitor-Id", potSession.visitorData);
                }
                String potJson = "";
                try (Response potResp = httpClient.newCall(potReqBuilder.build()).execute()) {
                    if (potResp.isSuccessful() && potResp.body() != null) {
                        potJson = potResp.body().string();
                    }
                }
                JsonObject potRoot = potJson.isEmpty() ? null : com.google.gson.JsonParser.parseString(potJson).getAsJsonObject();
                tracking = potRoot != null && potRoot.has("playbackTracking") && potRoot.get("playbackTracking").isJsonObject()
                        ? potRoot.getAsJsonObject("playbackTracking") : null;
            }

            if (tracking == null) {
            String vd = ensureTvVisitorData();
            int sts = ensureSignatureTimestamp();
            String tvDowngradedUa = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";
            JsonObject tvClient = new JsonObject();
            tvClient.addProperty("clientName", "TVHTML5");
            tvClient.addProperty("clientVersion", "5.20260901");
            tvClient.addProperty("clientScreen", "WATCH");
            tvClient.addProperty("userAgent", tvDowngradedUa);
            tvClient.addProperty("browserName", "Cobalt");
            tvClient.addProperty("browserVersion", "Version");
            tvClient.addProperty("osName", "Macintosh");
            tvClient.addProperty("osVersion", "10_15_7");
            tvClient.addProperty("hl", hl);
            tvClient.addProperty("gl", gl);
            if (vd != null && !vd.isEmpty()) {
                tvClient.addProperty("visitorData", vd);
            }
            JsonObject tvUser = new JsonObject();
            tvUser.addProperty("enableSafetyMode", false);
            tvUser.addProperty("lockedSafetyMode", false);
            JsonObject tvCtx = new JsonObject();
            tvCtx.add("client", tvClient);
            tvCtx.add("user", tvUser);
            JsonObject contentPlaybackCtx = new JsonObject();
            contentPlaybackCtx.addProperty("html5Preference", "HTML5_PREF_WANTS");
            contentPlaybackCtx.addProperty("lactMilliseconds", 60000);
            contentPlaybackCtx.addProperty("isInlinePlaybackNoAd", true);
            contentPlaybackCtx.addProperty("signatureTimestamp", sts);
            JsonObject devicePlaybackCaps = new JsonObject();
            devicePlaybackCaps.addProperty("supportsVp9Encoding", true);
            devicePlaybackCaps.addProperty("supportXhr", false);
            JsonObject playbackCtx = new JsonObject();
            playbackCtx.add("contentPlaybackContext", contentPlaybackCtx);
            playbackCtx.add("devicePlaybackCapabilities", devicePlaybackCaps);
            JsonObject tvPayload = new JsonObject();
            tvPayload.add("context", tvCtx);
            tvPayload.add("playbackContext", playbackCtx);
            tvPayload.addProperty("videoId", videoId);
            tvPayload.addProperty("cpn", cpn);
            tvPayload.addProperty("racyCheckOk", true);
            tvPayload.addProperty("contentCheckOk", true);

            Request.Builder tvReqBuilder = new Request.Builder()
                    .url(wwwPlayerUrl)
                    .post(RequestBody.create(gson.toJson(tvPayload), JSON_MEDIA_TYPE))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + accessToken)
                    .header("User-Agent", tvDowngradedUa)
                    .header("Referer", "https://www.youtube.com/tv#/watch?v=" + videoId)
                    .header("Origin", "https://www.youtube.com")
                    .header("X-YouTube-Client-Name", "7")
                    .header("X-YouTube-Client-Version", "5.20260901");
            if (vd != null && !vd.isEmpty()) {
                tvReqBuilder.header("X-Goog-Visitor-Id", vd);
            }
            Request tvReq = tvReqBuilder.build();
            String json = "";
            try (Response tvResp = httpClient.newCall(tvReq).execute()) {
                if (tvResp.isSuccessful() && tvResp.body() != null) {
                    json = tvResp.body().string();
                }
            }
            JsonObject root = json.isEmpty() ? null : com.google.gson.JsonParser.parseString(json).getAsJsonObject();
            tracking = root != null && root.has("playbackTracking") && root.get("playbackTracking").isJsonObject()
                    ? root.getAsJsonObject("playbackTracking") : null;
            }
            if (tracking == null) {
                String vd = ensureTvVisitorData();
                JsonObject visClient = new JsonObject();
                visClient.addProperty("clientName", "VISIONOS");
                visClient.addProperty("clientVersion", "1.02");
                visClient.addProperty("deviceMake", "Apple");
                visClient.addProperty("deviceModel", "RealityDevice17,1");
                visClient.addProperty("osName", "visionOS");
                visClient.addProperty("osVersion", "26.5.23O471");
                visClient.addProperty("hl", hl);
                visClient.addProperty("gl", gl);
                if (vd != null && !vd.isEmpty()) {
                    visClient.addProperty("visitorData", vd);
                }
                JsonObject visCtx = new JsonObject();
                visCtx.add("client", visClient);
                JsonObject visPayload = new JsonObject();
                visPayload.add("context", visCtx);
                visPayload.addProperty("videoId", videoId);
                visPayload.addProperty("cpn", cpn);
                visPayload.addProperty("racyCheckOk", true);
                visPayload.addProperty("contentCheckOk", true);
                Request.Builder visReqBuilder = new Request.Builder()
                        .url(PLAYER_URL + "&key=" + INNERTUBE_API_KEY)
                        .post(RequestBody.create(gson.toJson(visPayload), JSON_MEDIA_TYPE))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15");
                if (vd != null && !vd.isEmpty()) {
                    visReqBuilder.header("X-Goog-Visitor-Id", vd);
                }
                Request visReq = visReqBuilder.build();
                String vJson = "";
                try (Response visResp = httpClient.newCall(visReq).execute()) {
                    if (visResp.isSuccessful() && visResp.body() != null) {
                        vJson = visResp.body().string();
                    }
                }
                JsonObject vRoot = vJson.isEmpty() ? null : com.google.gson.JsonParser.parseString(vJson).getAsJsonObject();
                tracking = vRoot != null && vRoot.has("playbackTracking") && vRoot.get("playbackTracking").isJsonObject()
                        ? vRoot.getAsJsonObject("playbackTracking") : null;
            }
            if (tracking == null) {
                return null;
            }
            String playbackUrl = extractTrackingBaseUrl(tracking, "videostatsPlaybackUrl");
            String watchtimeUrl = extractTrackingBaseUrl(tracking, "videostatsWatchtimeUrl");
            if (playbackUrl.isEmpty() && watchtimeUrl.isEmpty()) {
                return null;
            }
            PlaybackTrackingSession session = new PlaybackTrackingSession(
                    videoId, cpn, playbackUrl, watchtimeUrl, Math.max(0L, durationSeconds), hl, gl);
            if (!playbackUrl.isEmpty()) {
                sendStatsPing(accessToken, playbackUrl, session, 0L, 0L, false, true);
            }
            if (!watchtimeUrl.isEmpty()) {
                sendStatsPing(accessToken, watchtimeUrl, session, 0L, 1L, false, false);
                session.lastWatchtimeSec = 1L;
            }
            return session;
        } catch (Exception e) {
            return null;
        }
    }

    public void pingWatchtime(
            String accessToken,
            PlaybackTrackingSession session,
            long currentPosSec,
            boolean isFinal) {
        if (accessToken == null || accessToken.trim().isEmpty()
                || session == null || session.watchtimeUrl == null || session.watchtimeUrl.isEmpty()) {
            return;
        }
        long st = Math.max(0L, session.lastWatchtimeSec);
        long et = Math.max(st, currentPosSec);
        if (!isFinal && (et - st) < 10L) {
            return;
        }
        try {
            sendStatsPing(accessToken, session.watchtimeUrl, session, st, et, isFinal, false);
            session.lastWatchtimeSec = et;
        } catch (Exception ignored) {
        }
    }

    private void sendStatsPing(
            String accessToken,
            String baseUrl,
            PlaybackTrackingSession session,
            long stSec,
            long etSec,
            boolean isFinal,
            boolean isPlaybackStart) throws IOException {
        okhttp3.HttpUrl parsed = okhttp3.HttpUrl.parse(baseUrl);
        if (parsed == null) {
            return;
        }
        okhttp3.HttpUrl.Builder url = parsed.newBuilder();
        if ("s.youtube.com".equalsIgnoreCase(parsed.host())) {
            url.host("www.youtube.com");
        }
        String existingC = parsed.queryParameter("c");
        if (existingC == null || existingC.isEmpty()) {
            url.setQueryParameter("c", "VISIONOS");
        }
        url.setQueryParameter("ver", "2")
                .setQueryParameter("cpn", session.cpn)
                .setQueryParameter("cmt", String.valueOf(etSec))
                .setQueryParameter("hl", session.languageCode)
                .setQueryParameter("gl", session.countryCode)
                .setQueryParameter("state", "playing")
                .setQueryParameter("final", isFinal ? "1" : "0");
        if (session.durationSeconds > 0L) {
            url.setQueryParameter("len", String.valueOf(session.durationSeconds));
        }
        if (isPlaybackStart) {
            url.setQueryParameter("rtn", "1");
            url.setQueryParameter("lact", "1000");
        } else {
            url.setQueryParameter("st", String.valueOf(stSec));
            url.setQueryParameter("et", String.valueOf(etSec));
        }
        Request req = new Request.Builder()
                .url(url.build())
                .get()
                .header("Authorization", "Bearer " + accessToken)
                .header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15")
                .build();
        try (Response ignored = httpClient.newCall(req).execute()) {
        }
    }

    private static String extractTrackingBaseUrl(JsonObject tracking, String key) {
        if (tracking == null || !tracking.has(key) || !tracking.get(key).isJsonObject()) {
            return "";
        }
        JsonObject obj = tracking.getAsJsonObject(key);
        return obj.has("baseUrl") && !obj.get("baseUrl").isJsonNull()
                ? obj.get("baseUrl").getAsString() : "";
    }

    private volatile int cachedSignatureTimestamp = 0;
    private volatile String cachedTvVisitorData = "";

    private String ensureTvVisitorData() {
        if (cachedTvVisitorData != null && !cachedTvVisitorData.isEmpty()) {
            return cachedTvVisitorData;
        }
        try {
            Request req = new Request.Builder()
                    .url("https://www.youtube.com/tv")
                    .get()
                    .header("User-Agent", COBALT_USER_AGENT)
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                if (resp.isSuccessful() && resp.body() != null) {
                    String html = resp.body().string();
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"VISITOR_DATA\":\"([^\"]+)\"").matcher(html);
                    if (m.find()) {
                        cachedTvVisitorData = m.group(1);
                        return cachedTvVisitorData;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return cachedVisitorData;
    }

    private int ensureSignatureTimestamp() {
        if (cachedSignatureTimestamp > 0) {
            return cachedSignatureTimestamp;
        }
        try {
            Request apiReq = new Request.Builder()
                    .url("https://www.youtube.com/iframe_api")
                    .get()
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
                    .build();
            String apiBody = "";
            try (Response apiResp = httpClient.newCall(apiReq).execute()) {
                if (apiResp.isSuccessful() && apiResp.body() != null) {
                    apiBody = apiResp.body().string();
                }
            }
            java.util.regex.Matcher pm = java.util.regex.Pattern.compile("player\\\\/([a-zA-Z0-9_-]+)\\\\/").matcher(apiBody);
            if (pm.find()) {
                String playerId = pm.group(1);
                Request jsReq = new Request.Builder()
                        .url("https://www.youtube.com/s/player/" + playerId + "/player_ias.vflset/en_US/base.js")
                        .get()
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
                        .build();
                try (Response jsResp = httpClient.newCall(jsReq).execute()) {
                    if (jsResp.isSuccessful() && jsResp.body() != null) {
                        String jsBody = jsResp.body().string();
                        java.util.regex.Matcher sm = java.util.regex.Pattern.compile("signatureTimestamp:(\\d+)").matcher(jsBody);
                        if (sm.find()) {
                            cachedSignatureTimestamp = Integer.parseInt(sm.group(1));
                            return cachedSignatureTimestamp;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return 20802;
    }

    private static String generateCpn() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        java.security.SecureRandom rnd = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            sb.append(chars.charAt(rnd.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private JsonObject buildTvContextPayload(String languageCode, String countryCode) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "TVHTML5");
        client.addProperty("clientVersion", "7.20260101.00.00");
        client.addProperty("hl", languageCode != null && !languageCode.isEmpty() ? languageCode : "en");
        client.addProperty("gl", countryCode != null && !countryCode.isEmpty() ? countryCode : "US");
        String visitor = cachedVisitorData;
        if (visitor != null && !visitor.isEmpty()) {
            client.addProperty("visitorData", visitor);
        }
        JsonObject context = new JsonObject();
        context.add("client", client);
        JsonObject payload = new JsonObject();
        payload.add("context", context);
        return payload;
    }

    private JsonObject buildWebContextPayload(String languageCode, String countryCode) {
        return buildCleanWebContextPayload(languageCode, countryCode);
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
