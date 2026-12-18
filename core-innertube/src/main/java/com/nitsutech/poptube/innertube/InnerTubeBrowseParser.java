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

    private static String readString(JsonObject obj, String key) {
        if (obj != null && obj.has(key) && obj.get(key).isJsonPrimitive()) {
            return obj.get(key).getAsString();
        }
        return "";
    }
}
