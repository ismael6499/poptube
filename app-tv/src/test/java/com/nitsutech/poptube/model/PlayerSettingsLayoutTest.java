package com.nitsutech.poptube.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlayerSettingsLayoutTest {

    @Test
    public void defaultLayoutHasFullUsefulButtonSetWithoutHidingAny() {
        PlayerSettings settings = new PlayerSettings();
        assertTrue(settings.getOsdLeftButtons().contains("media_mode"));
        assertTrue(settings.getOsdLeftButtons().contains("subscribe"));
        assertTrue(settings.getOsdLeftButtons().contains("description"));
        assertTrue(settings.getOsdLeftButtons().contains("audio_lang"));
        assertTrue(settings.getOsdRightButtons().contains("like"));
        assertTrue(settings.getOsdRightButtons().contains("comments"));
        assertTrue(settings.getOsdRightButtons().contains("quality"));
        assertTrue(settings.getOsdRightButtons().contains("autoplay"));
        assertTrue(settings.getOsdRightButtons().contains("more"));
        assertFalse(settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_ROW));
        assertTrue(settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_MUSIC));
        assertTrue(settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_ROW_MIX));
        assertTrue(settings.getOsdHiddenButtons().contains("speed"));
        assertTrue(settings.getOsdHiddenButtons().contains("sleep"));
        assertTrue(settings.getOsdHiddenButtons().contains("screen_off"));
        assertTrue(settings.getOsdHiddenButtons().contains("stats"));
    }

    @Test
    public void cyclesZonesAndMovesButtonsCleanly() {
        PlayerSettings settings = new PlayerSettings();
        assertEquals(PlayerSettings.ZONE_LEFT, settings.getOsdButtonZone("queue"));

        settings.cycleOsdButtonZone("queue");
        assertEquals(PlayerSettings.ZONE_RIGHT, settings.getOsdButtonZone("queue"));
        assertFalse(settings.getOsdLeftButtons().contains("queue"));

        settings.cycleOsdButtonZone("queue");
        assertEquals(PlayerSettings.ZONE_HIDDEN, settings.getOsdButtonZone("queue"));

        settings.cycleOsdButtonZone("queue");
        assertEquals(PlayerSettings.ZONE_LEFT, settings.getOsdButtonZone("queue"));

        int before = settings.getOsdButtonIndexInZone("queue");
        assertTrue(settings.moveOsdButton("queue", -1));
        assertEquals(before - 1, settings.getOsdButtonIndexInZone("queue"));

        settings.resetOsdLayoutDefaults();
        assertEquals(1, settings.getOsdButtonIndexInZone("queue"));
    }

    @Test
    public void remembersPerChannelSubtitlesAndReordersRail() {
        PlayerSettings settings = new PlayerSettings();
        settings.setChannelSubtitlePref("UC_MrBeast2", true, "es");
        PlayerSettings.ChannelSubtitlePref pref = settings.getChannelSubtitlePref("UC_MrBeast2");
        assertTrue(pref.enabled);
        assertEquals("es", pref.languageCode);

        int homeIdx = settings.getRailSectionOrder().indexOf("home");
        assertTrue(settings.moveRailSection("shorts", -1));
        assertEquals(homeIdx, settings.getRailSectionOrder().indexOf("shorts"));
    }
}
