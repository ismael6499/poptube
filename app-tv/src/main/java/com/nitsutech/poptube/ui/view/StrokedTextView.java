package com.nitsutech.poptube.ui.view;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

public class StrokedTextView extends AppCompatTextView {
    public StrokedTextView(@NonNull Context context) {
        super(context);
        applySoftShadow();
    }

    public StrokedTextView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        applySoftShadow();
    }

    public StrokedTextView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        applySoftShadow();
    }

    private void applySoftShadow() {
        float density = getResources().getDisplayMetrics().density;
        float textSp = getTextSize() / getResources().getDisplayMetrics().scaledDensity;
        boolean large = textSp >= 18f;
        float radius = (large ? 3.0f : 2.2f) * density;
        float dy = (large ? 1.0f : 0.75f) * density;
        int color = large ? 0x99000000 : 0x88000000;
        setShadowLayer(radius, 0f, dy, color);
    }
}
