package com.nitsutech.poptube.ui.coordinator;

import android.app.Activity;
import android.os.Build;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;

import com.nitsutech.poptube.model.PlayerSettings;

/**
 * Matches TV HDMI Display refresh rate to the active video's FPS (Auto Frame Rate / AFR)
 * and restores the original launcher display mode when playback exits.
 */
public class AutoFrameRateCoordinator {

    private final Activity activity;
    private int originalModeId = 0;

    public AutoFrameRateCoordinator(@NonNull Activity activity) {
        this.activity = activity;
    }

    public int applyBestRefreshRate(float videoFps, @NonNull PlayerSettings settings) {
        if (!settings.isAfrEnabled() || videoFps <= 0f) {
            return 0;
        }
        Display display = getActiveDisplay();
        if (display == null) {
            return 0;
        }
        Display.Mode current = display.getMode();
        if (originalModeId == 0 && current != null) {
            originalModeId = current.getModeId();
        }
        int targetWidth = current != null ? current.getPhysicalWidth() : 1920;
        int targetHeight = current != null ? current.getPhysicalHeight() : 1080;

        Display.Mode best = findBestMode(display.getSupportedModes(), targetWidth, targetHeight, videoFps);
        if (best == null || (current != null && best.getModeId() == current.getModeId())) {
            return 0;
        }
        Window window = activity.getWindow();
        if (window != null) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.preferredDisplayModeId = best.getModeId();
            window.setAttributes(lp);
        }
        return best.getModeId();
    }

    public void restoreOriginalMode() {
        Window window = activity.getWindow();
        if (window != null && originalModeId != 0) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.preferredDisplayModeId = originalModeId;
            window.setAttributes(lp);
        }
    }

    static Display.Mode findBestMode(Display.Mode[] modes, int width, int height, float fps) {
        if (modes == null || modes.length == 0) {
            return null;
        }
        Display.Mode best = null;
        float bestScore = Float.MAX_VALUE;
        for (Display.Mode m : modes) {
            if (m.getPhysicalWidth() != width || m.getPhysicalHeight() != height) {
                continue;
            }
            float rate = m.getRefreshRate();
            float diff = Math.abs(rate - fps);
            // Prefer exact FPS match, secondarily 2x integer multiple (e.g. 24fps on 48Hz/120Hz or 30fps on 60Hz)
            float doubleDiff = Math.abs(rate - (fps * 2f));
            float score = Math.min(diff, doubleDiff + 1.5f);
            if (score < bestScore) {
                bestScore = score;
                best = m;
            }
        }
        return bestScore <= 3.0f ? best : null;
    }

    private Display getActiveDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return activity.getDisplay();
        }
        WindowManager wm = (WindowManager) activity.getSystemService(Activity.WINDOW_SERVICE);
        return wm != null ? wm.getDefaultDisplay() : null;
    }
}
