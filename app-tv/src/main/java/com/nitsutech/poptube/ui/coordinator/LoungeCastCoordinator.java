package com.nitsutech.poptube.ui.coordinator;

import android.os.Handler;

import androidx.annotation.NonNull;

import com.nitsutech.poptube.innertube.LoungeCastClient;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Manages YouTube TV "Link with TV code" pairing and background Lounge command listening.
 */
public class LoungeCastCoordinator {

    public interface CastListener {
        void onPairingCodeReady(String formattedCode);
        void onCastPlayVideo(String videoId);
        void onCastPlayPause(boolean play);
        void onCastSeekSeconds(long seconds);
    }

    private final LoungeCastClient client = new LoungeCastClient();
    private final OkHttpClient streamClient = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();
    private final ExecutorService executor;
    private final Handler mainHandler;
    private final CastListener listener;

    private String currentPairingCode = "";
    private volatile boolean running = false;

    public LoungeCastCoordinator(
            @NonNull ExecutorService executor,
            @NonNull Handler mainHandler,
            @NonNull CastListener listener
    ) {
        this.executor = executor;
        this.mainHandler = mainHandler;
        this.listener = listener;
    }

    public String getCurrentPairingCode() {
        return currentPairingCode;
    }

    public void startPairingAndListen() {
        if (running) {
            if (!currentPairingCode.isEmpty()) {
                listener.onPairingCodeReady(currentPairingCode);
            }
            return;
        }
        running = true;
        executor.execute(() -> {
            try {
                LoungeCastClient.PairingSession session = client.createPairingSession("PopTube TV");
                currentPairingCode = session.getFormattedPairingCode();
                mainHandler.post(() -> listener.onPairingCodeReady(currentPairingCode));

                while (running && session.loungeToken != null && !session.loungeToken.isEmpty()) {
                    Request bindReq = new Request.Builder()
                            .url(client.openBindUrl(session))
                            .build();
                    try (Response res = streamClient.newCall(bindReq).execute()) {
                        ResponseBody body = res.body();
                        if (!res.isSuccessful() || body == null) {
                            Thread.sleep(4000);
                            continue;
                        }
                        BufferedReader reader = new BufferedReader(new InputStreamReader(body.byteStream()));
                        StringBuilder chunk = new StringBuilder();
                        String line;
                        while (running && (line = reader.readLine()) != null) {
                            chunk.append(line).append('\n');
                            if (line.contains("]]")) {
                                List<LoungeCastClient.LoungeCommand> cmds = client.parseLoungeChunk(chunk.toString());
                                chunk.setLength(0);
                                dispatchCommands(cmds);
                            }
                        }
                    } catch (Exception ignored) {
                        if (!running) {
                            break;
                        }
                        try {
                            Thread.sleep(5000);
                        } catch (InterruptedException ie) {
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
                running = false;
            }
        });
    }

    public void stop() {
        running = false;
    }

    private void dispatchCommands(List<LoungeCastClient.LoungeCommand> cmds) {
        if (cmds.isEmpty()) {
            return;
        }
        mainHandler.post(() -> {
            for (LoungeCastClient.LoungeCommand c : cmds) {
                if ("setPlaylist".equals(c.type) && !c.videoId.isEmpty()) {
                    listener.onCastPlayVideo(c.videoId);
                } else if ("play".equals(c.type)) {
                    listener.onCastPlayPause(true);
                } else if ("pause".equals(c.type)) {
                    listener.onCastPlayPause(false);
                } else if ("seekTo".equals(c.type)) {
                    listener.onCastSeekSeconds(c.seekSeconds);
                }
            }
        });
    }
}
