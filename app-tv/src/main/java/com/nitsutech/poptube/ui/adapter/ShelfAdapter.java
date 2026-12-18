package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.ShelfSection;

import java.util.ArrayList;
import java.util.List;

/**
 * Vertical list adapter rendering horizontal YouTube TV shelves.
 */
public class ShelfAdapter extends RecyclerView.Adapter<ShelfAdapter.ShelfViewHolder> {

    private final List<ShelfSection> shelves = new ArrayList<>();
    private final VideoCardAdapter.OnMediaClickListener mediaClickListener;
    private float cardScaleFactor = 1.0f;
    private float textScaleFactor = 1.0f;

    public ShelfAdapter(VideoCardAdapter.OnMediaClickListener mediaClickListener) {
        this.mediaClickListener = mediaClickListener;
    }

    public void setScaleFactors(float cardScaleFactor, float textScaleFactor) {
        if (Math.abs(this.cardScaleFactor - cardScaleFactor) > 0.01f
                || Math.abs(this.textScaleFactor - textScaleFactor) > 0.01f) {
            this.cardScaleFactor = cardScaleFactor;
            this.textScaleFactor = textScaleFactor;
            notifyDataSetChanged();
        }
    }

    public void submitList(List<ShelfSection> newShelves) {
        shelves.clear();
        if (newShelves != null) {
            shelves.addAll(newShelves);
        }
        notifyDataSetChanged();
    }

    public List<ShelfSection> getShelvesSnapshot() {
        return new ArrayList<>(shelves);
    }

    @NonNull
    @Override
    public ShelfViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shelf, parent, false);
        return new ShelfViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ShelfViewHolder holder, int position) {
        ShelfSection section = shelves.get(position);
        String title = section.getTitle();
        if (title == null || title.trim().isEmpty()) {
            holder.title.setVisibility(View.GONE);
        } else {
            holder.title.setVisibility(View.VISIBLE);
            holder.title.setText(title);
            holder.title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20f * textScaleFactor);
        }

        if (holder.recyclerView.getLayoutManager() == null) {
            holder.recyclerView.setLayoutManager(
                    new LinearLayoutManager(holder.itemView.getContext(), RecyclerView.HORIZONTAL, false));
        }
        VideoCardAdapter cardAdapter = new VideoCardAdapter(section.isSquareCards(), mediaClickListener);
        cardAdapter.setScaleFactors(cardScaleFactor, textScaleFactor);
        cardAdapter.submitList(section.getItems());
        holder.recyclerView.setAdapter(cardAdapter);
    }

    @Override
    public int getItemCount() {
        return shelves.size();
    }

    static class ShelfViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final RecyclerView recyclerView;

        ShelfViewHolder(@NonNull View itemView) {
            super(itemView);
            this.title = itemView.findViewById(R.id.shelfTitle);
            this.recyclerView = itemView.findViewById(R.id.shelfCardsRecycler);
        }
    }
}
