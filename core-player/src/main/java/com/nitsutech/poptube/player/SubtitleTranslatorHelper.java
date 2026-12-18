package com.nitsutech.poptube.player;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MimeTypes;

import com.nitsutech.poptube.model.SubtitleTrack;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Provides multi-stage subtitle translation: first attempts YouTube native {@code tlang}
 * WebVTT generation and falls back to cleaning cues, removing inline tags/special chars, and
 * batch-translating via Google Translate GTX into a cached local WebVTT track.
 */
public final class SubtitleTranslatorHelper {

    private static final Pattern TAG_PATTERN = Pattern.compile("<[^>]+>");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("[\\t\\x0B\\f\\r ]+");
    private static final Pattern TTML_P_PATTERN = Pattern.compile(
            "<p[^>]*begin=\"([^\"]+)\"[^>]*end=\"([^\"]+)\"[^>]*>(.*?)</p>",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final int MAX_BATCH_CHARS = 1400;
    private static final String DELIM = "\n§§§\n";

    private static final String GTX_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    public static final class TimedCue {
        public final long startMs;
        public final long endMs;
        public final String text;

        public TimedCue(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    private static final class Cue {
        final String timingLine;
        final String cleanText;

        Cue(String timingLine, String cleanText) {
            this.timingLine = timingLine;
            this.cleanText = cleanText;
        }
    }

    private SubtitleTranslatorHelper() {
    }

    @Nullable
    public static SubtitleTrack translateTrack(
            @NonNull Context context,
            @NonNull SubtitleTrack source,
            @NonNull String targetLang,
            @NonNull String displayLabel
    ) {
        String sourceUrl = source.getUrl();
        if (sourceUrl == null || sourceUrl.isEmpty()) {
            return null;
        }

        // Fast path: check existing translated cache
        File cacheFile = getTranslatedCacheFile(context, sourceUrl, targetLang);
        if (cacheFile.exists() && cacheFile.length() > 16) {
            SubtitleTrack cached = new SubtitleTrack(
                    sourceUrl + "#tlang=" + targetLang,
                    targetLang,
                    displayLabel,
                    MimeTypes.TEXT_VTT,
                    true);
            cached.setCachedLocalUri(Uri.fromFile(cacheFile).toString());
            cached.setVerified(true);
            return cached;
        }

        // Path 1: Try YouTube timedtext native &tlang=
        if (sourceUrl.contains("youtube.com/api/timedtext")) {
            String tlangUrl = buildTlangUrl(sourceUrl, targetLang);
            SubtitleTrack ytTranslated = new SubtitleTrack(
                    tlangUrl, targetLang, displayLabel, MimeTypes.TEXT_VTT, true);
            if (SubtitleCacheHelper.validateAndCache(context, ytTranslated)) {
                return ytTranslated;
            }
        }

        // Path 2: Download source subtitles, clean special chars/tags, batch-translate via GTX
        if (!SubtitleCacheHelper.validateAndCache(context, source)
                || source.getCachedLocalUri() == null) {
            return null;
        }
        String rawSub = readLocalUri(source.getCachedLocalUri());
        if (rawSub == null || rawSub.isEmpty()) {
            return null;
        }

        List<Cue> cues = rawSub.trim().startsWith("WEBVTT")
                ? parseVttCues(rawSub)
                : parseTtmlCues(rawSub);
        if (cues.isEmpty()) {
            return null;
        }

        List<String> translatedTexts = translateCuesInBatches(cues, targetLang);
        if (translatedTexts.size() != cues.size()) {
            return null;
        }

        StringBuilder vtt = new StringBuilder("WEBVTT\n\n");
        for (int i = 0; i < cues.size(); i++) {
            String text = translatedTexts.get(i);
            if (text == null || text.trim().isEmpty()) {
                continue;
            }
            vtt.append(cues.get(i).timingLine).append("\n")
                    .append(text.trim()).append("\n\n");
        }

        try {
            File parent = cacheFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(cacheFile)) {
                fos.write(vtt.toString().getBytes(StandardCharsets.UTF_8));
            }
            SubtitleTrack out = new SubtitleTrack(
                    sourceUrl + "#tlang=" + targetLang,
                    targetLang,
                    displayLabel,
                    MimeTypes.TEXT_VTT,
                    true);
            out.setCachedLocalUri(Uri.fromFile(cacheFile).toString());
            out.setVerified(true);
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static List<String> translateCuesInBatches(List<Cue> cues, String targetLang) {
        List<String> results = new ArrayList<>(cues.size());
        int idx = 0;
        while (idx < cues.size()) {
            List<Cue> batch = new ArrayList<>();
            int charCount = 0;
            while (idx < cues.size()) {
                Cue c = cues.get(idx);
                int added = c.cleanText.length() + DELIM.length();
                if (!batch.isEmpty() && charCount + added > MAX_BATCH_CHARS) {
                    break;
                }
                batch.add(c);
                charCount += added;
                idx++;
            }
            List<String> batchOut = translateBatch(batch, targetLang);
            results.addAll(batchOut);
        }
        return results;
    }

    private static List<String> translateBatch(List<Cue> batch, String targetLang) {
        List<String> out = new ArrayList<>(batch.size());
        if (batch.isEmpty()) {
            return out;
        }
        if (batch.size() == 1) {
            String single = callGoogleTranslate(batch.get(0).cleanText, targetLang);
            out.add(single != null ? single : batch.get(0).cleanText);
            return out;
        }
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < batch.size(); i++) {
            if (i > 0) {
                joined.append(DELIM);
            }
            joined.append(batch.get(i).cleanText);
        }
        String translated = callGoogleTranslate(joined.toString(), targetLang);
        if (translated != null) {
            String[] parts = translated.split("\\s*§{2,3}\\s*", -1);
            if (parts.length == batch.size()) {
                for (String p : parts) {
                    out.add(p.trim());
                }
                return out;
            }
        }
        // Fallback: split batch in half if delimiter count drifted
        if (batch.size() > 3) {
            int mid = batch.size() / 2;
            out.addAll(translateBatch(batch.subList(0, mid), targetLang));
            out.addAll(translateBatch(batch.subList(mid, batch.size()), targetLang));
            return out;
        }
        for (Cue c : batch) {
            String line = callGoogleTranslate(c.cleanText, targetLang);
            out.add(line != null ? line : c.cleanText);
        }
        return out;
    }

    @Nullable
    private static String callGoogleTranslate(String text, String targetLang) {
        try {
            String encoded = URLEncoder.encode(text, "UTF-8");
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl="
                    + URLEncoder.encode(targetLang, "UTF-8")
                    + "&dt=t&q=" + encoded;
            OkHttpClient client = MediaSourceFactoryHelper.getHttpClient();
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", GTX_USER_AGENT)
                    .build();
            try (Response res = client.newCall(req).execute()) {
                ResponseBody body = res.body();
                if (!res.isSuccessful() || body == null) {
                    return null;
                }
                JSONArray root = new JSONArray(body.string());
                JSONArray sentences = root.optJSONArray(0);
                if (sentences == null) {
                    return null;
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < sentences.length(); i++) {
                    JSONArray seg = sentences.optJSONArray(i);
                    if (seg != null && !seg.isNull(0)) {
                        sb.append(seg.optString(0, ""));
                    }
                }
                return sb.toString();
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static List<Cue> parseVttCues(String vttContent) {
        List<Cue> cues = new ArrayList<>();
        String[] lines = vttContent.replace("\r\n", "\n").split("\n");
        String currentTiming = null;
        StringBuilder currentText = new StringBuilder();
        String prevRawLine = "";

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.contains("-->")) {
                flushVttCue(cues, currentTiming, currentText.toString(), prevRawLine);
                if (currentText.length() > 0) {
                    prevRawLine = cleanCueText(currentText.toString());
                }
                currentTiming = trimmed;
                currentText.setLength(0);
            } else if (trimmed.isEmpty()) {
                if (currentTiming != null) {
                    String cleaned = cleanCueText(currentText.toString());
                    flushVttCue(cues, currentTiming, cleaned, prevRawLine);
                    if (!cleaned.isEmpty()) {
                        prevRawLine = cleaned;
                    }
                    currentTiming = null;
                    currentText.setLength(0);
                }
            } else if (currentTiming != null) {
                if (currentText.length() > 0) {
                    currentText.append(" ");
                }
                currentText.append(trimmed);
            }
        }
        if (currentTiming != null) {
            flushVttCue(cues, currentTiming, cleanCueText(currentText.toString()), prevRawLine);
        }
        return cues;
    }

    private static void flushVttCue(List<Cue> out, @Nullable String timing, String cleaned, String prevCleaned) {
        if (timing == null || cleaned == null || cleaned.isEmpty()) {
            return;
        }
        String effective = cleaned;
        if (!prevCleaned.isEmpty() && effective.startsWith(prevCleaned) && effective.length() > prevCleaned.length()) {
            effective = effective.substring(prevCleaned.length()).trim();
        }
        if (!effective.isEmpty()) {
            out.add(new Cue(timing, effective));
        }
    }

    private static List<Cue> parseTtmlCues(String ttmlContent) {
        List<Cue> cues = new ArrayList<>();
        Matcher m = TTML_P_PATTERN.matcher(ttmlContent);
        while (m.find()) {
            String start = normalizeTtmlTime(m.group(1));
            String end = normalizeTtmlTime(m.group(2));
            String text = cleanCueText(m.group(3));
            if (!start.isEmpty() && !end.isEmpty() && !text.isEmpty()) {
                cues.add(new Cue(start + " --> " + end, text));
            }
        }
        return cues;
    }

    @NonNull
    public static List<TimedCue> loadTimedCues(
            @NonNull Context context,
            @Nullable SubtitleTrack track
    ) {
        if (track == null || track.getUrl() == null || track.getUrl().isEmpty()) {
            return new ArrayList<>();
        }
        if ((track.getCachedLocalUri() == null || track.getCachedLocalUri().isEmpty())
                && !SubtitleCacheHelper.validateAndCache(context, track)) {
            return new ArrayList<>();
        }
        String rawSub = readLocalUri(track.getCachedLocalUri());
        return parseTimedCues(rawSub);
    }

    @NonNull
    public static List<TimedCue> parseTimedCues(@Nullable String rawSub) {
        if (rawSub == null || rawSub.trim().isEmpty()) {
            return new ArrayList<>();
        }
        List<Cue> rawCues = rawSub.trim().startsWith("WEBVTT")
                ? parseVttCues(rawSub)
                : parseTtmlCues(rawSub);
        List<TimedCue> timed = new ArrayList<>(rawCues.size());
        for (Cue c : rawCues) {
            int arrow = c.timingLine.indexOf("-->");
            if (arrow < 0) {
                continue;
            }
            String left = c.timingLine.substring(0, arrow).trim();
            String right = c.timingLine.substring(arrow + 3).trim();
            int spaceAfterEnd = right.indexOf(' ');
            if (spaceAfterEnd > 0) {
                right = right.substring(0, spaceAfterEnd);
            }
            long startMs = parseTimestampMs(left);
            long endMs = parseTimestampMs(right);
            if (startMs >= 0L && endMs > startMs && c.cleanText != null && !c.cleanText.isEmpty()) {
                timed.add(new TimedCue(startMs, endMs, c.cleanText));
            }
        }
        timed.sort((a, b) -> Long.compare(a.startMs, b.startMs));
        return timed;
    }

    @NonNull
    public static String findCueTextAtPosition(@Nullable List<TimedCue> cues, long positionMs) {
        if (cues == null || cues.isEmpty() || positionMs < 0L) {
            return "";
        }
        int lo = 0;
        int hi = cues.size() - 1;
        int lastStartIdx = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (cues.get(mid).startMs <= positionMs) {
                lastStartIdx = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        if (lastStartIdx < 0) {
            return "";
        }
        for (int i = lastStartIdx; i >= Math.max(0, lastStartIdx - 6); i--) {
            TimedCue cue = cues.get(i);
            if (positionMs >= cue.startMs && positionMs <= cue.endMs) {
                return cue.text;
            }
        }
        return "";
    }

    static long parseTimestampMs(@Nullable String ts) {
        if (ts == null || ts.trim().isEmpty()) {
            return -1L;
        }
        String norm = ts.trim().replace(',', '.');
        String[] parts = norm.split(":");
        try {
            if (parts.length == 3) {
                long h = Long.parseLong(parts[0].trim());
                long m = Long.parseLong(parts[1].trim());
                double s = Double.parseDouble(parts[2].trim());
                return Math.round((h * 3600.0 + m * 60.0 + s) * 1000.0);
            }
            if (parts.length == 2) {
                long m = Long.parseLong(parts[0].trim());
                double s = Double.parseDouble(parts[1].trim());
                return Math.round((m * 60.0 + s) * 1000.0);
            }
        } catch (NumberFormatException ignored) {
        }
        return -1L;
    }

    private static String normalizeTtmlTime(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.endsWith("s")) {
            try {
                double secs = Double.parseDouble(s.substring(0, s.length() - 1));
                long totalMs = Math.round(secs * 1000.0);
                long h = totalMs / 3600000L;
                long m = (totalMs % 3600000L) / 60000L;
                long sec = (totalMs % 60000L) / 1000L;
                long ms = totalMs % 1000L;
                return String.format(java.util.Locale.US, "%02d:%02d:%02d.%03d", h, m, sec, ms);
            } catch (Exception ignored) {
                return "";
            }
        }
        return s.replace(',', '.');
    }

    static String cleanCueText(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String noTags = TAG_PATTERN.matcher(raw).replaceAll(" ");
        String decoded = noTags
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ")
                .replace("\u200B", "")
                .replace("\uFEFF", "")
                .replace("♪", "")
                .replace("♫", "")
                .replace("\n", " ");
        return WHITESPACE_PATTERN.matcher(decoded).replaceAll(" ").trim();
    }

    private static String buildTlangUrl(String rawUrl, String targetLang) {
        String base = MediaSourceFactoryHelper.normalizeSubtitleUrl(rawUrl);
        if (base.contains("tlang=")) {
            return base.replaceAll("tlang=[^&]+", "tlang=" + targetLang);
        }
        return base + (base.contains("?") ? "&tlang=" : "?tlang=") + targetLang;
    }

    @Nullable
    private static String readLocalUri(String uriStr) {
        try {
            Uri uri = Uri.parse(uriStr);
            if (uri.getPath() == null) {
                return null;
            }
            File f = new File(uri.getPath());
            if (!f.exists()) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            return sb.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static File getTranslatedCacheFile(Context context, String sourceUrl, String targetLang) {
        File dir = new File(context.getCacheDir(), "subs");
        return new File(dir, "tr_" + sha1Hex(sourceUrl + "_" + targetLang) + ".vtt");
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
