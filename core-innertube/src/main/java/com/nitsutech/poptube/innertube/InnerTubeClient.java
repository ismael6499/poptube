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
    private static final ExecutorService PARALLEL_POOL = Executors.newFixedThreadPool(8);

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
        String activeChip = chipParams == null ? CHIP_ALL : chipParams;

        if (accessToken != null && !accessToken.isEmpty() && !isSyntheticChip(activeChip) && refreshSeed == 0) {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("browseId", "FEwhat_to_watch");
            if (!activeChip.isEmpty()) {
                payload.addProperty("params", activeChip);
            }
            String json = postJson(BROWSE_URL, gson.toJson(payload), accessToken);
            HomeFeedResult authResult = parser.parseBrowseResponse(json);
            if (!authResult.getShelves().isEmpty()) {
                if (authResult.getChips().isEmpty()) {
                    authResult.setChips(defaultHomeChips(activeChip));
                }
                if (authResult.getShelves().size() == 1 && authResult.getShelves().get(0).getItems().size() > 20) {
                    authResult.setShelves(splitIntoTvShelves(authResult.getShelves().get(0).getItems()));
                }
                return authResult;
            }
        }

        if (!activeChip.isEmpty() && isSyntheticChip(activeChip)) {
            return buildCategoryHomeFeed(activeChip, languageCode, countryCode);
        }

        return buildDefaultUnauthenticatedHome(
                defaultHomeChips(activeChip), languageCode, countryCode, hideShorts, refreshSeed);
    }

    public HomeFeedResult fetchShortsFeed(String languageCode, String countryCode, int refreshSeed) {
        HomeFeedResult res = new HomeFeedResult();
        String[] queriesA = {"#shorts trending", "#shorts funny viral", "#shorts music dance"};
        String[] queriesB = {"#shorts gaming", "#shorts tech gadgets", "#shorts sports skills"};
        String q1 = queriesA[Math.abs(refreshSeed) % queriesA.length];
        String q2 = queriesB[Math.abs(refreshSeed) % queriesB.length];
        CompletableFuture<ShelfSection> f1 = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search(q1, languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Shorts \u00B7 Trending", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);
        CompletableFuture<ShelfSection> f2 = CompletableFuture.supplyAsync(() -> {
            try {
                List<MediaItem> items = search(q2, languageCode, countryCode);
                return items.isEmpty() ? null : new ShelfSection("Shorts \u00B7 Highlights", items);
            } catch (Exception e) {
                return null;
            }
        }, PARALLEL_POOL);
        List<ShelfSection> shelves = new ArrayList<>();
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
            ShelfSection watchLater = fetchBrowseShelf(accessToken, "VLWL", "Watch Later", languageCode, countryCode);
            if (watchLater != null && !watchLater.getItems().isEmpty()) {
                shelves.add(watchLater);
            }
            ShelfSection liked = fetchBrowseShelf(accessToken, "VLLL", "Liked Videos", languageCode, countryCode);
            if (liked != null && !liked.getItems().isEmpty()) {
                shelves.add(liked);
            }
        }
        String[] playlistQueries = {"top music playlist mix", "best coding documentary series"};
        String pq = playlistQueries[Math.abs(refreshSeed) % playlistQueries.length];
        try {
            List<MediaItem> featured = search(pq, languageCode, countryCode);
            if (!featured.isEmpty()) {
                shelves.add(new ShelfSection("Featured Playlists & Mixes", featured));
            }
        } catch (Exception ignored) {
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
        JsonObject payload = buildWebContextPayload(languageCode, countryCode);
        payload.addProperty("browseId", "FEsubscriptions");
        String json = postJson(BROWSE_URL, gson.toJson(payload), accessToken);
        result = parser.parseBrowseResponse(json);
        if (result.getShelves().size() == 1 && result.getShelves().get(0).getItems().size() > 10) {
            result.setShelves(splitIntoTvShelves(result.getShelves().get(0).getItems()));
        }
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
        CompletableFuture<ShelfSection> fHistory = CompletableFuture.supplyAsync(
                () -> fetchBrowseShelf(accessToken, "FEhistory", "Watch History", languageCode, countryCode),
                PARALLEL_POOL);
        CompletableFuture<ShelfSection> fLiked = CompletableFuture.supplyAsync(
                () -> fetchBrowseShelf(accessToken, "VLLL", "Liked Videos", languageCode, countryCode),
                PARALLEL_POOL);
        CompletableFuture<ShelfSection> fWatchLater = CompletableFuture.supplyAsync(
                () -> fetchBrowseShelf(accessToken, "VLWL", "Watch Later", languageCode, countryCode),
                PARALLEL_POOL);

        List<ShelfSection> shelves = new ArrayList<>();
        for (CompletableFuture<ShelfSection> f : Arrays.asList(fHistory, fLiked, fWatchLater)) {
            ShelfSection s = f.join();
            if (s != null && !s.getItems().isEmpty()) {
                shelves.add(s);
            }
        }
        result.setShelves(shelves);
        return result;
    }

    private ShelfSection fetchBrowseShelf(
            String accessToken,
            String browseId,
            String title,
            String languageCode,
            String countryCode
    ) {
        try {
            JsonObject payload = buildWebContextPayload(languageCode, countryCode);
            payload.addProperty("browseId", browseId);
            String json = postJson(BROWSE_URL, gson.toJson(payload), accessToken);
            HomeFeedResult parsed = parser.parseBrowseResponse(json);
            List<MediaItem> merged = new ArrayList<>();
            for (ShelfSection s : parsed.getShelves()) {
                merged.addAll(s.getItems());
            }
            return merged.isEmpty() ? null : new ShelfSection(title, merged);
        } catch (Exception e) {
            return null;
        }
    }

    public List<PlaylistSummary> fetchUserPlaylists(String accessToken) {
        List<PlaylistSummary> out = new ArrayList<>();
        if (accessToken == null || accessToken.isEmpty()) {
            return out;
        }
        Request request = new Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/playlists?part=snippet,contentDetails&mine=true&maxResults=25")
                .header("Authorization", "Bearer " + accessToken)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return out;
            }
            JsonObject root = gson.fromJson(body.string(), JsonObject.class);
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
                        List<MediaItem> items = search(sq, languageCode, countryCode);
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
