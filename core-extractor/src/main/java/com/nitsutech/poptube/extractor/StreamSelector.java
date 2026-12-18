package com.nitsutech.poptube.extractor;

import com.nitsutech.poptube.model.PlaybackInfo;
import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.model.StreamVariant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Selects the optimal adaptive video and audio streams (or muxed fallback) based on user quality and codec preferences.
 */
public final class StreamSelector {

    private static volatile boolean hardwareAv1Supported = false;

    public static void setHardwareAv1Supported(boolean supported) {
        hardwareAv1Supported = supported;
    }

    public static boolean isHardwareAv1Supported() {
        return hardwareAv1Supported;
    }

    public static final class SelectedStreams {
        public final StreamVariant video;
        public final StreamVariant audio;
        public final boolean requiresMerge;

        public SelectedStreams(StreamVariant video, StreamVariant audio, boolean requiresMerge) {
            this.video = video;
            this.audio = audio;
            this.requiresMerge = requiresMerge;
        }
    }

    private StreamSelector() {
    }

    public static SelectedStreams selectAudioOnly(PlaybackInfo info) {
        return selectAudioOnly(info, null);
    }

    public static SelectedStreams selectAudioOnly(PlaybackInfo info, PlayerSettings settings) {
        if (info == null) {
            return new SelectedStreams(null, null, false);
        }
        StreamVariant bestAudio = selectBestAudio(info.getAudioStreams(), settings);
        if (bestAudio != null) {
            return new SelectedStreams(null, bestAudio, false);
        }
        StreamVariant fallback = selectHighestMuxed(info.getMuxedStreams());
        return new SelectedStreams(fallback, null, false);
    }

    public static SelectedStreams selectBest(PlaybackInfo info, PlayerSettings settings, StreamVariant explicitVideo) {
        return selectBest(info, settings, explicitVideo, null);
    }

    public static SelectedStreams selectBest(
            PlaybackInfo info,
            PlayerSettings settings,
            StreamVariant explicitVideo,
            StreamVariant explicitAudio
    ) {
        if (info == null) {
            return new SelectedStreams(null, null, false);
        }
        StreamVariant bestAudio = explicitAudio != null
                ? explicitAudio : selectBestAudio(info.getAudioStreams(), settings);
        StreamVariant chosenVideo = explicitVideo != null
                ? explicitVideo
                : selectBestVideo(info.getVideoOnlyStreams(), info.getMuxedStreams(), settings);

        if (chosenVideo == null) {
            return new SelectedStreams(null, bestAudio, false);
        }
        if (chosenVideo.isMuxed() && explicitAudio == null) {
            return new SelectedStreams(chosenVideo, null, false);
        }
        if (bestAudio != null) {
            return new SelectedStreams(chosenVideo, bestAudio, true);
        }
        StreamVariant muxedFallback = selectHighestMuxed(info.getMuxedStreams());
        return new SelectedStreams(muxedFallback != null ? muxedFallback : chosenVideo, null, false);
    }

    public static List<StreamVariant> getSelectableVideoQualities(PlaybackInfo info) {
        List<StreamVariant> all = new ArrayList<>();
        if (info == null) {
            return all;
        }
        if (info.getVideoOnlyStreams() != null) {
            all.addAll(info.getVideoOnlyStreams());
        }
        if (info.getMuxedStreams() != null) {
            for (StreamVariant muxed : info.getMuxedStreams()) {
                boolean hasMatchingHeight = false;
                for (StreamVariant v : all) {
                    if (v.getHeight() == muxed.getHeight() && v.getFps() == muxed.getFps()) {
                        hasMatchingHeight = true;
                        break;
                    }
                }
                if (!hasMatchingHeight) {
                    all.add(muxed);
                }
            }
        }
        Collections.sort(all, (a, b) -> {
            int heightCmp = Integer.compare(b.getHeight(), a.getHeight());
            if (heightCmp != 0) {
                return heightCmp;
            }
            int fpsCmp = Integer.compare(b.getFps(), a.getFps());
            if (fpsCmp != 0) {
                return fpsCmp;
            }
            return Integer.compare(b.getBitrate(), a.getBitrate());
        });
        return all;
    }

    public static StreamVariant selectBestAudio(List<StreamVariant> audioStreams) {
        return selectBestAudio(audioStreams, null);
    }

    public static StreamVariant selectBestAudio(List<StreamVariant> audioStreams, PlayerSettings settings) {
        if (audioStreams == null || audioStreams.isEmpty()) {
            return null;
        }
        final String prefLang = settings != null
                ? settings.getPreferredAudioLanguage().toLowerCase() : PlayerSettings.AUDIO_LANG_ORIGINAL;

        return Collections.max(audioStreams, (a, b) -> {
            int langCmp = Integer.compare(scoreAudioTrack(a, prefLang), scoreAudioTrack(b, prefLang));
            if (langCmp != 0) {
                return langCmp;
            }
            boolean aOpus = a.getCodec() != null && a.getCodec().toLowerCase().contains("opus");
            boolean bOpus = b.getCodec() != null && b.getCodec().toLowerCase().contains("opus");
            int bitrateCmp = Integer.compare(a.getBitrate(), b.getBitrate());
            if (Math.abs(a.getBitrate() - b.getBitrate()) < 20_000 && aOpus != bOpus) {
                return Boolean.compare(aOpus, bOpus);
            }
            return bitrateCmp;
        });
    }

    private static int scoreAudioTrack(StreamVariant sv, String prefLang) {
        String code = sv.getLanguageCode() != null ? sv.getLanguageCode().toLowerCase() : "";
        String name = sv.getLanguage() != null ? sv.getLanguage().toLowerCase() : "";
        if (!PlayerSettings.AUDIO_LANG_ORIGINAL.equals(prefLang)) {
            if (!code.isEmpty() && (code.equals(prefLang) || code.startsWith(prefLang))) {
                return 200 + (sv.isAudioOriginal() ? 10 : 0);
            }
            if (name.contains(prefLang)) {
                return 180;
            }
        }
        if (sv.isAudioOriginal()) {
            return 100;
        }
        if (sv.isAudioDefault()) {
            return 60;
        }
        if (name.isEmpty()) {
            return 40;
        }
        return 0;
    }

    public static List<StreamVariant> getSelectableAudioTracks(PlaybackInfo info) {
        List<StreamVariant> out = new ArrayList<>();
        if (info == null || info.getAudioStreams() == null) {
            return out;
        }
        // Keep highest bitrate representative per distinct audio track / language
        java.util.LinkedHashMap<String, StreamVariant> byTrack = new java.util.LinkedHashMap<>();
        for (StreamVariant sv : info.getAudioStreams()) {
            String key = (sv.getAudioTrackId() != null && !sv.getAudioTrackId().isEmpty())
                    ? sv.getAudioTrackId()
                    : (sv.getLanguage() != null && !sv.getLanguage().isEmpty() ? sv.getLanguage() : "original");
            StreamVariant prev = byTrack.get(key);
            if (prev == null || sv.getBitrate() > prev.getBitrate()) {
                byTrack.put(key, sv);
            }
        }
        out.addAll(byTrack.values());
        Collections.sort(out, (a, b) -> Boolean.compare(b.isAudioOriginal(), a.isAudioOriginal()));
        return out;
    }

    private static StreamVariant selectBestVideo(
            List<StreamVariant> videoOnly,
            List<StreamVariant> muxed,
            PlayerSettings settings
    ) {
        int maxHeight = settings != null ? settings.getPreferredMaxHeight() : 2160;
        String preferredCodec = settings != null ? settings.getPreferredCodec() : PlayerSettings.CODEC_AUTO;

        List<StreamVariant> candidates = new ArrayList<>();
        if (videoOnly != null) {
            candidates.addAll(videoOnly);
        }
        if (candidates.isEmpty() && muxed != null) {
            candidates.addAll(muxed);
        }
        if (candidates.isEmpty()) {
            return null;
        }

        List<StreamVariant> withinLimit = new ArrayList<>();
        for (StreamVariant v : candidates) {
            if (v.getHeight() <= maxHeight || v.getHeight() <= 0) {
                withinLimit.add(v);
            }
        }
        if (withinLimit.isEmpty()) {
            return Collections.min(candidates, (a, b) -> {
                int heightCmp = Integer.compare(a.getHeight(), b.getHeight());
                if (heightCmp != 0) {
                    return heightCmp;
                }
                int codecCmp = Integer.compare(codecRank(b.getCodec(), preferredCodec), codecRank(a.getCodec(), preferredCodec));
                if (codecCmp != 0) {
                    return codecCmp;
                }
                return Integer.compare(b.getBitrate(), a.getBitrate());
            });
        }

        return Collections.max(withinLimit, (a, b) -> {
            int heightCmp = Integer.compare(a.getHeight(), b.getHeight());
            if (heightCmp != 0) {
                return heightCmp;
            }
            int fpsCmp = Integer.compare(a.getFps(), b.getFps());
            if (fpsCmp != 0) {
                return fpsCmp;
            }
            int codecCmp = Integer.compare(codecRank(a.getCodec(), preferredCodec), codecRank(b.getCodec(), preferredCodec));
            if (codecCmp != 0) {
                return codecCmp;
            }
            return Integer.compare(a.getBitrate(), b.getBitrate());
        });
    }

    private static StreamVariant selectHighestMuxed(List<StreamVariant> muxed) {
        if (muxed == null || muxed.isEmpty()) {
            return null;
        }
        return Collections.max(muxed, Comparator.comparingInt(StreamVariant::getHeight)
                .thenComparingInt(StreamVariant::getBitrate));
    }

    private static int codecRank(String codec, String preferred) {
        String c = codec == null ? "" : codec.toLowerCase();
        String p = preferred == null ? PlayerSettings.CODEC_AUTO : preferred.toLowerCase();
        if (!PlayerSettings.CODEC_AUTO.equals(p) && c.contains(p)) {
            return 100;
        }
        if (c.contains("av01") || c.contains("av1")) {
            return hardwareAv1Supported ? 30 : 12;
        }
        if (c.contains("vp9") || c.contains("vp09")) {
            return hardwareAv1Supported ? 25 : 30;
        }
        if (c.contains("avc") || c.contains("h264")) {
            return 22;
        }
        return 10;
    }
}
