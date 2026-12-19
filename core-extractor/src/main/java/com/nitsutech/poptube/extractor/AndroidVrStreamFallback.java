package com.nitsutech.poptube.extractor;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.PlaybackInfo;
import com.nitsutech.poptube.model.StreamVariant;
import com.nitsutech.poptube.model.SubtitleTrack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Direct InnerTube multi-client fallback extractor ({@code ANDROID_VR -> IOS -> TVHTML5_SIMPLY_EMBEDDED_PLAYER})
 * used when primary extraction fails or ExoPlayer hits HTTP 403 / source errors.
 */
final class AndroidVrStreamFallback {

    private static final String PLAYER_URL = "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false";
    private static final String NEXT_URL = "https://youtubei.googleapis.com/youtubei/v1/next?prettyPrint=false";
    private static final String VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    private static final String IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
    private static final String TV_EMBED_USER_AGENT =
            "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 TV Safari/537.36";
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");

    private enum FallbackProfile {
        ANDROID_VR,
        IOS,
        TV_EMBEDDED
    }

    private final Gson gson = new Gson();
    private volatile String cachedVisitorData = "";

    PlaybackInfo fetchPlaybackInfo(String videoId) throws IOException {
        OkHttpClient client = PopTubeDownloader.getInstance().getHttpClient();
        ensureVisitorData(client);
        IOException lastError = null;
        for (FallbackProfile profile : FallbackProfile.values()) {
            try {
                PlaybackInfo candidate = fetchWithProfile(client, videoId, profile);
                if (hasPlayableStreams(candidate)) {
                    return candidate;
                }
                lastError = new IOException(profile.name() + " returned no playable streams");
            } catch (IOException e) {
                lastError = e;
            }
        }
        throw lastError != null ? lastError : new IOException("All InnerTube fallback clients failed");
    }

    private PlaybackInfo fetchWithProfile(
            OkHttpClient client,
            String videoId,
            FallbackProfile profile
    ) throws IOException {
        JsonObject playerPayload = buildProfilePayload(videoId, profile);
        playerPayload.addProperty("contentCheckOk", true);
        playerPayload.addProperty("racyCheckOk", true);

        String ua = userAgentForProfile(profile);
        String playerJson = postJson(client, PLAYER_URL, gson.toJson(playerPayload), ua);
        JsonObject root = gson.fromJson(playerJson, JsonObject.class);
        if (root == null) {
            throw new IOException(profile.name() + " returned empty response");
        }
        if (!root.has("streamingData")) {
            String reason = extractPlayabilityReason(root);
            throw new IOException(profile.name() + " did not return streamingData"
                    + (reason.isEmpty() ? "" : " (" + reason + ")"));
        }

        PlaybackInfo info = new PlaybackInfo();
        info.setVideoId(videoId);

        if (root.has("videoDetails") && root.get("videoDetails").isJsonObject()) {
            JsonObject vd = root.getAsJsonObject("videoDetails");
            info.setTitle(readString(vd, "title"));
            info.setChannelName(readString(vd, "author"));
            info.setChannelId(readString(vd, "channelId"));
            info.setDescription(readString(vd, "shortDescription"));
            info.setDurationSeconds(parseLong(readString(vd, "lengthSeconds")));
            info.setViewCount(parseLong(readString(vd, "viewCount")));
            info.setLive(vd.has("isLive") && vd.get("isLive").getAsBoolean());
            info.setThumbnailUrl("https://i.ytimg.com/vi/" + videoId + "/hq720.jpg");
            String author = readString(vd, "author");
            if (author.endsWith(" - Topic")) {
                info.setMusicContent(true);
            }
        }
        if (root.has("microformat") && root.get("microformat").isJsonObject()) {
            JsonObject mf = root.getAsJsonObject("microformat");
            if (mf.has("playerMicroformatRenderer") && mf.get("playerMicroformatRenderer").isJsonObject()) {
                String cat = readString(mf.getAsJsonObject("playerMicroformatRenderer"), "category");
                if ("Music".equalsIgnoreCase(cat)) {
                    info.setMusicContent(true);
                }
            }
        }

        JsonObject sd = root.getAsJsonObject("streamingData");
        if (sd.has("hlsManifestUrl")) {
            info.setHlsUrl(readString(sd, "hlsManifestUrl"));
        }

        List<StreamVariant> muxed = new ArrayList<>();
        List<StreamVariant> videoOnly = new ArrayList<>();
        List<StreamVariant> audioOnly = new ArrayList<>();

        if (sd.has("formats") && sd.get("formats").isJsonArray()) {
            parseFormats(sd.getAsJsonArray("formats"), true, muxed, videoOnly, audioOnly);
        }
        if (sd.has("adaptiveFormats") && sd.get("adaptiveFormats").isJsonArray()) {
            parseFormats(sd.getAsJsonArray("adaptiveFormats"), false, muxed, videoOnly, audioOnly);
        }

        info.setMuxedStreams(muxed);
        info.setVideoOnlyStreams(videoOnly);
        info.setAudioStreams(audioOnly);
        info.setSubtitles(parseCaptions(root));
        info.setRelatedItems(fetchRelatedItems(client, videoId));
        return info;
    }

    private List<MediaItem> fetchRelatedItems(OkHttpClient client, String videoId) {
        List<MediaItem> related = new ArrayList<>();
        try {
            String nextJson = postJson(client, NEXT_URL, gson.toJson(buildWebNextPayload(videoId)), VR_USER_AGENT);
            JsonObject root = gson.fromJson(nextJson, JsonObject.class);
            if (root != null) {
                collectCompactVideos(root, related, new LinkedHashSet<>());
            }
        } catch (Exception ignored) {
        }
        return related;
    }

    private void parseFormats(
            JsonArray arr,
            boolean isMuxedGroup,
            List<StreamVariant> muxed,
            List<StreamVariant> videoOnly,
            List<StreamVariant> audioOnly
    ) {
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject f = el.getAsJsonObject();
            String url = readString(f, "url");
            if (url.isEmpty() || !url.startsWith("http")) {
                continue;
            }
            String mimeRaw = readString(f, "mimeType");
            String mime = mimeRaw.contains(";") ? mimeRaw.substring(0, mimeRaw.indexOf(';')).trim() : mimeRaw;
            String codec = extractCodec(mimeRaw);

            StreamVariant sv = new StreamVariant();
            sv.setUrl(url);
            sv.setMimeType(mime);
            sv.setCodec(codec);
            sv.setItag(f.has("itag") ? f.get("itag").getAsInt() : 0);
            sv.setBitrate(f.has("bitrate") ? f.get("bitrate").getAsInt() : 0);

            if (mime.startsWith("audio/")) {
                sv.setAudioOnly(true);
                if (f.has("audioTrack") && f.get("audioTrack").isJsonObject()) {
                    JsonObject track = f.getAsJsonObject("audioTrack");
                    String disp = readString(track, "displayName");
                    String id = readString(track, "id");
                    boolean isDef = track.has("audioIsDefault") && track.get("audioIsDefault").getAsBoolean();
                    sv.setLanguage(disp);
                    sv.setAudioTrackId(id);
                    sv.setAudioDefault(isDef);
                    if (!id.isEmpty()) {
                        int dot = id.indexOf('.');
                        String rawCode = dot > 0 ? id.substring(0, dot) : id;
                        int dash = rawCode.indexOf('-');
                        sv.setLanguageCode(dash > 0 ? rawCode.substring(0, dash) : rawCode);
                    }
                    String dispLower = disp.toLowerCase();
                    boolean orig = dispLower.contains("original") || id.endsWith(".4") || isDef;
                    sv.setAudioOriginal(orig);
                } else {
                    sv.setAudioOriginal(true);
                }
                audioOnly.add(sv);
            } else if (mime.startsWith("video/")) {
                int height = f.has("height") ? f.get("height").getAsInt() : 0;
                int fps = f.has("fps") ? f.get("fps").getAsInt() : 30;
                sv.setHeight(height);
                sv.setFps(fps);
                sv.setResolution(readString(f, "qualityLabel").isEmpty() ? height + "p" : readString(f, "qualityLabel"));
                sv.setMuxed(isMuxedGroup);
                sv.setVideoOnly(!isMuxedGroup);
                if (isMuxedGroup) {
                    muxed.add(sv);
                } else {
                    videoOnly.add(sv);
                }
            }
        }
    }

    private List<SubtitleTrack> parseCaptions(JsonObject root) {
        List<SubtitleTrack> out = new ArrayList<>();
        try {
            JsonArray tracks = root.getAsJsonObject("captions")
                    .getAsJsonObject("playerCaptionsTracklistRenderer")
                    .getAsJsonArray("captionTracks");
            for (JsonElement el : tracks) {
                JsonObject t = el.getAsJsonObject();
                String baseUrl = readString(t, "baseUrl");
                if (baseUrl.isEmpty()) {
                    continue;
                }
                String vttUrl = baseUrl.contains("fmt=") ? baseUrl : baseUrl + "&fmt=vtt";
                String lang = readString(t, "languageCode");
                String name = "";
                if (t.has("name") && t.getAsJsonObject("name").has("simpleText")) {
                    name = t.getAsJsonObject("name").get("simpleText").getAsString();
                }
                boolean auto = "asr".equals(readString(t, "kind"));
                out.add(new SubtitleTrack(vttUrl, lang, name.isEmpty() ? lang : name, "text/vtt", auto));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void collectCompactVideos(JsonElement node, List<MediaItem> out, Set<String> seen) {
        if (node == null || node.isJsonNull() || out.size() >= 15) {
            return;
        }
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("compactVideoRenderer")) {
                JsonObject cvr = obj.getAsJsonObject("compactVideoRenderer");
                String vid = readString(cvr, "videoId");
                if (!vid.isEmpty() && seen.add(vid)) {
                    MediaItem item = new MediaItem();
                    item.setVideoId(vid);
                    item.setTitle(readRunsText(cvr.get("title")));
                    item.setChannelName(readRunsText(cvr.get("shortBylineText")));
                    item.setDurationText(readRunsText(cvr.get("lengthText")));
                    item.setViewCountText(readRunsText(cvr.get("shortViewCountText")));
                    item.setThumbnailUrl("https://i.ytimg.com/vi/" + vid + "/hq720.jpg");
                    out.add(item);
                }
                return;
            }
            for (String key : obj.keySet()) {
                collectCompactVideos(obj.get(key), out, seen);
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectCompactVideos(el, out, seen);
            }
        }
    }

    private void ensureVisitorData(OkHttpClient client) {
        if (!cachedVisitorData.isEmpty()) {
            return;
        }
        try {
            JsonObject c = new JsonObject();
            c.addProperty("clientName", "ANDROID_VR");
            c.addProperty("clientVersion", "1.60.19");
            c.addProperty("hl", "en");
            c.addProperty("gl", "US");
            JsonObject ctx = new JsonObject();
            ctx.add("client", c);
            JsonObject body = new JsonObject();
            body.add("context", ctx);
            String res = postJson(client, "https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false",
                    gson.toJson(body), VR_USER_AGENT);
            JsonObject root = gson.fromJson(res, JsonObject.class);
            if (root != null && root.has("responseContext") && root.get("responseContext").isJsonObject()) {
                String vd = readString(root.getAsJsonObject("responseContext"), "visitorData");
                if (!vd.isEmpty()) {
                    cachedVisitorData = vd;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private String postJson(OkHttpClient client, String url, String bodyJson, String userAgent) throws IOException {
        Request.Builder builder = new Request.Builder()
                .url(url)
                .post(RequestBody.create(bodyJson, JSON_TYPE))
                .header("Content-Type", "application/json")
                .header("User-Agent", userAgent);
        if (!cachedVisitorData.isEmpty()) {
            builder.header("X-Goog-Visitor-Id", cachedVisitorData);
        }
        Request request = builder.build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new IOException("HTTP " + response.code());
            }
            return body.string();
        }
    }

    private static boolean hasPlayableStreams(PlaybackInfo info) {
        return info != null && (!info.getVideoOnlyStreams().isEmpty()
                || !info.getMuxedStreams().isEmpty()
                || (info.getHlsUrl() != null && !info.getHlsUrl().isEmpty()));
    }

    private static String extractPlayabilityReason(JsonObject root) {
        if (root == null || !root.has("playabilityStatus") || !root.get("playabilityStatus").isJsonObject()) {
            return "";
        }
        JsonObject ps = root.getAsJsonObject("playabilityStatus");
        String status = readString(ps, "status");
        String reason = readString(ps, "reason");
        if (!reason.isEmpty()) {
            return status.isEmpty() ? reason : status + ": " + reason;
        }
        return status;
    }

    private static String userAgentForProfile(FallbackProfile profile) {
        switch (profile) {
            case IOS:
                return IOS_USER_AGENT;
            case TV_EMBEDDED:
                return TV_EMBED_USER_AGENT;
            case ANDROID_VR:
            default:
                return VR_USER_AGENT;
        }
    }

    private JsonObject buildProfilePayload(String videoId, FallbackProfile profile) {
        JsonObject client = new JsonObject();
        switch (profile) {
            case IOS:
                client.addProperty("clientName", "IOS");
                client.addProperty("clientVersion", "20.10.4");
                client.addProperty("deviceMake", "Apple");
                client.addProperty("deviceModel", "iPhone16,2");
                client.addProperty("osName", "iPhone");
                client.addProperty("osVersion", "18.3.2.22D82");
                break;
            case TV_EMBEDDED:
                client.addProperty("clientName", "TVHTML5_SIMPLY_EMBEDDED_PLAYER");
                client.addProperty("clientVersion", "2.0");
                break;
            case ANDROID_VR:
            default:
                client.addProperty("clientName", "ANDROID_VR");
                client.addProperty("clientVersion", "1.60.19");
                client.addProperty("deviceMake", "Oculus");
                client.addProperty("deviceModel", "Quest 3");
                client.addProperty("osName", "Android");
                client.addProperty("osVersion", "12L");
                client.addProperty("androidSdkVersion", 32);
                break;
        }
        client.addProperty("hl", "en");
        client.addProperty("gl", "US");
        if (!cachedVisitorData.isEmpty()) {
            client.addProperty("visitorData", cachedVisitorData);
        }

        JsonObject context = new JsonObject();
        context.add("client", client);
        if (profile == FallbackProfile.TV_EMBEDDED) {
            JsonObject thirdParty = new JsonObject();
            thirdParty.addProperty("embedUrl", "https://www.youtube.com/watch?v=" + videoId);
            context.add("thirdParty", thirdParty);
        }

        JsonObject payload = new JsonObject();
        payload.add("context", context);
        payload.addProperty("videoId", videoId);
        return payload;
    }

    private JsonObject buildWebNextPayload(String videoId) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "WEB");
        client.addProperty("clientVersion", "2.20260101.00.00");
        client.addProperty("hl", "en");
        client.addProperty("gl", "US");
        if (!cachedVisitorData.isEmpty()) {
            client.addProperty("visitorData", cachedVisitorData);
        }

        JsonObject context = new JsonObject();
        context.add("client", client);

        JsonObject payload = new JsonObject();
        payload.add("context", context);
        payload.addProperty("videoId", videoId);
        return payload;
    }

    private static String extractCodec(String mimeRaw) {
        int idx = mimeRaw.indexOf("codecs=\"");
        if (idx < 0) {
            return "";
        }
        int start = idx + 8;
        int end = mimeRaw.indexOf('"', start);
        String raw = end > start ? mimeRaw.substring(start, end) : mimeRaw.substring(start);
        String lower = raw.toLowerCase();
        if (lower.startsWith("av01")) {
            return "av1";
        }
        if (lower.startsWith("vp9") || lower.startsWith("vp09")) {
            return "vp9";
        }
        if (lower.startsWith("avc1")) {
            return "h264";
        }
        if (lower.startsWith("mp4a")) {
            return "aac";
        }
        if (lower.contains("opus")) {
            return "opus";
        }
        return raw;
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
            for (JsonElement r : obj.getAsJsonArray("runs")) {
                if (r.isJsonObject() && r.getAsJsonObject().has("text")) {
                    sb.append(r.getAsJsonObject().get("text").getAsString());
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

    private static long parseLong(String val) {
        try {
            return Long.parseLong(val);
        } catch (Exception ignored) {
            return 0L;
        }
    }
}
