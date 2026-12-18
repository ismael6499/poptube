package com.nitsutech.poptube.player;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.model.SponsorSegment;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Fetches community segment markers from SponsorBlock API for enabled categories.
 */
public class SponsorBlockClient {

    private static final String BASE_URL = "https://sponsor.ajay.app/api/skipSegments";

    private final OkHttpClient client;
    private final Gson gson = new Gson();

    public SponsorBlockClient() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .build();
    }

    public List<SponsorSegment> fetchSegments(String videoId, PlayerSettings settings) {
        List<SponsorSegment> out = new ArrayList<>();
        if (videoId == null || videoId.isEmpty() || settings == null || !settings.isAnySponsorCategoryEnabled()) {
            return out;
        }
        try {
            JsonArray cats = new JsonArray();
            for (String cat : PlayerSettings.SPONSOR_CATEGORIES) {
                if (settings.getSponsorAction(cat) != PlayerSettings.SponsorAction.OFF) {
                    cats.add(cat);
                }
            }
            String encodedCats = URLEncoder.encode(gson.toJson(cats), StandardCharsets.UTF_8.name());
            String url = BASE_URL + "?videoID=" + videoId + "&categories=" + encodedCats;
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", "PopTube-TV/1.0")
                    .build();
            try (Response res = client.newCall(req).execute()) {
                ResponseBody body = res.body();
                if (!res.isSuccessful() || body == null) {
                    return out;
                }
                return parseSegmentsJson(body.string());
            }
        } catch (Exception ignored) {
            return out;
        }
    }

    List<SponsorSegment> parseSegmentsJson(String json) {
        List<SponsorSegment> out = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return out;
        }
        try {
            JsonArray arr = gson.fromJson(json, JsonArray.class);
            if (arr == null) {
                return out;
            }
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject obj = el.getAsJsonObject();
                String cat = obj.has("category") ? obj.get("category").getAsString() : "";
                String uuid = obj.has("UUID") ? obj.get("UUID").getAsString() : "";
                if (obj.has("segment") && obj.get("segment").isJsonArray()) {
                    JsonArray seg = obj.getAsJsonArray("segment");
                    if (seg.size() >= 2) {
                        long startMs = Math.round(seg.get(0).getAsDouble() * 1000.0);
                        long endMs = Math.round(seg.get(1).getAsDouble() * 1000.0);
                        if (endMs > startMs && !cat.isEmpty()) {
                            out.add(new SponsorSegment(uuid, cat, startMs, endMs));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
