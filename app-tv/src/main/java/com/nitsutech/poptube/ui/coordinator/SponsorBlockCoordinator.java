package com.nitsutech.poptube.ui.coordinator;

import android.content.Context;
import android.os.Handler;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.model.SponsorSegment;
import com.nitsutech.poptube.player.PopTubePlayerController;
import com.nitsutech.poptube.player.SponsorBarOverlayView;
import com.nitsutech.poptube.player.SponsorBlockClient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

/**
 * Coordinates SponsorBlock segment loading, timeline rendering, auto-skipping, and manual Skip button prompts.
 */
public class SponsorBlockCoordinator {

    private final Context context;
    private final SponsorBlockClient client = new SponsorBlockClient();
    private final ExecutorService executor;
    private final Handler mainHandler;
    private final SponsorBarOverlayView barOverlayView;
    private final Button skipButton;
    private final PopTubePlayerController playerController;

    private String activeVideoId = "";
    private List<SponsorSegment> segments = new ArrayList<>();
    private final Set<String> handledUuids = new HashSet<>();
    private SponsorSegment currentPromptSegment;

    public SponsorBlockCoordinator(
            @NonNull Context context,
            @NonNull ExecutorService executor,
            @NonNull Handler mainHandler,
            @NonNull SponsorBarOverlayView barOverlayView,
            @NonNull Button skipButton,
            @NonNull PopTubePlayerController playerController
    ) {
        this.context = context;
        this.executor = executor;
        this.mainHandler = mainHandler;
        this.barOverlayView = barOverlayView;
        this.skipButton = skipButton;
        this.playerController = playerController;

        this.skipButton.setOnClickListener(v -> skipActiveSegment());
    }

    public void loadForVideo(@Nullable String videoId, @NonNull PlayerSettings settings) {
        this.activeVideoId = videoId == null ? "" : videoId;
        this.segments = new ArrayList<>();
        this.handledUuids.clear();
        this.currentPromptSegment = null;
        barOverlayView.setSegments(null, 0L);
        skipButton.setVisibility(View.GONE);

        if (activeVideoId.isEmpty() || !settings.isAnySponsorCategoryEnabled()) {
            return;
        }
        final String requestedId = activeVideoId;
        executor.execute(() -> {
            List<SponsorSegment> fetched = client.fetchSegments(requestedId, settings);
            mainHandler.post(() -> {
                if (!requestedId.equals(activeVideoId)) {
                    return;
                }
                this.segments = fetched;
                long dur = Math.max(0L, playerController.getExoPlayer().getDuration());
                barOverlayView.setSegments(fetched, dur);
            });
        });
    }

    public void onPlaybackTick(long positionMs, long durationMs, @NonNull PlayerSettings settings) {
        if (durationMs > 0L) {
            barOverlayView.setDurationMs(durationMs);
        }
        if (segments.isEmpty()) {
            skipButton.setVisibility(View.GONE);
            return;
        }
        SponsorSegment matched = null;
        for (SponsorSegment s : segments) {
            if (s.containsPosition(positionMs)) {
                matched = s;
                break;
            }
        }
        if (matched == null) {
            currentPromptSegment = null;
            skipButton.setVisibility(View.GONE);
            return;
        }
        PlayerSettings.SponsorAction action = settings.getSponsorAction(matched.getCategory());
        if (action == PlayerSettings.SponsorAction.OFF
                || action == PlayerSettings.SponsorAction.HIGHLIGHT_ONLY) {
            currentPromptSegment = null;
            skipButton.setVisibility(View.GONE);
            return;
        }
        if (action == PlayerSettings.SponsorAction.AUTO_SKIP) {
            skipButton.setVisibility(View.GONE);
            if (!handledUuids.contains(matched.getUuid())) {
                handledUuids.add(matched.getUuid());
                playerController.seekToMs(matched.getEndMs());
                Toast.makeText(context,
                        context.getString(R.string.sb_auto_skipped, categoryLabel(matched.getCategory())),
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }
        // SKIP_BUTTON mode
        currentPromptSegment = matched;
        skipButton.setText(context.getString(R.string.sb_skip_button_fmt, categoryLabel(matched.getCategory())));
        if (skipButton.getVisibility() != View.VISIBLE) {
            skipButton.setVisibility(View.VISIBLE);
        }
    }

    public void skipActiveSegment() {
        if (currentPromptSegment != null) {
            handledUuids.add(currentPromptSegment.getUuid());
            playerController.seekToMs(currentPromptSegment.getEndMs());
            currentPromptSegment = null;
            skipButton.setVisibility(View.GONE);
        }
    }

    public void clear() {
        activeVideoId = "";
        segments = new ArrayList<>();
        handledUuids.clear();
        currentPromptSegment = null;
        barOverlayView.setSegments(null, 0L);
        skipButton.setVisibility(View.GONE);
    }

    private String categoryLabel(String category) {
        if (category == null) {
            return context.getString(R.string.sb_cat_sponsor);
        }
        switch (category) {
            case "music_offtopic":
                return context.getString(R.string.sb_cat_music_offtopic);
            case "intro":
                return context.getString(R.string.sb_cat_intro);
            case "outro":
                return context.getString(R.string.sb_cat_outro);
            case "selfpromo":
                return context.getString(R.string.sb_cat_selfpromo);
            case "interaction":
                return context.getString(R.string.sb_cat_interaction);
            case "preview":
                return context.getString(R.string.sb_cat_preview);
            case "filler":
                return context.getString(R.string.sb_cat_filler);
            case "sponsor":
            default:
                return context.getString(R.string.sb_cat_sponsor);
        }
    }
}
