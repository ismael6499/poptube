package com.nitsutech.poptube.player;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.source.SingleSampleMediaSource;

import com.nitsutech.poptube.extractor.StreamSelector;
import com.nitsutech.poptube.model.PlaybackInfo;
import com.nitsutech.poptube.model.SubtitleTrack;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;

/**
 * Builds Media3 {@link MediaSource} instances for adaptive video+audio merging, muxed fallback, HLS live, and subtitles.
 */
@OptIn(markerClass = UnstableApi.class)
public final class MediaSourceFactoryHelper {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final String VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    private static final String IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";

    private static volatile OkHttpClient sharedHttpClient;

    private MediaSourceFactoryHelper() {
    }

    static OkHttpClient getHttpClient() {
        if (sharedHttpClient == null) {
            synchronized (MediaSourceFactoryHelper.class) {
                if (sharedHttpClient == null) {
                    sharedHttpClient = new OkHttpClient.Builder()
                            .connectionPool(new ConnectionPool(12, 5, TimeUnit.MINUTES))
                            .retryOnConnectionFailure(true)
                            .connectTimeout(15, TimeUnit.SECONDS)
                            .readTimeout(30, TimeUnit.SECONDS)
                            .build();
                }
            }
        }
        return sharedHttpClient;
    }

    @NonNull
    public static DataSource.Factory createDataSourceFactory(@NonNull Context context, @Nullable String sampleUrl) {
        String ua = USER_AGENT;
        if (sampleUrl != null) {
            if (sampleUrl.contains("c=ANDROID_VR")) {
                ua = VR_USER_AGENT;
            } else if (sampleUrl.contains("c=IOS")) {
                ua = IOS_USER_AGENT;
            }
        }
        OkHttpDataSource.Factory httpFactory = new OkHttpDataSource.Factory(getHttpClient()).setUserAgent(ua);
        return new DefaultDataSource.Factory(context.getApplicationContext(), httpFactory);
    }

    @Nullable
    public static MediaSource buildMediaSource(
            @NonNull Context context,
            @NonNull PlaybackInfo info,
            @NonNull StreamSelector.SelectedStreams selected,
            @Nullable SubtitleTrack activeSubtitle
    ) {
        String sampleUrl = selected.video != null ? selected.video.getUrl()
                : (selected.audio != null ? selected.audio.getUrl() : info.getHlsUrl());
        DataSource.Factory dataSourceFactory = createDataSourceFactory(context, sampleUrl);

        if (info.isLive() && info.getHlsUrl() != null && !info.getHlsUrl().isEmpty()) {
            return new HlsMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(info.getHlsUrl()));
        }

        if (selected.video == null && selected.audio == null) {
            if (info.getDashMpdUrl() != null && !info.getDashMpdUrl().isEmpty()) {
                return new DashMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(info.getDashMpdUrl()));
            }
            if (info.getHlsUrl() != null && !info.getHlsUrl().isEmpty()) {
                return new HlsMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(info.getHlsUrl()));
            }
            return null;
        }

        List<MediaSource> sources = new ArrayList<>();
        ProgressiveMediaSource.Factory progressiveFactory = new ProgressiveMediaSource.Factory(dataSourceFactory);

        if (selected.video != null && selected.video.getUrl() != null) {
            sources.add(progressiveFactory.createMediaSource(MediaItem.fromUri(selected.video.getUrl())));
        }
        if (selected.requiresMerge && selected.audio != null && selected.audio.getUrl() != null) {
            sources.add(progressiveFactory.createMediaSource(MediaItem.fromUri(selected.audio.getUrl())));
        } else if (selected.video == null && selected.audio != null && selected.audio.getUrl() != null) {
            sources.add(progressiveFactory.createMediaSource(MediaItem.fromUri(selected.audio.getUrl())));
        }

        if (sources.isEmpty()) {
            return null;
        }

        if (activeSubtitle != null && activeSubtitle.getUrl() != null && !activeSubtitle.getUrl().isEmpty()) {
            String subUri = (activeSubtitle.getCachedLocalUri() != null && !activeSubtitle.getCachedLocalUri().isEmpty())
                    ? activeSubtitle.getCachedLocalUri()
                    : normalizeSubtitleUrl(activeSubtitle.getUrl());
            String mime = resolveSubtitleMime(subUri, activeSubtitle.getMimeType());
            MediaItem.SubtitleConfiguration subtitleConfig = new MediaItem.SubtitleConfiguration.Builder(
                    Uri.parse(subUri))
                    .setMimeType(mime)
                    .setLanguage(activeSubtitle.getLanguageCode())
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build();
            long durationUs = info.getDurationSeconds() > 0 ? info.getDurationSeconds() * 1_000_000L : C.TIME_UNSET;
            MediaSource subtitleSource = new SingleSampleMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(subtitleConfig, durationUs);
            sources.add(subtitleSource);
        }

        if (sources.size() == 1) {
            return sources.get(0);
        }
        return new MergingMediaSource(true, false, sources.toArray(new MediaSource[0]));
    }

    static String normalizeSubtitleUrl(@NonNull String rawUrl) {
        if (!rawUrl.contains("youtube.com/api/timedtext")) {
            return rawUrl;
        }
        if (rawUrl.contains("fmt=")) {
            return rawUrl.replaceAll("fmt=[^&]+", "fmt=vtt");
        }
        return rawUrl + (rawUrl.contains("?") ? "&fmt=vtt" : "?fmt=vtt");
    }

    private static String resolveSubtitleMime(@NonNull String url, @Nullable String rawMime) {
        if (url.contains("fmt=vtt") || url.endsWith(".vtt")) {
            return MimeTypes.TEXT_VTT;
        }
        if (rawMime != null) {
            String lower = rawMime.toLowerCase();
            if (lower.contains("vtt")) {
                return MimeTypes.TEXT_VTT;
            }
            if (lower.contains("ttml") || url.endsWith(".ttml")) {
                return MimeTypes.APPLICATION_TTML;
            }
            if (lower.contains("srt") || lower.contains("subrip")) {
                return MimeTypes.APPLICATION_SUBRIP;
            }
        }
        return MimeTypes.TEXT_VTT;
    }
}
