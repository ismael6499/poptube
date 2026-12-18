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
}
