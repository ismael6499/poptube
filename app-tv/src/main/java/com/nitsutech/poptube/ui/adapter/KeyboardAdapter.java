package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;

import java.util.Arrays;
import java.util.List;

/**
 * YouTube TV-style D-Pad on-screen keyboard grid adapter supporting ABC and 123/Symbols modes.
 */
public class KeyboardAdapter extends RecyclerView.Adapter<KeyboardAdapter.KeyViewHolder> {

    public static final String KEY_BACKSPACE = "⌫";

    public interface OnKeyClickListener {
        void onKeyClick(String key);
    }

    public interface OnKeyLongClickListener {
        boolean onKeyLongClick(String key, View anchor);
    }

    private static final List<String> ALPHA_KEYS = Arrays.asList(
            "A", "B", "C", "D", "E", "F", "G",
            "H", "I", "J", "K", "L", "M", "N",
            "O", "P", "Q", "R", "S", "T", "U",
            "V", "W", "X", "Y", "Z", "-", KEY_BACKSPACE
    );

    private static final List<String> SYMBOL_KEYS = Arrays.asList(
            "1", "2", "3", "4", "5", "6", "7",
            "8", "9", "0", "@", "#", "$", "_",
            "&", "-", "+", "(", ")", "/", "*",
            "\"", "'", ":", ";", "!", "?", KEY_BACKSPACE
    );

    private final OnKeyClickListener listener;
    private OnKeyLongClickListener longClickListener;
    private boolean symbolsMode = false;

    public KeyboardAdapter(OnKeyClickListener listener) {
        this.listener = listener;
    }

    public void setOnKeyLongClickListener(OnKeyLongClickListener longClickListener) {
        this.longClickListener = longClickListener;
    }

    public boolean toggleSymbolsMode() {
        this.symbolsMode = !this.symbolsMode;
        notifyDataSetChanged();
        return this.symbolsMode;
    }

    public boolean isSymbolsMode() {
        return symbolsMode;
    }

    private List<String> activeKeys() {
        return symbolsMode ? SYMBOL_KEYS : ALPHA_KEYS;
    }

    @NonNull
    @Override
    public KeyViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_keyboard_key, parent, false);
        return new KeyViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull KeyViewHolder holder, int position) {
        String key = activeKeys().get(position);
        holder.label.setText(key);
        holder.label.setOnFocusChangeListener((v, hasFocus) -> {
            int color = ContextCompat.getColor(
                    v.getContext(),
                    hasFocus ? R.color.yt_chip_selected_text : R.color.yt_text_primary
            );
            holder.label.setTextColor(color);
        });
        holder.label.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onKeyClick(activeKeys().get(pos));
            }
        });
        holder.label.setOnLongClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && longClickListener != null) {
                return longClickListener.onKeyLongClick(activeKeys().get(pos), v);
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return activeKeys().size();
    }

    static class KeyViewHolder extends RecyclerView.ViewHolder {
        final TextView label;

        KeyViewHolder(@NonNull View itemView) {
            super(itemView);
            this.label = (TextView) itemView;
        }
    }
}
