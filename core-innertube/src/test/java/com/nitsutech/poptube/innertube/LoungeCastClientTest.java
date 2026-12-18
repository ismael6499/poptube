package com.nitsutech.poptube.innertube;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

/**
 * Unit tests for YouTube Lounge API pairing code formatting and cast chunk command parsing.
 */
public class LoungeCastClientTest {

    @Test
    public void testPairingCodeFormatting() {
        LoungeCastClient.PairingSession s =
                new LoungeCastClient.PairingSession("screen1", "tok1", "123456789012");
        assertEquals("123 456 789 012", s.getFormattedPairingCode());
    }

    @Test
    public void testParseLoungeChunkCommands() {
        LoungeCastClient client = new LoungeCastClient();
        String chunk = "24\n[[1,[\"setPlaylist\",{\"videoId\":\"dQw4w9WgXcQ\"}]],[2,[\"seekTo\",{\"currentTime\":42.3}]],[3,[\"pause\",{}]]]";
        List<LoungeCastClient.LoungeCommand> cmds = client.parseLoungeChunk(chunk);
        assertEquals(3, cmds.size());
        assertEquals("setPlaylist", cmds.get(0).type);
        assertEquals("dQw4w9WgXcQ", cmds.get(0).videoId);
        assertEquals("seekTo", cmds.get(1).type);
        assertEquals(42L, cmds.get(1).seekSeconds);
        assertEquals("pause", cmds.get(2).type);
    }
}
