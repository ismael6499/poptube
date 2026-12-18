package com.nitsutech.poptube.player;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.VoteStats;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Fetches community like/dislike engagement counts from Return YouTube Dislike API.
 */
public class ReturnYouTubeDislikeClient {

    private static final String BASE_URL = "https://returnyoutubedislikeapi.com/votes?videoId=";

    private final OkHttpClient client;
    private final Gson gson = new Gson();

    public ReturnYouTubeDislikeClient() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .build();
    }

    @Nullable
    public VoteStats fetchVoteStats(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return null;
        }
        try {
            Request req = new Request.Builder()
                    .url(BASE_URL + videoId)
                    .header("User-Agent", "PopTube-TV/1.0")
                    .build();
            try (Response res = client.newCall(req).execute()) {
                ResponseBody body = res.body();
                if (!res.isSuccessful() || body == null) {
                    return null;
                }
                return parseVoteStatsJson(body.string());
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    VoteStats parseVoteStatsJson(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            JsonObject obj = gson.fromJson(json, JsonObject.class);
            if (obj == null) {
                return null;
            }
            long likes = obj.has("likes") ? obj.get("likes").getAsLong() : 0L;
            long dislikes = obj.has("dislikes") ? obj.get("dislikes").getAsLong() : 0L;
            double rating = obj.has("rating") ? obj.get("rating").getAsDouble() : 0.0;
            return new VoteStats(likes, dislikes, rating);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String formatCompactCount(long value) {
        if (value >= 1_000_000L) {
            return String.format(Locale.US, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 1_000L) {
            return String.format(Locale.US, "%.1fK", value / 1_000.0);
        }
        return String.valueOf(Math.max(0L, value));
    }
}
