package com.nitsutech.poptube.storage;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.nitsutech.poptube.model.PlayerSettings;

/**
 * Persists and loads {@link PlayerSettings} locally using SharedPreferences + JSON.
 */
public class SettingsRepository {

    private static final String PREFS_NAME = "poptube_settings";
    private static final String KEY_SETTINGS_JSON = "player_settings_json";

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public SettingsRepository(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @NonNull
    public PlayerSettings load() {
        String json = prefs.getString(KEY_SETTINGS_JSON, null);
        if (json == null || json.isEmpty()) {
            return new PlayerSettings();
        }
        try {
            PlayerSettings parsed = gson.fromJson(json, PlayerSettings.class);
            return parsed != null ? parsed : new PlayerSettings();
        } catch (Exception ignored) {
            return new PlayerSettings();
        }
    }

    public void save(@NonNull PlayerSettings settings) {
        prefs.edit().putString(KEY_SETTINGS_JSON, gson.toJson(settings)).apply();
    }
}
