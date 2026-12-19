package com.nitsutech.poptube.ui;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nitsutech.poptube.model.PlayerSettings;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Translates video comments and replies using Google Translate (free) or AI (Gemini / OpenRouter).
 */
public final class CommentTranslatorHelper {

    private static final Gson GSON = new Gson();
    private static final String GOOGLE_TRANSLATE_URL =
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=%s&dt=t&q=%s";
    private static final String GEMINI_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=%s";
    private static final String OPENROUTER_URL =
            "https://openrouter.ai/api/v1/chat/completions";

    private CommentTranslatorHelper() {
    }

    @Nullable
    public static String translate(
            @NonNull String text,
            @NonNull String targetLang,
            @NonNull PlayerSettings settings
    ) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String provider = settings.getCommentTranslateProvider();
        if (PlayerSettings.COMMENT_TRANSLATE_GEMINI.equals(provider)) {
            String key = settings.getGeminiApiKey();
            if (!key.isEmpty()) {
                String res = translateWithGemini(trimmed, targetLang, key);
                if (res != null && !res.isEmpty()) {
                    return res;
                }
            }
        } else if (PlayerSettings.COMMENT_TRANSLATE_OPENROUTER.equals(provider)) {
            String key = settings.getOpenRouterApiKey();
            if (!key.isEmpty()) {
                String res = translateWithOpenRouter(trimmed, targetLang, key);
                if (res != null && !res.isEmpty()) {
                    return res;
                }
            }
        }
        return translateWithGoogle(trimmed, targetLang);
    }

    @Nullable
    public static String translateWithGoogle(@NonNull String text, @NonNull String targetLang) {
        HttpURLConnection conn = null;
        try {
            String urlStr = String.format(
                    GOOGLE_TRANSLATE_URL,
                    URLEncoder.encode(targetLang, "UTF-8"),
                    URLEncoder.encode(text, "UTF-8"));
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            String body = readAll(conn);
            JsonArray root = GSON.fromJson(body, JsonArray.class);
            if (root == null || root.size() == 0 || !root.get(0).isJsonArray()) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            for (JsonElement el : root.get(0).getAsJsonArray()) {
                if (el.isJsonArray() && el.getAsJsonArray().size() > 0) {
                    JsonElement part = el.getAsJsonArray().get(0);
                    if (!part.isJsonNull()) {
                        sb.append(part.getAsString());
                    }
                }
            }
            String out = sb.toString().trim();
            return out.isEmpty() ? null : out;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @Nullable
    private static String translateWithGemini(
            @NonNull String text,
            @NonNull String targetLang,
            @NonNull String apiKey
    ) {
        HttpURLConnection conn = null;
        try {
            String langName = "en".equalsIgnoreCase(targetLang) ? "English" : "Spanish";
            JsonObject part = new JsonObject();
            part.addProperty("text",
                    "Translate the following YouTube comment naturally into " + langName
                            + ". Preserve tone, slang, and emojis. Return ONLY the translated text:\n\n" + text);
            JsonArray parts = new JsonArray();
            parts.add(part);
            JsonObject content = new JsonObject();
            content.add("parts", parts);
            JsonArray contents = new JsonArray();
            contents.add(content);
            JsonObject body = new JsonObject();
            body.add("contents", contents);

            String urlStr = String.format(GEMINI_URL, URLEncoder.encode(apiKey, "UTF-8"));
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(GSON.toJson(body).getBytes(StandardCharsets.UTF_8));
            }
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
                return null;
            }
            JsonObject root = GSON.fromJson(readAll(conn), JsonObject.class);
            if (root != null && root.has("candidates") && root.get("candidates").isJsonArray()) {
                JsonArray cands = root.getAsJsonArray("candidates");
                if (cands.size() > 0 && cands.get(0).isJsonObject()) {
                    JsonObject c0 = cands.get(0).getAsJsonObject();
                    JsonObject cContent = c0.getAsJsonObject("content");
                    if (cContent != null && cContent.has("parts") && cContent.get("parts").isJsonArray()) {
                        JsonArray outParts = cContent.getAsJsonArray("parts");
                        if (outParts.size() > 0 && outParts.get(0).isJsonObject()) {
                            String out = outParts.get(0).getAsJsonObject().get("text").getAsString().trim();
                            return out.isEmpty() ? null : out;
                        }
                    }
                }
            }
            return null;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @Nullable
    private static String translateWithOpenRouter(
            @NonNull String text,
            @NonNull String targetLang,
            @NonNull String apiKey
    ) {
        HttpURLConnection conn = null;
        try {
            String langName = "en".equalsIgnoreCase(targetLang) ? "English" : "Spanish";
            JsonObject msg = new JsonObject();
            msg.addProperty("role", "user");
            msg.addProperty("content",
                    "Translate the following YouTube comment naturally into " + langName
                            + ". Preserve tone, slang, and emojis. Return ONLY the translated text:\n\n" + text);
            JsonArray messages = new JsonArray();
            messages.add(msg);
            JsonObject body = new JsonObject();
            body.addProperty("model", "google/gemini-2.0-flash-001");
            body.add("messages", messages);

            conn = (HttpURLConnection) new URL(OPENROUTER_URL).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(GSON.toJson(body).getBytes(StandardCharsets.UTF_8));
            }
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
                return null;
            }
            JsonObject root = GSON.fromJson(readAll(conn), JsonObject.class);
            if (root != null && root.has("choices") && root.get("choices").isJsonArray()) {
                JsonArray choices = root.getAsJsonArray("choices");
                if (choices.size() > 0 && choices.get(0).isJsonObject()) {
                    JsonObject message = choices.get(0).getAsJsonObject().getAsJsonObject("message");
                    if (message != null && message.has("content")) {
                        String out = message.get("content").getAsString().trim();
                        return out.isEmpty() ? null : out;
                    }
                }
            }
            return null;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(HttpURLConnection conn) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
