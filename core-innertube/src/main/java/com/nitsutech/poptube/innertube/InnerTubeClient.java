package com.nitsutech.poptube.innertube;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.CategoryChip;
import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.ShelfSection;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
 * Lightweight YouTube InnerTube client for Home feeds, category chips, Music preview, and search autocomplete.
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
    private static final String SUGGEST_URL = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=";
    private static final String LIVE_HUB_BROWSE_ID = "UC4R8DWoMoI7CAwX8_LjQHig";
    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final ExecutorService PARALLEL_POOL = Executors.newFixedThreadPool(4);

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
        String activeChip = chipParams == null ? CHIP_ALL : chipParams;

        if (!activeChip.isEmpty() && isSyntheticChip(activeChip)) {
            return buildCategoryHomeFeed(activeChip, languageCode, countryCode);
        }

        // Unauthenticated FEwhat_to_watch returns an empty welcome notice; fetch multi-shelf Home in parallel.
        return buildDefaultUnauthenticatedHome(defaultHomeChips(activeChip), languageCode, countryCode);
    }

    public HomeFeedResult fetchLiveHubFeed(String languageCode, String countryCode) throws IOException {
        JsonObject payload = buildWebContextPayload(languageCode, countryCode);
        payload.addProperty("browseId", LIVE_HUB_BROWSE_ID);
        String responseJson = postJson(BROWSE_URL, gson.toJson(payload));
        HomeFeedResult result = parser.parseBrowseResponse(responseJson);
        if (result.getShelves().size() == 1 && result.getShelves().get(0).getItems().size() > 10) {
            List<MediaItem> liveItems = result.getShelves().get(0).getItems();
            List<ShelfSection> shelves = new ArrayList<>();
            shelves.add(new ShelfSection("Live Now", liveItems.subList(0, Math.min(12, liveItems.size()))));
            if (liveItems.size() > 12) {
                shelves.add(new ShelfSection("More Live Streams", liveItems.subList(12, Math.min(24, liveItems.size()))));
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

    public List<MediaItem> search(String query, String languageCode, String countryCode) throws IOException {
        JsonObject payload = buildWebContextPayload(languageCode, countryCode);
        payload.addProperty("query", query);
        String responseJson = postJson(SEARCH_URL, gson.toJson(payload));
        return parser.parseSearchResponse(responseJson);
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
            String countryCode
    ) {
        HomeFeedResult out = new HomeFeedResult();
        out.setChips(chips);
        String regionLabel = countryCode != null && !countryCode.isEmpty() ? countryCode : "US";

        CompletableFuture<ShelfSection> fPopular = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search("trending videos " + regionLabel, languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Recommended", items);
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
                List<MediaItem> items = search("official music video", languageCode, countryCode);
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

        List<ShelfSection> shelves = new ArrayList<>();
        for (CompletableFuture<ShelfSection> f : Arrays.asList(fPopular, fLive, fMusic, fGaming)) {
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
                return buildDefaultUnauthenticatedHome(result.getChips(), languageCode, countryCode);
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

        List<ShelfSection> shelves = new ArrayList<>();
        ShelfSection s1 = fPrimary.join();
        ShelfSection s2 = fSecondary.join();
        if (s1 != null) {
            shelves.add(s1);
        }
        if (s2 != null) {
            shelves.add(s2);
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

    private String postJson(String url, String jsonBody) throws IOException {
        RequestBody body = RequestBody.create(jsonBody, JSON_MEDIA_TYPE);
        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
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
        int chunkSize = 8;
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
