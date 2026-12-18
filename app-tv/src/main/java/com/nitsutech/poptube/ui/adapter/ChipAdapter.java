package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.CategoryChip;

import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal chip bar adapter for Home / Search suggestions with YouTube TV focus styling.
 */
public class ChipAdapter extends RecyclerView.Adapter<ChipAdapter.ChipViewHolder> {

    public interface OnChipClickListener {
        void onChipClick(CategoryChip chip, int position);
    }

    private final List<CategoryChip> chips = new ArrayList<>();
    private final OnChipClickListener listener;
    private int nextFocusUpId = View.NO_ID;
    private int nextFocusDownId = View.NO_ID;

    public ChipAdapter(OnChipClickListener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        CategoryChip chip = chips.get(position);
        String key = (chip.getTitle() != null ? chip.getTitle() : "")
                + "|" + (chip.getParams() != null ? chip.getParams() : "")
                + "|" + position;
        return key.hashCode();
    }

    public void submitList(List<CategoryChip> newChips) {
        if (hasSameTitles(newChips)) {
            for (int i = 0; i < chips.size(); i++) {
                boolean nextSelected = newChips.get(i).isSelected();
                if (chips.get(i).isSelected() != nextSelected) {
                    chips.get(i).setSelected(nextSelected);
                    notifyItemChanged(i);
                }
            }
            return;
        }
        chips.clear();
        if (newChips != null) {
            chips.addAll(newChips);
        }
        notifyDataSetChanged();
    }

    private boolean hasSameTitles(List<CategoryChip> newChips) {
        if (newChips == null || newChips.size() != chips.size() || chips.isEmpty()) {
            return false;
        }
        for (int i = 0; i < chips.size(); i++) {
            String a = chips.get(i).getTitle();
            String b = newChips.get(i).getTitle();
            if (a == null ? b != null : !a.equals(b)) {
                return false;
            }
        }
        return true;
    }

    public void selectIndex(int selectedIndex) {
        for (int i = 0; i < chips.size(); i++) {
            boolean shouldSelect = (i == selectedIndex);
            if (chips.get(i).isSelected() != shouldSelect) {
                chips.get(i).setSelected(shouldSelect);
                notifyItemChanged(i);
            }
        }
    }

    public int getSelectedIndex() {
        for (int i = 0; i < chips.size(); i++) {
            if (chips.get(i).isSelected()) {
                return i;
            }
        }
        return 0;
    }

    public void setNavigationTargets(RecyclerView rv, int upId, int downId) {
        this.nextFocusUpId = upId;
        this.nextFocusDownId = downId;
        if (rv != null) {
            for (int i = 0; i < rv.getChildCount(); i++) {
                View child = rv.getChildAt(i);
                child.setNextFocusUpId(upId);
                child.setNextFocusDownId(downId);
            }
        }
    }

    @NonNull
    @Override
    public ChipViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chip, parent, false);
        return new ChipViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ChipViewHolder holder, int position) {
        CategoryChip chip = chips.get(position);
        holder.textView.setText(chip.getTitle());
        holder.textView.setSelected(chip.isSelected());
        holder.textView.setNextFocusUpId(nextFocusUpId);
        holder.textView.setNextFocusDownId(nextFocusDownId);
        updateChipTextColor(holder.textView, holder.textView.isFocused());

        holder.textView.setOnFocusChangeListener((v, hasFocus) -> {
            updateChipTextColor(holder.textView, hasFocus);
            float scale = hasFocus ? 1.06f : 1.0f;
            v.animate().scaleX(scale).scaleY(scale).setDuration(100).start();
        });

        holder.textView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onChipClick(chips.get(pos), pos);
            }
        });
    }

    private void updateChipTextColor(TextView view, boolean focused) {
        int colorRes = focused ? R.color.yt_chip_selected_text : R.color.yt_text_primary;
        view.setTextColor(ContextCompat.getColor(view.getContext(), colorRes));
    }

    @Override
    public int getItemCount() {
        return chips.size();
    }

    static class ChipViewHolder extends RecyclerView.ViewHolder {
        final TextView textView;

        ChipViewHolder(@NonNull View itemView) {
            super(itemView);
            this.textView = (TextView) itemView;
        }
    }
}
