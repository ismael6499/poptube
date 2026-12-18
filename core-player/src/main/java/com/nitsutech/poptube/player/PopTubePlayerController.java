package com.nitsutech.poptube.player;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Looper;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.text.TextOutput;
import androidx.media3.exoplayer.text.TextRenderer;
import androidx.media3.ui.CaptionStyleCompat;
import androidx.media3.ui.PlayerView;

import com.nitsutech.poptube.extractor.StreamSelector;
import com.nitsutech.poptube.model.PlaybackInfo;
import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.model.StreamVariant;
import com.nitsutech.poptube.model.SubtitleTrack;

import java.util.ArrayList;

/**
 * Manages the active Media3 {@link ExoPlayer} instance, quality/speed switches, and playback callbacks.
 */
@OptIn(markerClass = UnstableApi.class)
public class PopTubePlayerController {

    public interface Callback {
        void onPlaybackStateChanged(int playbackState, boolean isPlaying);
        void onVideoSizeChanged(int width, int height);
        void onRenderedFirstFrame();
        void onPlayerError(@NonNull String message);
        void onMediaEnded();
    }

    private final Context context;
    private ExoPlayer exoPlayer;
    private final Player.Listener playerListener;
    private String activeBufferPreset = PlayerSettings.BUFFER_MEDIUM;
    private String activeDecoderMode = PlayerSettings.DECODER_AUTO;
    private Callback callback;
    private PlaybackInfo currentPlaybackInfo;
    private StreamSelector.SelectedStreams currentSelection;
    private SubtitleTrack currentSubtitle;
    private float currentSpeed = 1.0f;
    private boolean audioOnlyMode = false;
    private boolean loopingMode = false;

    public PopTubePlayerController(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.playerListener = new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (callback != null) {
                    callback.onPlaybackStateChanged(playbackState, exoPlayer.isPlaying());
                    if (playbackState == Player.STATE_ENDED) {
                        callback.onMediaEnded();
                    }
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (callback != null) {
                    callback.onPlaybackStateChanged(exoPlayer.getPlaybackState(), isPlaying);
                }
            }

            @Override
            public void onVideoSizeChanged(@NonNull VideoSize videoSize) {
                if (callback != null) {
                    callback.onVideoSizeChanged(videoSize.width, videoSize.height);
                }
            }

            @Override
            public void onRenderedFirstFrame() {
                if (callback != null) {
                    callback.onRenderedFirstFrame();
                }
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                android.util.Log.e("PopTubePlayer", "onPlayerError code=" + error.getErrorCodeName() + " msg=" + error.getMessage(), error);
                if (callback != null) {
                    Throwable cause = error.getCause();
                    String detail = cause != null && cause.getMessage() != null
                            ? (error.getMessage() + " (" + cause.getClass().getSimpleName() + ": " + cause.getMessage() + ")")
                            : (error.getMessage() != null ? error.getMessage() : "Playback error");
                    callback.onPlayerError(detail);
                }
            }
        };
        this.exoPlayer = buildExoPlayer(activeBufferPreset, activeDecoderMode);
    }

    private ExoPlayer buildExoPlayer(@NonNull String bufferPreset, @NonNull String decoderMode) {
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build();
        DefaultLoadControl loadControl = buildLoadControl(bufferPreset);
        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(this.context) {
            @Override
            protected void buildTextRenderers(
                    @NonNull Context context,
                    @NonNull TextOutput output,
                    @NonNull Looper outputLooper,
                    int extensionRendererMode,
                    @NonNull ArrayList<Renderer> out
            ) {
                super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out);
                for (Renderer renderer : out) {
                    if (renderer instanceof TextRenderer) {
                        ((TextRenderer) renderer).experimentalSetLegacyDecodingEnabled(true);
                    }
                }
            }
        }.setMediaCodecSelector(buildCodecSelector(decoderMode));
        ExoPlayer player = new ExoPlayer.Builder(this.context, renderersFactory)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build();
        player.addListener(playerListener);
        return player;
    }

    private static MediaCodecSelector buildCodecSelector(@NonNull String decoderMode) {
        if (PlayerSettings.DECODER_AUTO.equals(decoderMode)) {
            return MediaCodecSelector.DEFAULT;
        }
        return (mimeType, requiresSecureDecoder, requiresTunnelingDecoder) -> {
            java.util.List<MediaCodecInfo> base = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType, requiresSecureDecoder, requiresTunnelingDecoder);
            if (mimeType == null || !mimeType.startsWith("video/") || base.isEmpty()) {
                return base;
            }
            java.util.List<MediaCodecInfo> preferred = new java.util.ArrayList<>();
            java.util.List<MediaCodecInfo> fallback = new java.util.ArrayList<>();
            boolean wantSoftware = PlayerSettings.DECODER_SOFTWARE.equals(decoderMode);
            for (MediaCodecInfo info : base) {
                if (info.softwareOnly == wantSoftware) {
                    preferred.add(info);
                } else {
                    fallback.add(info);
                }
            }
            if (preferred.isEmpty()) {
                return base;
            }
            java.util.List<MediaCodecInfo> combined = new java.util.ArrayList<>(preferred);
            combined.addAll(fallback);
            return combined;
        };
    }

    private static DefaultLoadControl buildLoadControl(@NonNull String preset) {
        int minMs;
        int maxMs;
        int startMs;
        int rebufferMs;
        switch (preset) {
            case PlayerSettings.BUFFER_LOW:
                minMs = 6_000;
                maxMs = 15_000;
                startMs = 1_500;
                rebufferMs = 3_000;
                break;
            case PlayerSettings.BUFFER_HIGH:
                minMs = 25_000;
                maxMs = 60_000;
                startMs = 3_000;
                rebufferMs = 6_000;
                break;
            case PlayerSettings.BUFFER_VERY_HIGH:
                minMs = 45_000;
                maxMs = 120_000;
                startMs = 4_000;
                rebufferMs = 8_000;
                break;
            case PlayerSettings.BUFFER_MEDIUM:
            default:
                minMs = 20_000;
                maxMs = 45_000;
                startMs = 2_000;
                rebufferMs = 4_000;
                break;
        }
        return new DefaultLoadControl.Builder()
                .setBufferDurationsMs(minMs, maxMs, startMs, rebufferMs)
                .setBackBuffer(8_000, true)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build();
    }

    public boolean ensureBufferPreset(@NonNull String preset) {
        return ensurePlaybackEngine(preset, activeDecoderMode);
    }

    public boolean ensurePlaybackEngine(@NonNull String bufferPreset, @NonNull String decoderMode) {
        if (activeBufferPreset.equals(bufferPreset) && activeDecoderMode.equals(decoderMode)) {
            return false;
        }
        activeBufferPreset = bufferPreset;
        activeDecoderMode = decoderMode;
        if (exoPlayer != null) {
            exoPlayer.removeListener(playerListener);
            exoPlayer.release();
        }
        exoPlayer = buildExoPlayer(bufferPreset, decoderMode);
        return true;
    }

    public void setCallback(@Nullable Callback callback) {
        this.callback = callback;
    }

    @NonNull
    public ExoPlayer getExoPlayer() {
        return exoPlayer;
    }

    public boolean play(
            @NonNull PlaybackInfo info,
            @NonNull PlayerSettings settings,
            @Nullable StreamVariant explicitQuality,
            @Nullable SubtitleTrack subtitle,
            long startPositionMs
    ) {
        return play(info, settings, explicitQuality, subtitle, startPositionMs, false);
    }

    public boolean play(
            @NonNull PlaybackInfo info,
            @NonNull PlayerSettings settings,
            @Nullable StreamVariant explicitQuality,
            @Nullable SubtitleTrack subtitle,
            long startPositionMs,
            boolean audioOnly
    ) {
        return play(info, settings, explicitQuality, null, subtitle, startPositionMs, audioOnly);
    }

    public boolean play(
            @NonNull PlaybackInfo info,
            @NonNull PlayerSettings settings,
            @Nullable StreamVariant explicitQuality,
            @Nullable StreamVariant explicitAudio,
            @Nullable SubtitleTrack subtitle,
            long startPositionMs,
            boolean audioOnly
    ) {
        ensurePlaybackEngine(settings.getVideoBufferPreset(), settings.getDecoderMode());
        this.currentPlaybackInfo = info;
        this.currentSubtitle = subtitle;
        this.currentSpeed = settings.getDefaultSpeed();
        this.audioOnlyMode = audioOnly;
        this.currentSelection = audioOnly
                ? StreamSelector.selectAudioOnly(info, settings)
                : StreamSelector.selectBest(info, settings, explicitQuality, explicitAudio);

        MediaSource source = MediaSourceFactoryHelper.buildMediaSource(context, info, currentSelection, subtitle);
        if (source == null) {
            return false;
        }
        exoPlayer.setMediaSource(source);
        exoPlayer.setTrackSelectionParameters(exoPlayer.getTrackSelectionParameters()
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitle == null)
                .build());
        exoPlayer.setPlaybackParameters(new PlaybackParameters(currentSpeed));
        exoPlayer.setRepeatMode(loopingMode ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        if (startPositionMs > 0) {
            exoPlayer.seekTo(startPositionMs);
        }
        exoPlayer.prepare();
        exoPlayer.setPlayWhenReady(true);
        return true;
    }

    public void setLooping(boolean loop) {
        this.loopingMode = loop;
        exoPlayer.setRepeatMode(loop ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
    }

    public boolean isAudioOnlyMode() {
        return audioOnlyMode;
    }

    public boolean switchQuality(@NonNull StreamVariant variant, @NonNull PlayerSettings settings) {
        if (currentPlaybackInfo == null) {
            return false;
        }
        long pos = Math.max(0L, exoPlayer.getCurrentPosition());
        boolean wasPlaying = exoPlayer.getPlayWhenReady() || exoPlayer.isPlaying();
        StreamVariant curAudio = currentSelection != null ? currentSelection.audio : null;
        boolean ok = play(currentPlaybackInfo, settings, variant, curAudio, currentSubtitle, pos, audioOnlyMode);
        if (ok) {
            exoPlayer.setPlayWhenReady(wasPlaying);
        }
        return ok;
    }

    public boolean switchAudioTrack(@NonNull StreamVariant audioVariant, @NonNull PlayerSettings settings) {
        if (currentPlaybackInfo == null) {
            return false;
        }
        long pos = Math.max(0L, exoPlayer.getCurrentPosition());
        boolean wasPlaying = exoPlayer.getPlayWhenReady() || exoPlayer.isPlaying();
        StreamVariant curVideo = currentSelection != null ? currentSelection.video : null;
        boolean ok = play(currentPlaybackInfo, settings, curVideo, audioVariant, currentSubtitle, pos, audioOnlyMode);
        if (ok) {
            exoPlayer.setPlayWhenReady(wasPlaying);
        }
        return ok;
    }

    public boolean switchSubtitle(@Nullable SubtitleTrack subtitle, @NonNull PlayerSettings settings) {
        if (currentPlaybackInfo == null) {
            return false;
        }
        long pos = Math.max(0L, exoPlayer.getCurrentPosition());
        boolean wasPlaying = exoPlayer.getPlayWhenReady() || exoPlayer.isPlaying();
        StreamVariant currentVideo = currentSelection != null ? currentSelection.video : null;
        StreamVariant currentAudio = currentSelection != null ? currentSelection.audio : null;
        boolean ok = play(currentPlaybackInfo, settings, currentVideo, currentAudio, subtitle, pos, audioOnlyMode);
        if (ok) {
            exoPlayer.setPlayWhenReady(wasPlaying);
        }
        return ok;
    }

    public boolean togglePlayPause() {
        if (exoPlayer.isPlaying()) {
            exoPlayer.pause();
            return false;
        } else {
            exoPlayer.play();
            return true;
        }
    }

    public void seekBySeconds(int deltaSeconds) {
        long duration = exoPlayer.getDuration();
        long target = exoPlayer.getCurrentPosition() + (deltaSeconds * 1000L);
        if (target < 0) {
            target = 0;
        }
        if (duration > 0 && target > duration) {
            target = duration;
        }
        exoPlayer.seekTo(target);
    }

    public void seekToMs(long positionMs) {
        exoPlayer.seekTo(Math.max(0L, positionMs));
    }

    public void setSpeed(float speed) {
        this.currentSpeed = speed;
        exoPlayer.setPlaybackParameters(new PlaybackParameters(speed));
    }

    public void applySubtitleStyle(@Nullable PlayerView playerView, @NonNull PlayerSettings settings) {
        if (playerView == null || playerView.getSubtitleView() == null) {
            return;
        }
        int baseText = settings.getSubtitleTextColor();
        int textColor = Color.argb(
                settings.getSubtitleTextAlpha(),
                Color.red(baseText),
                Color.green(baseText),
                Color.blue(baseText));
        int baseBg = settings.getSubtitleBgColor();
        int bgColor = Color.argb(
                settings.getSubtitleBgAlpha(),
                Color.red(baseBg),
                Color.green(baseBg),
                Color.blue(baseBg));
        int edgeType = resolveEdgeType(settings.getSubtitleEdgeStyle());
        Typeface typeface = resolveSubtitleTypeface(settings.getSubtitleFontFamily());
        CaptionStyleCompat style = new CaptionStyleCompat(
                textColor,
                bgColor,
                Color.TRANSPARENT,
                edgeType,
                settings.getSubtitleEdgeColor(),
                typeface);
        playerView.getSubtitleView().setApplyEmbeddedStyles(false);
        playerView.getSubtitleView().setStyle(style);
        playerView.getSubtitleView().setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, settings.getSubtitleFontSizeSp());
        playerView.getSubtitleView().setBottomPaddingFraction(settings.getSubtitleBottomPaddingFraction());
    }

    private static int resolveEdgeType(String edgeStyle) {
        if (PlayerSettings.SUB_EDGE_NONE.equals(edgeStyle)) {
            return CaptionStyleCompat.EDGE_TYPE_NONE;
        }
        if (PlayerSettings.SUB_EDGE_OUTLINE.equals(edgeStyle)) {
            return CaptionStyleCompat.EDGE_TYPE_OUTLINE;
        }
        if (PlayerSettings.SUB_EDGE_RAISED.equals(edgeStyle)) {
            return CaptionStyleCompat.EDGE_TYPE_RAISED;
        }
        if (PlayerSettings.SUB_EDGE_DEPRESSED.equals(edgeStyle)) {
            return CaptionStyleCompat.EDGE_TYPE_DEPRESSED;
        }
        return CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW;
    }

    private static Typeface resolveSubtitleTypeface(String fontFamily) {
        if (PlayerSettings.SUB_FONT_SANS.equals(fontFamily)) {
            return Typeface.SANS_SERIF;
        }
        if (PlayerSettings.SUB_FONT_SERIF.equals(fontFamily)) {
            return Typeface.SERIF;
        }
        if (PlayerSettings.SUB_FONT_SERIF_BOLD.equals(fontFamily)) {
            return Typeface.create(Typeface.SERIF, Typeface.BOLD);
        }
        if (PlayerSettings.SUB_FONT_MONO.equals(fontFamily)) {
            return Typeface.MONOSPACE;
        }
        if (PlayerSettings.SUB_FONT_CASUAL.equals(fontFamily)) {
            return Typeface.create("casual", Typeface.NORMAL);
        }
        return Typeface.DEFAULT_BOLD;
    }

    public float getCurrentSpeed() {
        return currentSpeed;
    }

    @Nullable
    public PlaybackInfo getCurrentPlaybackInfo() {
        return currentPlaybackInfo;
    }

    @Nullable
    public StreamSelector.SelectedStreams getCurrentSelection() {
        return currentSelection;
    }

    @Nullable
    public SubtitleTrack getCurrentSubtitle() {
        return currentSubtitle;
    }

    public void pause() {
        exoPlayer.pause();
    }

    public void resume() {
        exoPlayer.play();
    }

    public void clearCurrentPlayback() {
        exoPlayer.stop();
        exoPlayer.clearMediaItems();
        this.currentPlaybackInfo = null;
        this.currentSelection = null;
        this.currentSubtitle = null;
    }

    public void release() {
        exoPlayer.release();
    }
}
