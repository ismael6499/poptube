package com.nitsutech.poptube.innertube;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.CategoryChip;
import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.ShelfSection;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Parses YouTube InnerTube {@code browse} and {@code search} JSON responses into UI-ready shelves and chips.
 */
public final class InnerTubeBrowseParser {

    private final Gson gson = new Gson();

    public HomeFeedResult parseBrowseResponse(String json) {
        HomeFeedResult result = new HomeFeedResult();
        if (json == null || json.isEmpty()) {
            return result;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return result;
        }

        List<CategoryChip> chips = new ArrayList<>();
        if (root.has("header")) {
            collectChips(root.get("header"), chips);
        }
        result.setChips(chips);

        JsonElement searchRoot = root.has("contents") ? root.get("contents") : root;
        List<ShelfSection> shelves = new ArrayList<>();
        collectShelves(searchRoot, shelves);

        // If the response is a flat grid without shelf titles (typical for Home richGridRenderer),
        // group the grid videos into clean TV-sized horizontal shelves or keep the main shelf.
        if (shelves.isEmpty()) {
            List<MediaItem> flatItems = new ArrayList<>();
            collectMediaItems(searchRoot, flatItems, new LinkedHashSet<>());
            if (!flatItems.isEmpty()) {
                shelves.add(new ShelfSection("", flatItems));
            }
        }
        result.setShelves(shelves);
        return result;
    }

    public List<MediaItem> parseSearchResponse(String json) {
        List<MediaItem> items = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return items;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return items;
        }
        JsonElement searchRoot = root.has("contents") ? root.get("contents") : root;
        collectMediaItems(searchRoot, items, new LinkedHashSet<>());
        return items;
    }

    public List<MediaItem> parsePlaylistSearchResponse(String json) {
        List<MediaItem> playlists = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return playlists;
        }
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            return playlists;
        }
        JsonElement searchRoot = root.has("contents") ? root.get("contents") : root;
        collectPlaylistItems(searchRoot, playlists, new LinkedHashSet<>());
        return playlists;
    }

    public List<String> parseSearchSuggestions(String json) {
        List<String> suggestions = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return suggestions;
        }
        try {
            JsonArray root = gson.fromJson(json, JsonArray.class);
            if (root != null && root.size() >= 2 && root.get(1).isJsonArray()) {
                JsonArray arr = root.get(1).getAsJsonArray();
                for (JsonElement el : arr) {
                    if (el.isJsonPrimitive()) {
                        suggestions.add(el.getAsString());
                    } else if (el.isJsonArray() && el.getAsJsonArray().size() > 0) {
                        suggestions.add(el.getAsJsonArray().get(0).getAsString());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return suggestions;
    }

    private void collectChips(JsonElement node, List<CategoryChip> out) {
        if (node == null || node.isJsonNull()) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("chipCloudChipRenderer")) {
                JsonObject chipObj = obj.getAsJsonObject("chipCloudChipRenderer");
                String title = readText(chipObj.get("text"));
                boolean selected = chipObj.has("isSelected") && chipObj.get("isSelected").getAsBoolean();
                String params = extractBrowseParams(chipObj.get("navigationEndpoint"));
                if (!title.isEmpty()) {
                    out.add(new CategoryChip(title, params, selected));
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectChips(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                collectChips(child, out);
            }
        }
    }

    private void collectShelves(JsonElement node, List<ShelfSection> out) {
        if (node == null || node.isJsonNull()) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("shelfRenderer")) {
                JsonObject shelf = obj.getAsJsonObject("shelfRenderer");
                String title = readText(shelf.get("title"));
                List<MediaItem> items = new ArrayList<>();
                collectMediaItems(shelf.get("content"), items, new LinkedHashSet<>());
                if (!items.isEmpty()) {
                    out.add(new ShelfSection(title, items));
                }
                return;
            }
            if (obj.has("richShelfRenderer")) {
                JsonObject shelf = obj.getAsJsonObject("richShelfRenderer");
                String title = readText(shelf.get("title"));
                List<MediaItem> items = new ArrayList<>();
                collectMediaItems(shelf.get("contents"), items, new LinkedHashSet<>());
                if (!items.isEmpty()) {
                    ShelfSection section = new ShelfSection(title, items);
                    out.add(section);
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectShelves(obj.get(key), out);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                collectShelves(child, out);
            }
        }
    }

    private void collectMediaItems(JsonElement node, List<MediaItem> out, Set<String> seenIds) {
        if (node == null || node.isJsonNull()) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("shortsLockupViewModel")) {
                addIfValid(parseShortsLockupViewModel(obj.getAsJsonObject("shortsLockupViewModel")), out, seenIds);
                return;
            }
            if (obj.has("reelItemRenderer")) {
                addIfValid(parseReelItemRenderer(obj.getAsJsonObject("reelItemRenderer")), out, seenIds);
                return;
            }
            if (obj.has("videoRenderer")) {
                addIfValid(parseVideoRenderer(obj.getAsJsonObject("videoRenderer")), out, seenIds);
                return;
            }
            if (obj.has("gridVideoRenderer")) {
                addIfValid(parseVideoRenderer(obj.getAsJsonObject("gridVideoRenderer")), out, seenIds);
                return;
            }
            if (obj.has("compactVideoRenderer")) {
                addIfValid(parseVideoRenderer(obj.getAsJsonObject("compactVideoRenderer")), out, seenIds);
                return;
            }
            if (obj.has("lockupViewModel")) {
                addIfValid(parseLockupViewModel(obj.getAsJsonObject("lockupViewModel")), out, seenIds);
                return;
            }
            if (obj.has("tileRenderer")) {
                addIfValid(parseTileRenderer(obj.getAsJsonObject("tileRenderer")), out, seenIds);
                return;
            }
            for (String key : obj.keySet()) {
                collectMediaItems(obj.get(key), out, seenIds);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                collectMediaItems(child, out, seenIds);
            }
        }
    }

    private void addIfValid(MediaItem item, List<MediaItem> out, Set<String> seenIds) {
        if (item == null || item.getVideoId() == null || item.getVideoId().isEmpty()) {
            return;
        }
        if (seenIds.add(item.getVideoId())) {
            out.add(item);
        }
    }

    private MediaItem parseVideoRenderer(JsonObject vr) {
        if (vr == null) {
            return null;
        }
        String videoId = readString(vr, "videoId");
        if (videoId.isEmpty()) {
            return null;
        }
        MediaItem item = new MediaItem();
        item.setVideoId(videoId);
        item.setTitle(readText(vr.get("title")));
        String channel = readText(vr.get("ownerText"));
        if (channel.isEmpty()) {
            channel = readText(vr.get("longBylineText"));
        }
        if (channel.isEmpty()) {
            channel = readText(vr.get("shortBylineText"));
        }
        item.setChannelName(channel);
        String channelId = extractBrowseId(vr.get("ownerText"));
        if (channelId.isEmpty()) {
            channelId = extractBrowseId(vr.get("longBylineText"));
        }
        if (channelId.isEmpty()) {
            channelId = extractBrowseId(vr.get("shortBylineText"));
        }
        if (!channelId.isEmpty()) {
            item.setChannelId(channelId);
        }
        String durationText = readText(vr.get("lengthText"));
        item.setDurationText(durationText);
        long durationSecs = parseClockDurationSeconds(durationText);
        item.setDurationSeconds(durationSecs);
        item.setViewCountText(readText(vr.get("shortViewCountText")));
        if (item.getViewCountText().isEmpty()) {
            item.setViewCountText(readText(vr.get("viewCountText")));
        }
        item.setPublishedTimeText(readText(vr.get("publishedTimeText")));
        item.setThumbnailUrl(pickBestThumbnail(vr.get("thumbnail"), videoId));
        item.setLive("LIVE".equalsIgnoreCase(durationText) || hasLiveBadge(vr));
        boolean shortEndpoint = hasShortsNavigationEndpoint(vr) || hasShortsOverlay(vr);
        item.setShortForm(shortEndpoint && !item.isLive() && (durationSecs <= 0 || durationSecs <= 180));
        return item;
    }

    private MediaItem parseTileRenderer(JsonObject tr) {
        if (tr == null) {
            return null;
        }
        String videoId = "";
        boolean isShortEndpoint = false;
        if (tr.has("onSelectCommand") && tr.get("onSelectCommand").isJsonObject()) {
            JsonObject cmd = tr.getAsJsonObject("onSelectCommand");
            if (cmd.has("watchEndpoint") && cmd.get("watchEndpoint").isJsonObject()) {
                videoId = readString(cmd.getAsJsonObject("watchEndpoint"), "videoId");
            } else if (cmd.has("reelWatchEndpoint") && cmd.get("reelWatchEndpoint").isJsonObject()) {
                videoId = readString(cmd.getAsJsonObject("reelWatchEndpoint"), "videoId");
                isShortEndpoint = true;
            }
        }
        if (videoId.isEmpty()) {
            videoId = readString(tr, "contentId");
        }
        if (videoId.isEmpty()) {
            return null;
        }

        MediaItem item = new MediaItem();
        item.setVideoId(videoId);

        if (tr.has("metadata") && tr.get("metadata").isJsonObject()) {
            JsonObject metaWrap = tr.getAsJsonObject("metadata");
            JsonObject meta = metaWrap.has("tileMetadataRenderer") && metaWrap.get("tileMetadataRenderer").isJsonObject()
                    ? metaWrap.getAsJsonObject("tileMetadataRenderer") : null;
            if (meta != null) {
                if (meta.has("title")) {
                    item.setTitle(readText(meta.get("title")));
                }
                if (meta.has("lines") && meta.get("lines").isJsonArray()) {
                    JsonArray lines = meta.getAsJsonArray("lines");
                    for (int i = 0; i < lines.size(); i++) {
                        if (!lines.get(i).isJsonObject()) {
                            continue;
                        }
                        JsonObject lineObj = lines.get(i).getAsJsonObject();
                        JsonObject lr = lineObj.has("lineRenderer") && lineObj.get("lineRenderer").isJsonObject()
                                ? lineObj.getAsJsonObject("lineRenderer") : null;
                        if (lr == null || !lr.has("items") || !lr.get("items").isJsonArray()) {
                            continue;
                        }
                        List<String> parts = new ArrayList<>();
                        for (JsonElement itemEl : lr.getAsJsonArray("items")) {
                            if (!itemEl.isJsonObject()) {
                                continue;
                            }
                            JsonObject li = itemEl.getAsJsonObject().has("lineItemRenderer")
                                    && itemEl.getAsJsonObject().get("lineItemRenderer").isJsonObject()
                                    ? itemEl.getAsJsonObject().getAsJsonObject("lineItemRenderer") : null;
                            if (li != null && li.has("text")) {
                                String txt = readText(li.get("text")).trim();
                                if (!txt.isEmpty() && !"·".equals(txt) && !"•".equals(txt)) {
                                    parts.add(txt);
                                }
                            }
                        }
                        if (parts.isEmpty()) {
                            continue;
                        }
                        if (i == 0 && (item.getChannelName() == null || item.getChannelName().isEmpty())) {
                            item.setChannelName(parts.get(0));
                            if (parts.size() > 1) {
                                item.setViewCountText(parts.get(1));
                            }
                            if (parts.size() > 2) {
                                item.setPublishedTimeText(parts.get(2));
                            }
                        } else if (item.getViewCountText() == null || item.getViewCountText().isEmpty()) {
                            item.setViewCountText(String.join(" · ", parts));
                        }
                    }
                }
            }
        }

        String durationText = "";
        if (tr.has("header") && tr.get("header").isJsonObject()) {
            JsonObject headerWrap = tr.getAsJsonObject("header");
            JsonObject header = headerWrap.has("tileHeaderRenderer") && headerWrap.get("tileHeaderRenderer").isJsonObject()
                    ? headerWrap.getAsJsonObject("tileHeaderRenderer") : null;
            if (header != null) {
                item.setThumbnailUrl(pickBestThumbnail(header.get("thumbnail"), videoId));
                if (header.has("thumbnailOverlays") && header.get("thumbnailOverlays").isJsonArray()) {
                    for (JsonElement ovEl : header.getAsJsonArray("thumbnailOverlays")) {
                        if (!ovEl.isJsonObject()) {
                            continue;
                        }
                        JsonObject ov = ovEl.getAsJsonObject();
                        if (ov.has("thumbnailOverlayTimeStatusRenderer")
                                && ov.get("thumbnailOverlayTimeStatusRenderer").isJsonObject()) {
                            JsonObject ts = ov.getAsJsonObject("thumbnailOverlayTimeStatusRenderer");
                            String style = readString(ts, "style");
                            if ("LIVE".equalsIgnoreCase(style)) {
                                item.setLive(true);
                            }
                            if (ts.has("text")) {
                                durationText = readText(ts.get("text"));
                            }
                        }
                    }
                }
            }
        }
        if (item.getThumbnailUrl() == null || item.getThumbnailUrl().isEmpty()) {
            item.setThumbnailUrl(pickBestThumbnail(null, videoId));
        }
        item.setDurationText(durationText);
        long durationSecs = parseClockDurationSeconds(durationText);
        item.setDurationSeconds(durationSecs);
        if ("LIVE".equalsIgnoreCase(durationText)) {
            item.setLive(true);
        }
        item.setShortForm(isShortEndpoint && !item.isLive() && (durationSecs <= 0 || durationSecs <= 180));
        return item;
    }

    private MediaItem parseShortsLockupViewModel(JsonObject vm) {
        if (vm == null) {
            return null;
        }
        String videoId = "";
        if (vm.has("onTap") && vm.getAsJsonObject("onTap").has("innertubeCommand")) {
            JsonObject cmd = vm.getAsJsonObject("onTap").getAsJsonObject("innertubeCommand");
            if (cmd.has("reelWatchEndpoint") && cmd.getAsJsonObject("reelWatchEndpoint").has("videoId")) {
                videoId = readString(cmd.getAsJsonObject("reelWatchEndpoint"), "videoId");
            }
        }
        if (videoId.isEmpty() && vm.has("inlinePlayerData")
                && vm.getAsJsonObject("inlinePlayerData").has("onVisible")) {
            JsonObject onVis = vm.getAsJsonObject("inlinePlayerData").getAsJsonObject("onVisible");
            if (onVis.has("innertubeCommand") && onVis.getAsJsonObject("innertubeCommand").has("watchEndpoint")) {
                videoId = readString(
                        onVis.getAsJsonObject("innertubeCommand").getAsJsonObject("watchEndpoint"), "videoId");
            }
        }
        if (videoId.isEmpty() && vm.has("entityId")) {
            String entity = readString(vm, "entityId");
            if (entity.startsWith("shorts-shelf-item-") && entity.length() >= "shorts-shelf-item-".length() + 11) {
                videoId = entity.substring("shorts-shelf-item-".length(), "shorts-shelf-item-".length() + 11);
            }
        }
        if (videoId.length() != 11) {
            return null;
        }

        MediaItem item = new MediaItem();
        item.setVideoId(videoId);
        item.setShortForm(true);

        if (vm.has("overlayMetadata") && vm.get("overlayMetadata").isJsonObject()) {
            JsonObject om = vm.getAsJsonObject("overlayMetadata");
            if (om.has("primaryText")) {
                item.setTitle(readText(om.get("primaryText")));
            }
            if (om.has("secondRow") && om.getAsJsonObject("secondRow").has("metadataParts")) {
                JsonArray parts = om.getAsJsonObject("secondRow").getAsJsonArray("metadataParts");
                if (parts != null && parts.size() > 0 && parts.get(0).isJsonObject()
                        && parts.get(0).getAsJsonObject().has("text")) {
                    item.setViewCountText(readText(parts.get(0).getAsJsonObject().get("text")));
                }
            }
        }
        if ((item.getTitle() == null || item.getTitle().isEmpty()) && vm.has("accessibilityText")) {
            String a11y = readString(vm, "accessibilityText");
            int commaIdx = a11y.lastIndexOf(", ");
            item.setTitle(commaIdx > 0 ? a11y.substring(0, commaIdx) : a11y);
        }

        String thumbUrl = "";
        if (vm.has("thumbnailViewModel") && vm.getAsJsonObject("thumbnailViewModel").has("thumbnailViewModel")) {
            JsonObject tvm = vm.getAsJsonObject("thumbnailViewModel").getAsJsonObject("thumbnailViewModel");
            if (tvm.has("image") && tvm.getAsJsonObject("image").has("sources")) {
                JsonArray sources = tvm.getAsJsonObject("image").getAsJsonArray("sources");
                if (sources != null && sources.size() > 0) {
                    JsonObject first = sources.get(0).getAsJsonObject();
                    thumbUrl = readString(first, "url");
                }
            }
        }
        if (thumbUrl.isEmpty()) {
            thumbUrl = "https://i.ytimg.com/vi/" + videoId + "/frame0.jpg";
        }
        item.setThumbnailUrl(thumbUrl.startsWith("//") ? "https:" + thumbUrl : thumbUrl);
        return item;
    }

    private MediaItem parseReelItemRenderer(JsonObject rir) {
        if (rir == null) {
            return null;
        }
        String videoId = readString(rir, "videoId");
        if (videoId.isEmpty()) {
            return null;
        }
        MediaItem item = new MediaItem();
        item.setVideoId(videoId);
        item.setShortForm(true);
        item.setTitle(readText(rir.get("headline")));
        item.setViewCountText(readText(rir.get("viewCountText")));
        item.setThumbnailUrl(pickBestThumbnail(rir.get("thumbnail"), videoId));
        return item;
    }

    private static boolean hasShortsNavigationEndpoint(JsonObject vr) {
        if (!vr.has("navigationEndpoint") || !vr.get("navigationEndpoint").isJsonObject()) {
            return false;
        }
        JsonObject nav = vr.getAsJsonObject("navigationEndpoint");
        if (nav.has("reelWatchEndpoint")) {
            return true;
        }
        if (nav.has("commandMetadata") && nav.get("commandMetadata").isJsonObject()) {
            JsonObject cmd = nav.getAsJsonObject("commandMetadata");
            if (cmd.has("webCommandMetadata") && cmd.get("webCommandMetadata").isJsonObject()) {
                String url = readString(cmd.getAsJsonObject("webCommandMetadata"), "url");
                return url.contains("/shorts/");
            }
        }
        return false;
    }

    private static boolean hasShortsOverlay(JsonObject vr) {
        if (!vr.has("thumbnailOverlays") || !vr.get("thumbnailOverlays").isJsonArray()) {
            return false;
        }
        for (JsonElement el : vr.getAsJsonArray("thumbnailOverlays")) {
            if (el.isJsonObject() && el.getAsJsonObject().has("thumbnailOverlayTimeStatusRenderer")) {
                JsonObject r = el.getAsJsonObject().getAsJsonObject("thumbnailOverlayTimeStatusRenderer");
                if ("SHORTS".equalsIgnoreCase(readString(r, "style"))) {
                    return true;
                }
            }
        }
        return false;
    }

    static long parseClockDurationSeconds(String durationText) {
        if (durationText == null || durationText.trim().isEmpty()) {
            return 0L;
        }
        String[] parts = durationText.trim().split(":");
        if (parts.length < 2 || parts.length > 3) {
            return 0L;
        }
        try {
            long total = 0L;
            for (String p : parts) {
                total = total * 60L + Long.parseLong(p.trim());
            }
            return total;
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private MediaItem parseLockupViewModel(JsonObject lm) {
        if (lm == null) {
            return null;
        }
        String videoId = readString(lm, "contentId");
        if (videoId.length() != 11) {
            return null;
        }
        MediaItem item = new MediaItem();
        item.setVideoId(videoId);
        String thumbUrl = "https://i.ytimg.com/vi/" + videoId + "/hq720.jpg";

        if (lm.has("contentImage") && lm.get("contentImage").isJsonObject()
                && lm.getAsJsonObject("contentImage").has("thumbnailViewModel")) {
            JsonObject tvm = lm.getAsJsonObject("contentImage").getAsJsonObject("thumbnailViewModel");
            if (tvm.has("image") && tvm.getAsJsonObject("image").has("sources")) {
                JsonArray sources = tvm.getAsJsonObject("image").getAsJsonArray("sources");
                if (sources != null && sources.size() > 0) {
                    String src = readString(sources.get(sources.size() - 1).getAsJsonObject(), "url");
                    if (!src.isEmpty()) {
                        thumbUrl = src.startsWith("//") ? "https:" + src : src;
                    }
                }
            }
            if (tvm.has("overlays") && tvm.get("overlays").isJsonArray()) {
                for (JsonElement ovEl : tvm.getAsJsonArray("overlays")) {
                    if (!ovEl.isJsonObject()) {
                        continue;
                    }
                    JsonObject ov = ovEl.getAsJsonObject();
                    if (ov.has("thumbnailBottomOverlayViewModel")
                            && ov.getAsJsonObject("thumbnailBottomOverlayViewModel").has("badges")) {
                        JsonArray badges = ov.getAsJsonObject("thumbnailBottomOverlayViewModel")
                                .getAsJsonArray("badges");
                        if (badges != null && badges.size() > 0 && badges.get(0).isJsonObject()
                                && badges.get(0).getAsJsonObject().has("thumbnailBadgeViewModel")) {
                            JsonObject badge = badges.get(0).getAsJsonObject()
                                    .getAsJsonObject("thumbnailBadgeViewModel");
                            String badgeText = readString(badge, "text");
                            if (!badgeText.isEmpty()) {
                                if ("LIVE".equalsIgnoreCase(badgeText)) {
                                    item.setLive(true);
                                } else {
                                    item.setDurationText(badgeText);
                                    item.setDurationSeconds(parseClockDurationSeconds(badgeText));
                                }
                                break;
                            }
                        }
                    }
                }
            }
        }
        item.setThumbnailUrl(thumbUrl);

        if (lm.has("metadata") && lm.getAsJsonObject("metadata").has("lockupMetadataViewModel")) {
            JsonObject meta = lm.getAsJsonObject("metadata").getAsJsonObject("lockupMetadataViewModel");
            if (meta.has("title") && meta.getAsJsonObject("title").has("content")) {
                item.setTitle(readString(meta.getAsJsonObject("title"), "content"));
            }
            if (meta.has("metadata") && meta.getAsJsonObject("metadata").has("contentMetadataViewModel")) {
                JsonObject cMeta = meta.getAsJsonObject("metadata").getAsJsonObject("contentMetadataViewModel");
                if (cMeta.has("metadataRows") && cMeta.get("metadataRows").isJsonArray()) {
                    JsonArray rows = cMeta.getAsJsonArray("metadataRows");
                    if (rows.size() > 0) {
                        item.setChannelName(extractMetadataRowText(rows.get(0)));
                    }
                    if (rows.size() > 1) {
                        item.setViewCountText(extractMetadataRowText(rows.get(1)));
                    }
                }
            }
        }
        return item;
    }

    private String extractMetadataRowText(JsonElement rowEl) {
        if (rowEl == null || !rowEl.isJsonObject()) {
            return "";
        }
        JsonObject row = rowEl.getAsJsonObject();
        if (!row.has("metadataParts") || !row.get("metadataParts").isJsonArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonElement part : row.getAsJsonArray("metadataParts")) {
            if (part.isJsonObject() && part.getAsJsonObject().has("text")) {
                JsonObject textObj = part.getAsJsonObject().getAsJsonObject("text");
                String content = readString(textObj, "content");
                if (!content.isEmpty()) {
                    if (sb.length() > 0) {
                        sb.append(" · ");
                    }
                    sb.append(content);
                }
            }
        }
        return sb.toString();
    }

    private static boolean hasLiveBadge(JsonObject vr) {
        if (!vr.has("badges") || !vr.get("badges").isJsonArray()) {
            return false;
        }
        for (JsonElement el : vr.getAsJsonArray("badges")) {
            if (el.isJsonObject() && el.toString().toUpperCase().contains("LIVE")) {
                return true;
            }
        }
        return false;
    }

    private static String extractBrowseParams(JsonElement endpointEl) {
        if (endpointEl == null || !endpointEl.isJsonObject()) {
            return "";
        }
        JsonObject endpoint = endpointEl.getAsJsonObject();
        if (endpoint.has("browseEndpoint")) {
            return readString(endpoint.getAsJsonObject("browseEndpoint"), "params");
        }
        return "";
    }

    private static String pickBestThumbnail(JsonElement thumbEl, String videoId) {
        if (thumbEl != null && thumbEl.isJsonObject()) {
            JsonObject thumbObj = thumbEl.getAsJsonObject();
            if (thumbObj.has("thumbnails") && thumbObj.get("thumbnails").isJsonArray()) {
                JsonArray arr = thumbObj.getAsJsonArray("thumbnails");
                if (arr.size() > 0) {
                    JsonObject last = arr.get(arr.size() - 1).getAsJsonObject();
                    String url = readString(last, "url");
                    if (!url.isEmpty()) {
                        return url.startsWith("//") ? "https:" + url : url;
                    }
                }
            }
        }
        return "https://i.ytimg.com/vi/" + videoId + "/hq720.jpg";
    }

    private static String readText(JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return "";
        }
        if (el.isJsonPrimitive()) {
            return el.getAsString();
        }
        if (!el.isJsonObject()) {
            return "";
        }
        JsonObject obj = el.getAsJsonObject();
        if (obj.has("simpleText")) {
            return obj.get("simpleText").getAsString();
        }
        if (obj.has("content")) {
            return obj.get("content").getAsString();
        }
        if (obj.has("runs") && obj.get("runs").isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement run : obj.getAsJsonArray("runs")) {
                if (run.isJsonObject() && run.getAsJsonObject().has("text")) {
                    sb.append(run.getAsJsonObject().get("text").getAsString());
                }
            }
            return sb.toString();
        }
        return "";
    }

    private void collectPlaylistItems(JsonElement node, List<MediaItem> out, Set<String> seenPlaylistIds) {
        if (node == null || node.isJsonNull() || out.size() >= 30) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("playlistRenderer") || obj.has("gridPlaylistRenderer")) {
                JsonObject pr = obj.has("playlistRenderer")
                        ? obj.getAsJsonObject("playlistRenderer")
                        : obj.getAsJsonObject("gridPlaylistRenderer");
                MediaItem pl = parsePlaylistRenderer(pr);
                if (pl != null && pl.getPlaylistId() != null && seenPlaylistIds.add(pl.getPlaylistId())) {
                    out.add(pl);
                }
                return;
            }
            if (obj.has("lockupViewModel")) {
                JsonObject lm = obj.getAsJsonObject("lockupViewModel");
                String ctype = readString(lm, "contentType");
                if ("LOCKUP_CONTENT_TYPE_PLAYLIST".equals(ctype) || "LOCKUP_CONTENT_TYPE_PODCAST".equals(ctype)) {
                    MediaItem pl = parseLockupPlaylistViewModel(lm);
                    if (pl != null && pl.getPlaylistId() != null && seenPlaylistIds.add(pl.getPlaylistId())) {
                        out.add(pl);
                    }
                    return;
                }
            }
            for (String key : obj.keySet()) {
                collectPlaylistItems(obj.get(key), out, seenPlaylistIds);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                collectPlaylistItems(child, out, seenPlaylistIds);
            }
        }
    }

    private MediaItem parsePlaylistRenderer(JsonObject pr) {
        if (pr == null) {
            return null;
        }
        String playlistId = readString(pr, "playlistId");
        if (playlistId.isEmpty()) {
            return null;
        }
        MediaItem item = new MediaItem();
        item.setCardKind(MediaItem.CardKind.PLAYLIST);
        item.setPlaylistId(playlistId);
        item.setTitle(readText(pr.get("title")));
        String ch = readText(pr.get("shortBylineText"));
        if (ch.isEmpty()) {
            ch = readText(pr.get("longBylineText"));
        }
        item.setChannelName(ch);
        String countText = readText(pr.get("videoCountText"));
        if (countText.isEmpty()) {
            String rawCount = readString(pr, "videoCount");
            if (!rawCount.isEmpty()) {
                countText = rawCount + " videos";
            }
        }
        item.setPlaylistCountText(countText);
        item.setViewCountText(countText);
        String thumb = "";
        if (pr.has("thumbnails") && pr.get("thumbnails").isJsonArray()) {
            JsonArray arr = pr.getAsJsonArray("thumbnails");
            if (arr.size() > 0) {
                thumb = pickBestThumbnail(arr.get(0), "");
            }
        }
        if (thumb.isEmpty() && pr.has("thumbnail")) {
            thumb = pickBestThumbnail(pr.get("thumbnail"), "");
        }
        item.setThumbnailUrl(thumb);
        return item;
    }

    private MediaItem parseLockupPlaylistViewModel(JsonObject lm) {
        if (lm == null) {
            return null;
        }
        String playlistId = readString(lm, "contentId");
        if (playlistId.isEmpty()) {
            return null;
        }
        MediaItem item = new MediaItem();
        item.setCardKind(MediaItem.CardKind.PLAYLIST);
        item.setPlaylistId(playlistId);
        String thumbUrl = "";
        String badgeCount = "";
        if (lm.has("contentImage") && lm.get("contentImage").isJsonObject()) {
            JsonObject ci = lm.getAsJsonObject("contentImage");
            JsonObject ctm = ci.has("collectionThumbnailViewModel")
                    ? ci.getAsJsonObject("collectionThumbnailViewModel") : null;
            JsonObject ptm = ctm != null && ctm.has("primaryThumbnail")
                    && ctm.getAsJsonObject("primaryThumbnail").has("thumbnailViewModel")
                    ? ctm.getAsJsonObject("primaryThumbnail").getAsJsonObject("thumbnailViewModel")
                    : (ci.has("thumbnailViewModel") ? ci.getAsJsonObject("thumbnailViewModel") : null);
            if (ptm != null) {
                if (ptm.has("image") && ptm.getAsJsonObject("image").has("sources")) {
                    JsonArray sources = ptm.getAsJsonObject("image").getAsJsonArray("sources");
                    if (sources != null && sources.size() > 0) {
                        thumbUrl = readString(sources.get(sources.size() - 1).getAsJsonObject(), "url");
                    }
                }
                if (ptm.has("overlays") && ptm.get("overlays").isJsonArray()) {
                    for (JsonElement ovEl : ptm.getAsJsonArray("overlays")) {
                        if (ovEl.isJsonObject() && ovEl.getAsJsonObject().has("thumbnailOverlayBadgeViewModel")) {
                            JsonObject ov = ovEl.getAsJsonObject().getAsJsonObject("thumbnailOverlayBadgeViewModel");
                            if (ov.has("thumbnailBadges") && ov.get("thumbnailBadges").isJsonArray()) {
                                JsonArray bs = ov.getAsJsonArray("thumbnailBadges");
                                if (bs.size() > 0 && bs.get(0).isJsonObject()
                                        && bs.get(0).getAsJsonObject().has("thumbnailBadgeViewModel")) {
                                    badgeCount = readString(
                                            bs.get(0).getAsJsonObject().getAsJsonObject("thumbnailBadgeViewModel"), "text");
                                }
                            }
                        }
                    }
                }
            }
        }
        if (thumbUrl.startsWith("//")) {
            thumbUrl = "https:" + thumbUrl;
        }
        item.setThumbnailUrl(thumbUrl);
        if (lm.has("metadata") && lm.getAsJsonObject("metadata").has("lockupMetadataViewModel")) {
            JsonObject meta = lm.getAsJsonObject("metadata").getAsJsonObject("lockupMetadataViewModel");
            if (meta.has("title") && meta.getAsJsonObject("title").has("content")) {
                item.setTitle(readString(meta.getAsJsonObject("title"), "content"));
            }
            if (meta.has("metadata") && meta.getAsJsonObject("metadata").has("contentMetadataViewModel")) {
                JsonObject cMeta = meta.getAsJsonObject("metadata").getAsJsonObject("contentMetadataViewModel");
                if (cMeta.has("metadataRows") && cMeta.get("metadataRows").isJsonArray()) {
                    JsonArray rows = cMeta.getAsJsonArray("metadataRows");
                    if (rows.size() > 0) {
                        item.setChannelName(extractMetadataRowText(rows.get(0)));
                    }
                    if (rows.size() > 1) {
                        String rowText = extractMetadataRowText(rows.get(1));
                        if (!rowText.isEmpty()) {
                            item.setViewCountText(rowText);
                        }
                    }
                }
            }
        }
        item.setPlaylistCountText(badgeCount);
        if ((item.getViewCountText() == null || item.getViewCountText().isEmpty()) && !badgeCount.isEmpty()) {
            item.setViewCountText(badgeCount);
        }
        return item;
    }

    private static String extractBrowseId(JsonElement textEl) {
        if (textEl == null || !textEl.isJsonObject()) {
            return "";
        }
        JsonObject obj = textEl.getAsJsonObject();
        if (obj.has("runs") && obj.get("runs").isJsonArray()) {
            for (JsonElement run : obj.getAsJsonArray("runs")) {
                if (!run.isJsonObject()) {
                    continue;
                }
                JsonObject rObj = run.getAsJsonObject();
                if (rObj.has("navigationEndpoint") && rObj.get("navigationEndpoint").isJsonObject()) {
                    JsonObject nav = rObj.getAsJsonObject("navigationEndpoint");
                    if (nav.has("browseEndpoint") && nav.get("browseEndpoint").isJsonObject()) {
                        String id = readString(nav.getAsJsonObject("browseEndpoint"), "browseId");
                        if (id.startsWith("UC")) {
                            return id;
                        }
                    }
                }
            }
        }
        return "";
    }

    private static String readString(JsonObject obj, String key) {
        if (obj != null && obj.has(key) && obj.get(key).isJsonPrimitive()) {
            return obj.get(key).getAsString();
        }
        return "";
    }
}
