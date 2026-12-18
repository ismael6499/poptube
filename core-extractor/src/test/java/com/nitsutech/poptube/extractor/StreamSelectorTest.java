package com.nitsutech.poptube.extractor;

import com.nitsutech.poptube.model.PlaybackInfo;
import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.model.StreamVariant;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class StreamSelectorTest {

    @Test
    public void respectsMaxHeightAndCodecPreference() {
        PlaybackInfo info = new PlaybackInfo();
        StreamVariant v2160Av1 = video(2160, 60, "av1", 12_000_000, true, 399);
        StreamVariant v1080Av1 = video(1080, 60, "av1", 3_500_000, true, 399);
        StreamVariant v1080Vp9 = video(1080, 60, "vp9", 4_000_000, true, 303);
        info.setVideoOnlyStreams(Arrays.asList(v2160Av1, v1080Av1, v1080Vp9));

        StreamVariant opus = audio("opus", 160_000, 251);
        StreamVariant aac = audio("aac", 128_000, 140);
        info.setAudioStreams(Arrays.asList(aac, opus));

        PlayerSettings settings = new PlayerSettings();
        settings.setPreferredMaxHeight(1080);
        settings.setPreferredCodec(PlayerSettings.CODEC_VP9);

        StreamSelector.SelectedStreams selected = StreamSelector.selectBest(info, settings, null);
        assertNotNull(selected.video);
        assertNotNull(selected.audio);
        assertTrue(selected.requiresMerge);
        assertEquals(1080, selected.video.getHeight());
        assertEquals("vp9", selected.video.getCodec());
        assertEquals(251, selected.audio.getItag());
    }

    @Test
    public void fallsBackToMuxedWhenNoVideoOnlyOrAudioStreams() {
        PlaybackInfo info = new PlaybackInfo();
        StreamVariant muxed720 = video(720, 30, "h264", 1_500_000, false, 22);
        info.setMuxedStreams(List.of(muxed720));

        StreamSelector.SelectedStreams selected = StreamSelector.selectBest(info, new PlayerSettings(), null);
        assertNotNull(selected.video);
        assertFalse(selected.requiresMerge);
        assertEquals(720, selected.video.getHeight());
    }

    @Test
    public void prefersOriginalAudioOverEqualBitrateDubs() {
        PlaybackInfo info = new PlaybackInfo();
        StreamVariant v1080 = video(1080, 60, "vp9", 4_000_000, true, 303);
        info.setVideoOnlyStreams(List.of(v1080));

        StreamVariant arabic = audioWithLang("opus", 160_000, 251, "ar", "Arabic", false, false);
        StreamVariant original = audioWithLang("opus", 160_000, 251, "en", "English (original)", true, true);
        StreamVariant spanish = audioWithLang("opus", 160_000, 251, "es", "Spanish", false, false);
        info.setAudioStreams(Arrays.asList(arabic, spanish, original));

        PlayerSettings settings = new PlayerSettings();
        settings.setPreferredAudioLanguage(PlayerSettings.AUDIO_LANG_ORIGINAL);

        StreamSelector.SelectedStreams selected = StreamSelector.selectBest(info, settings, null);
        assertNotNull(selected.audio);
        assertEquals("en", selected.audio.getLanguageCode());
        assertTrue(selected.audio.isAudioOriginal());
    }

    @Test
    public void prefersConfiguredAudioLanguageWhenSet() {
        PlaybackInfo info = new PlaybackInfo();
        info.setVideoOnlyStreams(List.of(video(1080, 60, "vp9", 4_000_000, true, 303)));

        StreamVariant original = audioWithLang("opus", 160_000, 251, "en", "English (original)", true, true);
        StreamVariant spanish = audioWithLang("opus", 160_000, 251, "es", "Spanish (Mexico)", false, false);
        info.setAudioStreams(Arrays.asList(original, spanish));

        PlayerSettings settings = new PlayerSettings();
        settings.setPreferredAudioLanguage("es");

        StreamSelector.SelectedStreams selected = StreamSelector.selectBest(info, settings, null);
        assertNotNull(selected.audio);
        assertEquals("es", selected.audio.getLanguageCode());
    }

    @Test
    public void displayLabelNeverDuplicatesFps() {
        StreamVariant v = video(1080, 60, "vp9", 4_000_000, true, 303);
        v.setResolution("1080p60");
        assertEquals("1080p60 \u00B7 VP9", v.getDisplayLabel());

        StreamVariant vNoFpsSuffix = video(1080, 60, "av1", 3_500_000, true, 399);
        assertEquals("1080p60 \u00B7 AV1", vNoFpsSuffix.getDisplayLabel());
    }

    @Test
    public void prefersVp9OverAv1InAutoWhenHardwareAv1IsAbsent() {
        PlaybackInfo info = new PlaybackInfo();
        StreamVariant v1080Av1 = video(1080, 60, "av1", 4_500_000, true, 399);
        StreamVariant v1080Vp9 = video(1080, 60, "vp9", 4_000_000, true, 303);
        info.setVideoOnlyStreams(Arrays.asList(v1080Av1, v1080Vp9));
        info.setAudioStreams(List.of(audio("opus", 160_000, 251)));

        PlayerSettings settings = new PlayerSettings();
        settings.setPreferredCodec(PlayerSettings.CODEC_AUTO);

        boolean prev = StreamSelector.isHardwareAv1Supported();
        try {
            StreamSelector.setHardwareAv1Supported(false);
            StreamSelector.SelectedStreams chromecastSel = StreamSelector.selectBest(info, settings, null);
            assertEquals("vp9", chromecastSel.video.getCodec());

            StreamSelector.setHardwareAv1Supported(true);
            StreamSelector.SelectedStreams hwAv1Sel = StreamSelector.selectBest(info, settings, null);
            assertEquals("av1", hwAv1Sel.video.getCodec());
        } finally {
            StreamSelector.setHardwareAv1Supported(prev);
        }
    }

    @Test
    public void capsQualityAtPreferredLimitAndFallsBackDownTo720pOrNearestHigher() {
        PlaybackInfo info4k = new PlaybackInfo();
        info4k.setVideoOnlyStreams(Arrays.asList(
                video(2160, 60, "vp9", 14_000_000, true, 315),
                video(1080, 60, "vp9", 4_000_000, true, 303),
                video(720, 60, "vp9", 2_200_000, true, 302)
        ));
        info4k.setAudioStreams(List.of(audio("opus", 160_000, 251)));

        PlayerSettings s1080 = new PlayerSettings();
        s1080.setPreferredMaxHeight(1080);
        assertEquals(1080, StreamSelector.selectBest(info4k, s1080, null).video.getHeight());

        PlaybackInfo only720 = new PlaybackInfo();
        only720.setVideoOnlyStreams(List.of(video(720, 60, "vp9", 2_200_000, true, 302)));
        only720.setAudioStreams(List.of(audio("opus", 160_000, 251)));
        assertEquals(720, StreamSelector.selectBest(only720, s1080, null).video.getHeight());

        PlayerSettings s480 = new PlayerSettings();
        s480.setPreferredMaxHeight(480);
        assertEquals(720, StreamSelector.selectBest(info4k, s480, null).video.getHeight());
    }

    private static StreamVariant video(int height, int fps, String codec, int bitrate, boolean videoOnly, int itag) {
        StreamVariant v = new StreamVariant();
        v.setUrl("https://example.com/v/" + itag);
        v.setHeight(height);
        v.setResolution(height + "p");
        v.setFps(fps);
        v.setCodec(codec);
        v.setBitrate(bitrate);
        v.setVideoOnly(videoOnly);
        v.setMuxed(!videoOnly);
        v.setItag(itag);
        return v;
    }

    private static StreamVariant audio(String codec, int bitrate, int itag) {
        StreamVariant a = new StreamVariant();
        a.setUrl("https://example.com/a/" + itag);
        a.setCodec(codec);
        a.setBitrate(bitrate);
        a.setAudioOnly(true);
        a.setItag(itag);
        return a;
    }

    private static StreamVariant audioWithLang(String codec, int bitrate, int itag,
                                               String langCode, String label,
                                               boolean isOriginal, boolean isDefault) {
        StreamVariant a = audio(codec, bitrate, itag);
        a.setLanguageCode(langCode);
        a.setResolution(label);
        a.setAudioOriginal(isOriginal);
        a.setAudioDefault(isDefault);
        return a;
    }
}
