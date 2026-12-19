package com.nitsutech.poptube.ui.coordinator;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.PlayerSettings;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dynamically populates, orders, scales, and shows/hides player OSD action buttons
 * inside the left and right pill groups based on persisted user preferences.
 */
public class OsdLayoutCoordinator {

    public static final class ContextState {
        public boolean signedIn;
        public boolean isMusicContext;
        public boolean hasLyrics;
        public boolean hasChapters;
        public boolean hasSubtitles;
    }

    private final Context context;
    private final LinearLayout leftGroup;
    private final LinearLayout rightGroup;
    private final ImageButton prevBtn;
    private final ImageButton playPauseBtn;
    private final ImageButton nextBtn;
    private final Map<String, ImageButton> buttonMap = new HashMap<>();

    public OsdLayoutCoordinator(
            @NonNull Context context,
            @NonNull LinearLayout leftGroup,
            @NonNull LinearLayout rightGroup,
            @NonNull ImageButton prevBtn,
            @NonNull ImageButton playPauseBtn,
            @NonNull ImageButton nextBtn,
            @NonNull Map<String, ImageButton> buttonMap
    ) {
        this.context = context;
        this.leftGroup = leftGroup;
        this.rightGroup = rightGroup;
        this.prevBtn = prevBtn;
        this.playPauseBtn = playPauseBtn;
        this.nextBtn = nextBtn;
        this.buttonMap.putAll(buttonMap);
    }

    public void applyLayout(@NonNull PlayerSettings settings, @NonNull ContextState state) {
        int iconSizePx = resolveIconSizePx(settings.getOsdButtonScale());
        int marginPx = dpToPx(2);

        applyCenterTransportSizes(settings.getOsdButtonScale());

        leftGroup.removeAllViews();
        rightGroup.removeAllViews();

        List<String> leftIds = settings.getOsdLeftButtons();
        for (int i = 0; i < leftIds.size(); i++) {
            attachToGroup(leftGroup, leftIds.get(i), iconSizePx, marginPx, state, i < leftIds.size() - 1);
        }

        List<String> rightIds = settings.getOsdRightButtons();
        for (int i = 0; i < rightIds.size(); i++) {
            attachToGroup(rightGroup, rightIds.get(i), iconSizePx, marginPx, state, i < rightIds.size() - 1);
        }

        for (String hiddenId : settings.getOsdHiddenButtons()) {
            ImageButton hiddenBtn = buttonMap.get(hiddenId);
            if (hiddenBtn != null) {
                if (hiddenBtn.getParent() instanceof ViewGroup) {
                    ((ViewGroup) hiddenBtn.getParent()).removeView(hiddenBtn);
                }
                hiddenBtn.setVisibility(View.GONE);
            }
        }

        leftGroup.setVisibility(hasAnyVisibleChild(leftGroup) ? View.VISIBLE : View.GONE);
        rightGroup.setVisibility(hasAnyVisibleChild(rightGroup) ? View.VISIBLE : View.GONE);
    }

    private void attachToGroup(
            LinearLayout group,
            String id,
            int iconSizePx,
            int marginPx,
            ContextState state,
            boolean addTrailingMargin
    ) {
        ImageButton btn = buttonMap.get(id);
        if (btn == null) {
            return;
        }
        if (btn.getParent() instanceof ViewGroup) {
            ((ViewGroup) btn.getParent()).removeView(btn);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(iconSizePx, iconSizePx);
        lp.setMarginEnd(addTrailingMargin ? marginPx : 0);
        btn.setLayoutParams(lp);
        btn.setVisibility(isButtonContextuallyVisible(id, state) ? View.VISIBLE : View.GONE);
        group.addView(btn);
    }

    private boolean isButtonContextuallyVisible(String id, ContextState state) {
        switch (id) {
            case "like":
            case "dislike":
                return state.signedIn;
            case "chapters":
                return state.hasChapters;
            case "captions":
                return state.hasSubtitles;
            case "media_mode":
                return state.isMusicContext || state.hasLyrics;
            default:
                return true;
        }
    }

    private void applyCenterTransportSizes(String scale) {
        int smallDp;
        int playDp;
        if (PlayerSettings.SCALE_COMPACT.equals(scale)) {
            smallDp = 36;
            playDp = 44;
        } else if (PlayerSettings.SCALE_LARGE.equals(scale)) {
            smallDp = 46;
            playDp = 56;
        } else {
            smallDp = 40;
            playDp = 50;
        }
        setSquareSize(prevBtn, dpToPx(smallDp));
        setSquareSize(playPauseBtn, dpToPx(playDp));
        setSquareSize(nextBtn, dpToPx(smallDp));
    }

    private void setSquareSize(@Nullable View v, int px) {
        if (v == null || v.getLayoutParams() == null) {
            return;
        }
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        lp.width = px;
        lp.height = px;
        v.setLayoutParams(lp);
    }

    private int resolveIconSizePx(String scale) {
        if (PlayerSettings.SCALE_COMPACT.equals(scale)) {
            return dpToPx(32);
        }
        if (PlayerSettings.SCALE_LARGE.equals(scale)) {
            return dpToPx(42);
        }
        return dpToPx(36);
    }

    public boolean isManagedButton(@Nullable View v) {
        if (v == null) {
            return false;
        }
        if (v == prevBtn || v == playPauseBtn || v == nextBtn) {
            return true;
        }
        for (ImageButton btn : buttonMap.values()) {
            if (btn == v) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAnyVisibleChild(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i).getVisibility() == View.VISIBLE) {
                return true;
            }
        }
        return false;
    }

    private int dpToPx(int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    public static int getLabelResForId(@NonNull String id) {
        switch (id) {
            case "media_mode":
                return R.string.player_pill_media_mode;
            case "queue":
                return R.string.player_pill_queue;
            case "subscribe":
                return R.string.player_pill_subscribe;
            case "description":
                return R.string.player_pill_description;
            case "chapters":
                return R.string.player_pill_chapters;
            case "audio_lang":
                return R.string.player_pill_audio_lang;
            case "save":
                return R.string.player_pill_save;
            case "pip":
                return R.string.player_pill_pip;
            case "like":
                return R.string.player_pill_like;
            case "dislike":
                return R.string.player_pill_dislike;
            case "comments":
                return R.string.player_pill_comments;
            case "quality":
                return R.string.player_pill_quality;
            case "captions":
                return R.string.player_pill_captions;
            case "autoplay":
                return R.string.player_pill_autoplay;
            case "speed":
                return R.string.player_pill_speed;
            case "sleep":
                return R.string.player_pill_sleep;
            case "screen_off":
                return R.string.player_pill_screen_off;
            case "stats":
                return R.string.player_pill_stats;
            default:
                return R.string.player_pill_more;
        }
    }
}
