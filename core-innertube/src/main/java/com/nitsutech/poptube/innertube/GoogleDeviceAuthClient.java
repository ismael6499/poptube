package com.nitsutech.poptube.innertube;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.AccountProfile;
import com.nitsutech.poptube.model.DeviceCodeResponse;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Implements Google OAuth 2.0 Device Authorization Grant for TV and Limited-Input Devices.
 */
public class GoogleDeviceAuthClient {

    private static final String DEVICE_CODE_URL = "https://oauth2.googleapis.com/device/code";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo";
    private static final String CHANNELS_URL = "https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true";
    private static final String SCOPES =
            "https://www.googleapis.com/auth/youtube "
                    + "https://www.googleapis.com/auth/youtube.force-ssl "
                    + "https://www.googleapis.com/auth/userinfo.profile "
                    + "https://www.googleapis.com/auth/userinfo.email";

    public static class TokenPollResult {
        public enum Status {
            PENDING,
            SLOW_DOWN,
            SUCCESS,
            EXPIRED_OR_DENIED
        }

        public final Status status;
        public final String accessToken;
        public final String refreshToken;
        public final long expiresAtMs;
        public final String errorMessage;

        public TokenPollResult(
                Status status,
                String accessToken,
                String refreshToken,
                long expiresAtMs,
                String errorMessage
        ) {
            this.status = status;
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.expiresAtMs = expiresAtMs;
            this.errorMessage = errorMessage;
        }
    }

    private final OkHttpClient client;
    private final Gson gson = new Gson();

    public GoogleDeviceAuthClient() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build();
    }

    public DeviceCodeResponse requestDeviceCode(String clientId) throws IOException {
        FormBody form = new FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", SCOPES)
                .build();
        Request request = new Request.Builder()
                .url(DEVICE_CODE_URL)
                .post(form)
                .build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            String json = body != null ? body.string() : "";
            if (!response.isSuccessful()) {
                throw new IOException("Device code error HTTP " + response.code() + ": " + json);
            }
            JsonObject obj = gson.fromJson(json, JsonObject.class);
            DeviceCodeResponse res = new DeviceCodeResponse();
            res.setDeviceCode(readString(obj, "device_code"));
            res.setUserCode(readString(obj, "user_code"));
            String verUrl = readString(obj, "verification_url");
            if (verUrl.isEmpty()) {
                verUrl = readString(obj, "verification_uri");
            }
            res.setVerificationUrl(verUrl.isEmpty() ? "https://www.google.com/device" : verUrl);
            res.setExpiresInSeconds(obj.has("expires_in") ? obj.get("expires_in").getAsInt() : 1800);
            res.setIntervalSeconds(obj.has("interval") ? obj.get("interval").getAsInt() : 5);
            return res;
        }
    }

    public TokenPollResult pollTokenOnce(String clientId, String clientSecret, String deviceCode) throws IOException {
        FormBody.Builder form = new FormBody.Builder()
                .add("client_id", clientId)
                .add("device_code", deviceCode)
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
        if (clientSecret != null && !clientSecret.isEmpty()) {
            form.add("client_secret", clientSecret);
        }

        Request request = new Request.Builder()
                .url(TOKEN_URL)
                .post(form.build())
                .build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            String json = body != null ? body.string() : "";
            JsonObject obj = gson.fromJson(json, JsonObject.class);
            if (response.isSuccessful() && obj != null && obj.has("access_token")) {
                String access = readString(obj, "access_token");
                String refresh = readString(obj, "refresh_token");
                long expiresIn = obj.has("expires_in") ? obj.get("expires_in").getAsLong() : 3600L;
                return new TokenPollResult(
                        TokenPollResult.Status.SUCCESS,
                        access,
                        refresh,
                        System.currentTimeMillis() + (expiresIn * 1000L),
                        ""
                );
            }
            String err = obj != null ? readString(obj, "error") : "unknown";
            if ("authorization_pending".equals(err)) {
                return new TokenPollResult(TokenPollResult.Status.PENDING, "", "", 0L, err);
            }
            if ("slow_down".equals(err)) {
                return new TokenPollResult(TokenPollResult.Status.SLOW_DOWN, "", "", 0L, err);
            }
            return new TokenPollResult(TokenPollResult.Status.EXPIRED_OR_DENIED, "", "", 0L, err);
        }
    }

    public TokenPollResult refreshAccessToken(String clientId, String clientSecret, String refreshToken)
            throws IOException {
        FormBody.Builder form = new FormBody.Builder()
                .add("client_id", clientId)
                .add("refresh_token", refreshToken)
                .add("grant_type", "refresh_token");
        if (clientSecret != null && !clientSecret.isEmpty()) {
            form.add("client_secret", clientSecret);
        }
        Request request = new Request.Builder()
                .url(TOKEN_URL)
                .post(form.build())
                .build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            String json = body != null ? body.string() : "";
            if (!response.isSuccessful()) {
                throw new IOException("Token refresh failed HTTP " + response.code());
            }
            JsonObject obj = gson.fromJson(json, JsonObject.class);
            String access = readString(obj, "access_token");
            long expiresIn = obj.has("expires_in") ? obj.get("expires_in").getAsLong() : 3600L;
            return new TokenPollResult(
                    TokenPollResult.Status.SUCCESS,
                    access,
                    refreshToken,
                    System.currentTimeMillis() + (expiresIn * 1000L),
                    ""
            );
        }
    }

    public AccountProfile fetchAccountProfile(String accessToken, String refreshToken, long expiresAtMs)
            throws IOException {
        AccountProfile profile = new AccountProfile();
        profile.setAccessToken(accessToken);
        profile.setRefreshToken(refreshToken);
        profile.setExpiresAtMs(expiresAtMs);
        profile.setGuest(false);

        // 1. Fetch Google userinfo (email, sub, name, picture)
        Request userReq = new Request.Builder()
                .url(USERINFO_URL)
                .header("Authorization", "Bearer " + accessToken)
                .build();
        try (Response res = client.newCall(userReq).execute()) {
            ResponseBody body = res.body();
            if (res.isSuccessful() && body != null) {
                JsonObject obj = gson.fromJson(body.string(), JsonObject.class);
                profile.setId(readString(obj, "sub"));
                profile.setDisplayName(readString(obj, "name"));
                profile.setEmail(readString(obj, "email"));
                profile.setAvatarUrl(readString(obj, "picture"));
            }
        } catch (Exception ignored) {
        }

        // 2. Enrich with YouTube Channel snippet if available
        Request chReq = new Request.Builder()
                .url(CHANNELS_URL)
                .header("Authorization", "Bearer " + accessToken)
                .build();
        try (Response res = client.newCall(chReq).execute()) {
            ResponseBody body = res.body();
            if (res.isSuccessful() && body != null) {
                JsonObject obj = gson.fromJson(body.string(), JsonObject.class);
                if (obj != null && obj.has("items") && obj.get("items").isJsonArray()) {
                    JsonArray items = obj.getAsJsonArray("items");
                    if (items.size() > 0) {
                        JsonObject ch = items.get(0).getAsJsonObject();
                        if (profile.getId() == null || profile.getId().isEmpty()) {
                            profile.setId(readString(ch, "id"));
                        }
                        if (ch.has("snippet") && ch.get("snippet").isJsonObject()) {
                            JsonObject snip = ch.getAsJsonObject("snippet");
                            String title = readString(snip, "title");
                            if (!title.isEmpty()) {
                                profile.setDisplayName(title);
                            }
                            String customUrl = readString(snip, "customUrl");
                            if (!customUrl.isEmpty()) {
                                profile.setHandle(customUrl);
                            }
                            try {
                                String thumb = snip.getAsJsonObject("thumbnails")
                                        .getAsJsonObject("default")
                                        .get("url").getAsString();
                                if (!thumb.isEmpty()) {
                                    profile.setAvatarUrl(thumb);
                                }
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        if (profile.getId() == null || profile.getId().isEmpty()) {
            profile.setId("yt_" + System.currentTimeMillis());
        }
        if (profile.getDisplayName() == null || profile.getDisplayName().isEmpty()) {
            profile.setDisplayName(profile.getEmail() != null && !profile.getEmail().isEmpty()
                    ? profile.getEmail() : "YouTube User");
        }
        return profile;
    }

    private static String readString(JsonObject obj, String key) {
        if (obj != null && obj.has(key) && obj.get(key).isJsonPrimitive()) {
            return obj.get(key).getAsString();
        }
        return "";
    }
}
