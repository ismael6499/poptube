package com.nitsutech.poptube.storage;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nitsutech.poptube.model.MediaItem;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores local watch history and search queries until cloud account sync is connected in Milestone 2.
 */
public class HistoryRepository {

    private static final String PREFS_NAME = "poptube_history";
    private static final String KEY_WATCH_HISTORY = "watch_history";
    private static final String KEY_SEARCH_HISTORY = "search_history";
    private static final String KEY_WATCH_PROGRESS = "watch_progress_map";
    private static final int MAX_WATCH_HISTORY = 100;
    private static final int MAX_SEARCH_HISTORY = 25;
    private static final int MAX_PROGRESS_ENTRIES = 500;

    public static final class WatchProgress {
        public long positionMs;
        public long durationMs;
        public boolean completed;
        public long updatedAtMs;

        public WatchProgress() {
        }

        public WatchProgress(long positionMs, long durationMs, boolean completed, long updatedAtMs) {
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.completed = completed;
            this.updatedAtMs = updatedAtMs;
        }
    }

    private static final ConcurrentHashMap<String, Float> CACHED_FRACTIONS = new ConcurrentHashMap<>();

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public HistoryRepository(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        warmProgressCache();
    }

    @NonNull
    public List<MediaItem> getWatchHistory() {
        String json = prefs.getString(KEY_WATCH_HISTORY, null);
        if (json == null || json.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            Type listType = new TypeToken<List<MediaItem>>() {}.getType();
            List<MediaItem> items = gson.fromJson(json, listType);
            return items != null ? items : new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    public void recordWatch(@NonNull MediaItem item) {
        if (item.getVideoId() == null || item.getVideoId().isEmpty()) {
            return;
        }
        List<MediaItem> current = getWatchHistory();
        current.removeIf(existing -> item.getVideoId().equals(existing.getVideoId()));
        current.add(0, item);
        if (current.size() > MAX_WATCH_HISTORY) {
            current = new ArrayList<>(current.subList(0, MAX_WATCH_HISTORY));
        }
        prefs.edit().putString(KEY_WATCH_HISTORY, gson.toJson(current)).apply();
    }

    @NonNull
    public List<String> getSearchHistory() {
        String json = prefs.getString(KEY_SEARCH_HISTORY, null);
        if (json == null || json.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            Type listType = new TypeToken<List<String>>() {}.getType();
            List<String> queries = gson.fromJson(json, listType);
            return queries != null ? queries : new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    public void recordSearch(@NonNull String query) {
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        List<String> current = getSearchHistory();
        current.removeIf(q -> q.equalsIgnoreCase(trimmed));
        current.add(0, trimmed);
        if (current.size() > MAX_SEARCH_HISTORY) {
            current = new ArrayList<>(current.subList(0, MAX_SEARCH_HISTORY));
        }
        prefs.edit().putString(KEY_SEARCH_HISTORY, gson.toJson(current)).apply();
    }

    public boolean removeFromWatchHistory(@NonNull String videoId) {
        List<MediaItem> current = getWatchHistory();
        boolean removed = current.removeIf(item -> videoId.equals(item.getVideoId()));
        if (removed) {
            prefs.edit().putString(KEY_WATCH_HISTORY, gson.toJson(current)).apply();
        }
        return removed;
    }

    public static float getCachedWatchProgressFraction(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return 0f;
        }
        Float f = CACHED_FRACTIONS.get(videoId);
        return f != null ? f : 0f;
    }

    private void warmProgressCache() {
        Map<String, WatchProgress> map = loadProgressMap();
        for (Map.Entry<String, WatchProgress> entry : map.entrySet()) {
            CACHED_FRACTIONS.put(entry.getKey(), computeFraction(entry.getValue()));
        }
    }

    public void saveWatchProgress(@NonNull String videoId, long positionMs, long durationMs) {
        if (videoId.isEmpty()) {
            return;
        }
        long safePos = Math.max(0L, positionMs);
        long safeDur = Math.max(0L, durationMs);
        boolean completed = safeDur > 0L
                && (safePos >= (long) (safeDur * 0.90d) || (safeDur >= 30_000L && (safeDur - safePos) <= 10_000L));
        if (!completed && safePos < 5_000L && !CACHED_FRACTIONS.containsKey(videoId)) {
            return;
        }
        Map<String, WatchProgress> map = loadProgressMap();
        WatchProgress existing = map.get(videoId);
        if (existing != null && existing.completed && !completed && safePos < 5_000L) {
            return;
        }
        WatchProgress wp = new WatchProgress(safePos, safeDur, completed, System.currentTimeMillis());
        map.remove(videoId);
        map.put(videoId, wp);
        trimProgressMap(map);
        prefs.edit().putString(KEY_WATCH_PROGRESS, gson.toJson(map)).apply();
        CACHED_FRACTIONS.put(videoId, computeFraction(wp));
    }

    public void markAsWatched(@NonNull MediaItem item, boolean watched) {
        String videoId = item.getVideoId();
        if (videoId == null || videoId.isEmpty()) {
            return;
        }
        Map<String, WatchProgress> map = loadProgressMap();
        if (watched) {
            long dur = item.getDurationSeconds() > 0 ? item.getDurationSeconds() * 1000L : 60_000L;
            WatchProgress wp = new WatchProgress(dur, dur, true, System.currentTimeMillis());
            map.remove(videoId);
            map.put(videoId, wp);
            trimProgressMap(map);
            CACHED_FRACTIONS.put(videoId, 1.0f);
            recordWatch(item);
        } else {
            map.remove(videoId);
            CACHED_FRACTIONS.remove(videoId);
        }
        prefs.edit().putString(KEY_WATCH_PROGRESS, gson.toJson(map)).apply();
    }

    public boolean isWatchedOrStarted(String videoId) {
        return getCachedWatchProgressFraction(videoId) > 0.01f;
    }

    public long getResumePositionMs(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return 0L;
        }
        WatchProgress wp = loadProgressMap().get(videoId);
        if (wp == null || wp.completed || wp.positionMs < 5_000L) {
            return 0L;
        }
        return wp.positionMs;
    }

    private static float computeFraction(WatchProgress wp) {
        if (wp == null) {
            return 0f;
        }
        if (wp.completed) {
            return 1.0f;
        }
        if (wp.durationMs <= 0L) {
            return wp.positionMs >= 5_000L ? 0.10f : 0f;
        }
        float raw = wp.positionMs / (float) wp.durationMs;
        if (raw <= 0.01f) {
            return 0f;
        }
        return Math.max(0.05f, Math.min(0.98f, raw));
    }

    private Map<String, WatchProgress> loadProgressMap() {
        String json = prefs.getString(KEY_WATCH_PROGRESS, null);
        if (json == null || json.isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            Type type = new TypeToken<LinkedHashMap<String, WatchProgress>>() {}.getType();
            Map<String, WatchProgress> map = gson.fromJson(json, type);
            return map != null ? map : new LinkedHashMap<>();
        } catch (Exception ignored) {
            return new LinkedHashMap<>();
        }
    }

    private static void trimProgressMap(Map<String, WatchProgress> map) {
        while (map.size() > MAX_PROGRESS_ENTRIES) {
            String firstKey = map.keySet().iterator().next();
            map.remove(firstKey);
        }
    }
}
