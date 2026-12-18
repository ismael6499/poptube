package com.nitsutech.poptube.player;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.nitsutech.poptube.model.SponsorSegment;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws colored SponsorBlock segment markers aligned over the player SeekBar timeline.
 */
public class SponsorBarOverlayView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<SponsorSegment> segments = new ArrayList<>();
    private long durationMs = 0L;

    public SponsorBarOverlayView(Context context) {
        super(context);
    }

    public SponsorBarOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public void setSegments(@Nullable List<SponsorSegment> newSegments, long totalDurationMs) {
        segments.clear();
        if (newSegments != null) {
            segments.addAll(newSegments);
        }
        this.durationMs = totalDurationMs;
        invalidate();
    }

    public void setDurationMs(long totalDurationMs) {
        if (this.durationMs != totalDurationMs) {
            this.durationMs = totalDurationMs;
            invalidate();
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (durationMs <= 0L || segments.isEmpty()) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        float barHeight = Math.max(3f, h * 0.28f);
        float top = (h - barHeight) / 2f;
        float bottom = top + barHeight;

        for (SponsorSegment s : segments) {
            float left = (float) s.getStartMs() / durationMs * w;
            float right = (float) s.getEndMs() / durationMs * w;
            left = Math.max(0f, Math.min(w, left));
            right = Math.max(left + 3f, Math.min(w, right));
            paint.setColor(colorForCategory(s.getCategory()));
            canvas.drawRoundRect(left, top, right, bottom, 2f, 2f, paint);
        }
    }

    private static int colorForCategory(String category) {
        if (category == null) {
            return 0xCC00D400;
        }
        switch (category) {
            case "music_offtopic":
                return 0xCCFF9900;
            case "intro":
                return 0xCC00E5FF;
            case "outro":
                return 0xCC3B82F6;
            case "selfpromo":
                return 0xCCFFFF00;
            case "interaction":
                return 0xCCEC4899;
            case "preview":
            case "filler":
                return 0xCCA855F7;
            case "sponsor":
            default:
                return 0xCC00D400;
        }
    }
}
