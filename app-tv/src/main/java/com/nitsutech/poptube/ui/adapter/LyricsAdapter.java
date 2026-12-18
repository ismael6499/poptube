package com.nitsutech.poptube.ui.adapter;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.LyricLine;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays synced or plain lyrics lines highlighting the active playback timestamp.
 */
public class LyricsAdapter extends RecyclerView.Adapter<LyricsAdapter.LyricViewHolder> {

    private final List<LyricLine> lines = new ArrayList<>();
    private int activeIndex = -1;

    public void submitList(List<LyricLine> newLines) {
        lines.clear();
        if (newLines != null) {
            lines.addAll(newLines);
        }
        activeIndex = -1;
        notifyDataSetChanged();
    }

    public int updateActivePosition(long positionMs) {
        int matched = -1;
        for (int i = 0; i < lines.size(); i++) {
            LyricLine l = lines.get(i);
            if (positionMs >= l.getStartMs()) {
                matched = i;
            } else {
                break;
            }
        }
        if (matched != activeIndex) {
            int old = activeIndex;
            activeIndex = matched;
            if (old >= 0) {
                notifyItemChanged(old);
            }
            if (activeIndex >= 0) {
                notifyItemChanged(activeIndex);
            }
        }
        return activeIndex;
    }

    @NonNull
    @Override
    public LyricViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        TextView tv = (TextView) LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_lyric_line, parent, false);
        return new LyricViewHolder(tv);
    }

    @Override
    public void onBindViewHolder(@NonNull LyricViewHolder holder, int position) {
        LyricLine line = lines.get(position);
        holder.textView.setText(line.getText());
        boolean active = position == activeIndex;
        holder.textView.setTextColor(active ? Color.WHITE : 0x80FFFFFF);
        holder.textView.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        holder.textView.setTextSize(active ? 22f : 18f);
    }

    @Override
    public int getItemCount() {
        return lines.size();
    }

    static class LyricViewHolder extends RecyclerView.ViewHolder {
        final TextView textView;

        LyricViewHolder(@NonNull TextView itemView) {
            super(itemView);
            this.textView = itemView;
        }
    }
}
