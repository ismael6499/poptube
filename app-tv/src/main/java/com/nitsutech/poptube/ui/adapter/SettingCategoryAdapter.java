package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Left-hand category list for categorized TV Settings.
 */
public class SettingCategoryAdapter extends RecyclerView.Adapter<SettingCategoryAdapter.CategoryViewHolder> {

    public static class CategoryItem {
        public final String id;
        public final String title;
        public boolean selected;

        public CategoryItem(String id, String title, boolean selected) {
            this.id = id;
            this.title = title;
            this.selected = selected;
        }
    }

    public interface OnCategoryClickListener {
        void onCategoryClick(CategoryItem item, int position);
    }

    private final List<CategoryItem> items = new ArrayList<>();
    private final OnCategoryClickListener listener;

    public SettingCategoryAdapter(OnCategoryClickListener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).id.hashCode();
    }

    public void submitList(List<CategoryItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public int getSelectedIndex() {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).selected) {
                return i;
            }
        }
        return 0;
    }

    public CategoryItem getItem(int position) {
        if (position < 0 || position >= items.size()) {
            return null;
        }
        return items.get(position);
    }

    public void selectIndex(int index) {
        for (int i = 0; i < items.size(); i++) {
            boolean next = (i == index);
            if (items.get(i).selected != next) {
                items.get(i).selected = next;
                notifyItemChanged(i);
            }
        }
    }

    @NonNull
    @Override
    public CategoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_setting_category, parent, false);
        return new CategoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CategoryViewHolder holder, int position) {
        CategoryItem item = items.get(position);
        holder.title.setText(item.title);
        holder.title.setSelected(item.selected);
        holder.title.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onCategoryClick(items.get(pos), pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class CategoryViewHolder extends RecyclerView.ViewHolder {
        final TextView title;

        CategoryViewHolder(@NonNull View itemView) {
            super(itemView);
            this.title = (TextView) itemView;
        }
    }
}
