package com.nitsutech.poptube.innertube;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Implements YouTube TV Lounge API pairing ("Link with TV code") and remote cast playback command parsing.
 */
public class LoungeCastClient {

    private static final String LOUNGE_REGISTER_URL =
            "https://www.youtube.com/api/lounge/pairing/get_pairing_code?ctx=pair";
    private static final String LOUNGE_GENERATE_SCREEN_URL =
            "https://www.youtube.com/api/lounge/pairing/generate_screen_id";
    private static final String LOUNGE_GET_LOUNGE_TOKEN_URL =
            "https://www.youtube.com/api/lounge/pairing/get_lounge_token_batch";
    private static final String LOUNGE_BIND_URL =
            "https://www.youtube.com/api/lounge/bc/bind";

    public static class LoungeCommand {
        public final String type;
        public final String videoId;
        public final long seekSeconds;

        public LoungeCommand(String type, String videoId, long seekSeconds) {
            this.type = type;
            this.videoId = videoId;
            this.seekSeconds = seekSeconds;
        }
    }

    public static class PairingSession {
        public final String screenId;
        public final String loungeToken;
        public final String pairingCode;

        public PairingSession(String screenId, String loungeToken, String pairingCode) {
            this.screenId = screenId;
            this.loungeToken = loungeToken;
            this.pairingCode = pairingCode;
        }

        public String getFormattedPairingCode() {
            if (pairingCode == null || pairingCode.length() != 12) {
                return pairingCode == null ? "" : pairingCode;
            }
            return pairingCode.substring(0, 3) + " "
                    + pairingCode.substring(3, 6) + " "
                    + pairingCode.substring(6, 9) + " "
                    + pairingCode.substring(9, 12);
        }
    }

    private final OkHttpClient client;
    private final Gson gson = new Gson();

    public LoungeCastClient() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .build();
    }

    public PairingSession createPairingSession(String screenName) throws IOException {
        // 1. Generate screen ID
        String screenId;
        Request sidReq = new Request.Builder()
                .url(LOUNGE_GENERATE_SCREEN_URL)
                .build();
        try (Response res = client.newCall(sidReq).execute()) {
            ResponseBody body = res.body();
            if (!res.isSuccessful() || body == null) {
                throw new IOException("Lounge screen_id error HTTP " + res.code());
            }
            screenId = body.string().trim();
        }

        // 2. Fetch lounge token for screen
        String loungeToken = "";
        FormBody tokenForm = new FormBody.Builder()
                .add("screen_ids", screenId)
                .build();
        Request tokReq = new Request.Builder()
                .url(LOUNGE_GET_LOUNGE_TOKEN_URL)
                .post(tokenForm)
                .build();
        try (Response res = client.newCall(tokReq).execute()) {
            ResponseBody body = res.body();
            if (res.isSuccessful() && body != null) {
                JsonObject obj = gson.fromJson(body.string(), JsonObject.class);
                if (obj != null && obj.has("screens") && obj.get("screens").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("screens");
                    if (arr.size() > 0) {
                        JsonObject s = arr.get(0).getAsJsonObject();
                        if (s.has("loungeToken")) {
                            loungeToken = s.get("loungeToken").getAsString();
                        }
                    }
                }
            }
        }

        // 3. Register pairing code
        FormBody pairForm = new FormBody.Builder()
                .add("screen_id", screenId)
                .add("lounge_token", loungeToken)
                .add("screen_name", screenName == null || screenName.isEmpty() ? "PopTube TV" : screenName)
                .add("app", "youtube-desktop")
                .add("device_id", UUID.randomUUID().toString())
                .build();
        Request pairReq = new Request.Builder()
                .url(LOUNGE_REGISTER_URL)
                .post(pairForm)
                .build();
        String code = "";
        try (Response res = client.newCall(pairReq).execute()) {
            ResponseBody body = res.body();
            if (res.isSuccessful() && body != null) {
                code = body.string().trim().replaceAll("[^0-9A-Za-z]", "");
            }
        }
        return new PairingSession(screenId, loungeToken, code);
    }

    public String openBindUrl(PairingSession session) {
        return LOUNGE_BIND_URL
                + "?device=LOUNGE_SCREEN"
                + "&id=" + session.screenId
                + "&loungeIdToken=" + session.loungeToken
                + "&VER=8&RID=rpc&CI=0&TYPE=xmlhttp";
    }

    public List<LoungeCommand> parseLoungeChunk(String chunkPayload) {
        List<LoungeCommand> out = new ArrayList<>();
        if (chunkPayload == null || chunkPayload.isEmpty()) {
            return out;
        }
        int jsonStart = chunkPayload.indexOf('[');
        if (jsonStart < 0) {
            return out;
        }
        try {
            JsonArray root = gson.fromJson(chunkPayload.substring(jsonStart), JsonArray.class);
            if (root == null) {
                return out;
            }
            for (JsonElement entry : root) {
                if (!entry.isJsonArray() || entry.getAsJsonArray().size() < 2) {
                    continue;
                }
                JsonElement payloadEl = entry.getAsJsonArray().get(1);
                if (!payloadEl.isJsonArray() || payloadEl.getAsJsonArray().size() < 2) {
                    continue;
                }
                String cmd = payloadEl.getAsJsonArray().get(0).getAsString();
                JsonElement dataEl = payloadEl.getAsJsonArray().get(1);
                String videoId = "";
                long seekSec = 0L;
                if (dataEl.isJsonObject()) {
                    JsonObject d = dataEl.getAsJsonObject();
                    if (d.has("videoId")) {
                        videoId = d.get("videoId").getAsString();
                    }
                    if (d.has("currentTime")) {
                        seekSec = Math.round(d.get("currentTime").getAsDouble());
                    }
                }
                out.add(new LoungeCommand(cmd, videoId, seekSec));
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
