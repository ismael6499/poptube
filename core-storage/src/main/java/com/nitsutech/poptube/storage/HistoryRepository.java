package com.nitsutech.poptube.storage;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nitsutech.poptube.model.MediaItem;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores local watch history and search queries until cloud account sync is connected in Milestone 2.
 */
public class HistoryRepository {

    private static final String PREFS_NAME = "poptube_history";
    private static final String KEY_WATCH_HISTORY = "watch_history";
    private static final String KEY_SEARCH_HISTORY = "search_history";
    private static final int MAX_WATCH_HISTORY = 100;
    private static final int MAX_SEARCH_HISTORY = 25;

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public HistoryRepository(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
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
}
