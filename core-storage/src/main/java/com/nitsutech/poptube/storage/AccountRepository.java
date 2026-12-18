package com.nitsutech.poptube.storage;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nitsutech.poptube.model.AccountProfile;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.OAuthClientConfig;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * Manages multi-account Google OAuth profiles, active session selection, OAuth client config,
 * and local Liked / Watch Later lists for Guest mode or offline fallback.
 */
public class AccountRepository {

    private static final String PREFS_NAME = "poptube_accounts";
    private static final String KEY_ACCOUNTS_JSON = "accounts_json";
    private static final String KEY_ACTIVE_ID = "active_account_id";
    private static final String KEY_OAUTH_CLIENT = "oauth_client_config";
    private static final String KEY_LOCAL_LIKED = "local_liked_videos";
    private static final String KEY_LOCAL_DISLIKED = "local_disliked_videos";
    private static final String KEY_LOCAL_WATCH_LATER = "local_watch_later";

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public AccountRepository(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @NonNull
    public List<AccountProfile> getAccounts() {
        String json = prefs.getString(KEY_ACCOUNTS_JSON, null);
        if (json == null || json.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            Type type = new TypeToken<List<AccountProfile>>() {}.getType();
            List<AccountProfile> list = gson.fromJson(json, type);
            return list != null ? list : new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    public void saveOrUpdateAccount(@NonNull AccountProfile profile) {
        List<AccountProfile> list = getAccounts();
        list.removeIf(p -> p.getId() != null && p.getId().equals(profile.getId()));
        list.add(0, profile);
        prefs.edit()
                .putString(KEY_ACCOUNTS_JSON, gson.toJson(list))
                .putString(KEY_ACTIVE_ID, profile.getId())
                .apply();
    }

    public void removeAccount(@NonNull String accountId) {
        List<AccountProfile> list = getAccounts();
        list.removeIf(p -> accountId.equals(p.getId()));
        String activeId = getActiveAccountId();
        SharedPreferences.Editor editor = prefs.edit().putString(KEY_ACCOUNTS_JSON, gson.toJson(list));
        if (accountId.equals(activeId)) {
            editor.putString(KEY_ACTIVE_ID, list.isEmpty() ? "guest" : list.get(0).getId());
        }
        editor.apply();
    }

    @NonNull
    public String getActiveAccountId() {
        return prefs.getString(KEY_ACTIVE_ID, "guest");
    }

    public void setActiveAccountId(@NonNull String accountId) {
        prefs.edit().putString(KEY_ACTIVE_ID, accountId).apply();
    }

    @Nullable
    public AccountProfile getActiveSignedInAccount() {
        String activeId = getActiveAccountId();
        if ("guest".equals(activeId)) {
            return null;
        }
        for (AccountProfile p : getAccounts()) {
            if (activeId.equals(p.getId()) && !p.isGuest()) {
                return p;
            }
        }
        return null;
    }

    @NonNull
    public OAuthClientConfig getOAuthClientConfig() {
        String json = prefs.getString(KEY_OAUTH_CLIENT, null);
        if (json == null || json.isEmpty()) {
            return new OAuthClientConfig();
        }
        try {
            OAuthClientConfig cfg = gson.fromJson(json, OAuthClientConfig.class);
            return cfg != null ? cfg : new OAuthClientConfig();
        } catch (Exception ignored) {
            return new OAuthClientConfig();
        }
    }

    public void saveOAuthClientConfig(@NonNull OAuthClientConfig config) {
        prefs.edit().putString(KEY_OAUTH_CLIENT, gson.toJson(config)).apply();
    }

    public void applyBuildDefaultsIfUnset(@Nullable String defaultClientId, @Nullable String defaultClientSecret) {
        if (defaultClientId == null || defaultClientId.trim().isEmpty()
                || defaultClientSecret == null || defaultClientSecret.trim().isEmpty()) {
            return;
        }
        OAuthClientConfig current = getOAuthClientConfig();
        if (!current.isConfigured()) {
            saveOAuthClientConfig(new OAuthClientConfig(defaultClientId.trim(), defaultClientSecret.trim()));
        }
    }

    @NonNull
    public List<MediaItem> getLocalLikedVideos() {
        return loadMediaList(KEY_LOCAL_LIKED);
    }

    public boolean toggleLocalLike(@NonNull MediaItem item) {
        List<MediaItem> list = getLocalLikedVideos();
        boolean exists = list.removeIf(v -> v.getVideoId() != null && v.getVideoId().equals(item.getVideoId()));
        if (!exists) {
            list.add(0, item);
            removeFromList(KEY_LOCAL_DISLIKED, item.getVideoId());
        }
        prefs.edit().putString(KEY_LOCAL_LIKED, gson.toJson(list)).apply();
        return !exists;
    }

    public boolean toggleLocalDislike(@NonNull MediaItem item) {
        List<MediaItem> list = loadMediaList(KEY_LOCAL_DISLIKED);
        boolean exists = list.removeIf(v -> v.getVideoId() != null && v.getVideoId().equals(item.getVideoId()));
        if (!exists) {
            list.add(0, item);
            removeFromList(KEY_LOCAL_LIKED, item.getVideoId());
        }
        prefs.edit().putString(KEY_LOCAL_DISLIKED, gson.toJson(list)).apply();
        return !exists;
    }

    public boolean isLocallyDisliked(@Nullable String videoId) {
        if (videoId == null) {
            return false;
        }
        for (MediaItem item : loadMediaList(KEY_LOCAL_DISLIKED)) {
            if (videoId.equals(item.getVideoId())) {
                return true;
            }
        }
        return false;
    }

    private void removeFromList(String key, @Nullable String videoId) {
        if (videoId == null) {
            return;
        }
        List<MediaItem> list = loadMediaList(key);
        if (list.removeIf(v -> videoId.equals(v.getVideoId()))) {
            prefs.edit().putString(key, gson.toJson(list)).apply();
        }
    }

    public boolean isLocallyLiked(@Nullable String videoId) {
        if (videoId == null) {
            return false;
        }
        for (MediaItem item : getLocalLikedVideos()) {
            if (videoId.equals(item.getVideoId())) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    public List<MediaItem> getLocalWatchLater() {
        return loadMediaList(KEY_LOCAL_WATCH_LATER);
    }

    public boolean toggleLocalWatchLater(@NonNull MediaItem item) {
        List<MediaItem> list = getLocalWatchLater();
        boolean exists = list.removeIf(v -> v.getVideoId() != null && v.getVideoId().equals(item.getVideoId()));
        if (!exists) {
            list.add(0, item);
        }
        prefs.edit().putString(KEY_LOCAL_WATCH_LATER, gson.toJson(list)).apply();
        return !exists;
    }

    @NonNull
    private List<MediaItem> loadMediaList(String key) {
        String json = prefs.getString(key, null);
        if (json == null || json.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            Type type = new TypeToken<List<MediaItem>>() {}.getType();
            List<MediaItem> items = gson.fromJson(json, type);
            return items != null ? items : new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }
}
