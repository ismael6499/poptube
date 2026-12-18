package com.nitsutech.poptube.player;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.media3.common.MimeTypes;

import com.nitsutech.poptube.model.SubtitleTrack;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Fetches, validates, and caches subtitle tracks locally so ExoPlayer plays valid WebVTT/TTML reliably
 * and unplayable/empty tracks are excluded from user selection.
 */
public final class SubtitleCacheHelper {

    private static final String SUB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    private SubtitleCacheHelper() {
    }

    public static boolean validateAndCache(@NonNull Context context, @NonNull SubtitleTrack track) {
        if (track.getCachedLocalUri() != null && !track.getCachedLocalUri().isEmpty()) {
            Uri parsed = Uri.parse(track.getCachedLocalUri());
            if ("file".equals(parsed.getScheme()) && parsed.getPath() != null && new File(parsed.getPath()).exists()) {
                track.setVerified(true);
                return true;
            }
        }
        String rawUrl = track.getUrl();
        if (rawUrl == null || rawUrl.isEmpty()) {
            track.setVerified(false);
            return false;
        }
        String vttUrl = MediaSourceFactoryHelper.normalizeSubtitleUrl(rawUrl);
        if (tryDownloadAndStore(context, track, vttUrl, true)) {
            return true;
        }
        if (!vttUrl.equals(rawUrl) && tryDownloadAndStore(context, track, rawUrl, false)) {
            return true;
        }
        track.setVerified(false);
        return false;
    }

    @NonNull
    public static List<SubtitleTrack> filterAndValidateAll(
            @NonNull Context context,
            @NonNull List<SubtitleTrack> tracks
    ) {
        if (tracks.isEmpty()) {
            return new ArrayList<>();
        }
        int poolSize = Math.min(4, tracks.size());
        ExecutorService pool = Executors.newFixedThreadPool(poolSize);
        List<Future<SubtitleTrack>> futures = new ArrayList<>();
        for (SubtitleTrack st : tracks) {
            Callable<SubtitleTrack> job = () -> validateAndCache(context, st) ? st : null;
            futures.add(pool.submit(job));
        }
        List<SubtitleTrack> valid = new ArrayList<>();
        for (Future<SubtitleTrack> f : futures) {
            try {
                SubtitleTrack ok = f.get();
                if (ok != null) {
                    valid.add(ok);
                }
            } catch (Exception ignored) {
            }
        }
        pool.shutdown();
        return valid;
    }

    private static boolean tryDownloadAndStore(
            @NonNull Context context,
            @NonNull SubtitleTrack track,
            @NonNull String url,
            boolean expectVtt
    ) {
        OkHttpClient client = MediaSourceFactoryHelper.getHttpClient();
        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", SUB_USER_AGENT)
                .build();
        try (Response res = client.newCall(req).execute()) {
            ResponseBody rb = res.body();
            if (!res.isSuccessful() || rb == null) {
                return false;
            }
            String body = rb.string();
            if (body.isEmpty()) {
                return false;
            }
            if (body.charAt(0) == '\uFEFF') {
                body = body.substring(1);
            }
            String trimmed = body.trim();
            boolean isVtt = trimmed.startsWith("WEBVTT") && trimmed.contains("-->");
            boolean isTtml = !expectVtt && (trimmed.contains("<tt") || trimmed.contains("<transcript"))
                    && (trimmed.contains("<p") || trimmed.contains("<text"));
            if (!isVtt && !isTtml) {
                return false;
            }
            if (trimmed.contains("<transcript")) {
                return false;
            }
            String ext = isVtt ? ".vtt" : ".ttml";
            File dir = new File(context.getCacheDir(), "subs");
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            File target = new File(dir, sha1Hex(url) + ext);
            try (FileOutputStream fos = new FileOutputStream(target)) {
                fos.write(body.getBytes(StandardCharsets.UTF_8));
            }
            track.setCachedLocalUri(Uri.fromFile(target).toString());
            track.setMimeType(isVtt ? MimeTypes.TEXT_VTT : MimeTypes.APPLICATION_TTML);
            track.setVerified(true);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String sha1Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(Math.abs(input.hashCode()));
        }
    }
}
