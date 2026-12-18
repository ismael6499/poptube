package com.nitsutech.poptube.ui.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.AccountProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter for the YouTube TV-style "Who's watching?" account avatar picker.
 */
public class AccountAvatarAdapter extends RecyclerView.Adapter<AccountAvatarAdapter.ProfileViewHolder> {

    public interface OnAccountActionListener {
        void onAccountSelected(AccountProfile profile);
        void onAddAccountClicked();
    }

    private final List<AccountProfile> accounts = new ArrayList<>();
    private final OnAccountActionListener listener;

    public AccountAvatarAdapter(OnAccountActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<AccountProfile> list) {
        accounts.clear();
        if (list != null) {
            accounts.addAll(list);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return accounts.size() + 1; // +1 for "Add account"
    }

    @NonNull
    @Override
    public ProfileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_account_profile, parent, false);
        return new ProfileViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ProfileViewHolder holder, int position) {
        if (position < accounts.size()) {
            AccountProfile p = accounts.get(position);
            holder.name.setText(p.getDisplayName() != null ? p.getDisplayName() : "");
            String sub = (p.getHandle() != null && !p.getHandle().isEmpty())
                    ? p.getHandle()
                    : (p.getEmail() != null ? p.getEmail() : "");
            holder.subtitle.setText(sub);
            if (p.getAvatarUrl() != null && !p.getAvatarUrl().isEmpty()) {
                holder.avatar.setPadding(0, 0, 0, 0);
                holder.avatar.clearColorFilter();
                Glide.with(holder.avatar).load(p.getAvatarUrl()).circleCrop().into(holder.avatar);
            } else {
                int pad = Math.round(18 * holder.itemView.getResources().getDisplayMetrics().density);
                holder.avatar.setPadding(pad, pad, pad, pad);
                holder.avatar.setColorFilter(Color.WHITE);
                holder.avatar.setImageResource(R.drawable.ic_account);
            }
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onAccountSelected(p);
                }
            });
        } else {
            holder.name.setText(R.string.account_add);
            holder.subtitle.setText("");
            int pad = Math.round(28 * holder.itemView.getResources().getDisplayMetrics().density);
            holder.avatar.setPadding(pad, pad, pad, pad);
            holder.avatar.setColorFilter(Color.WHITE);
            holder.avatar.setImageResource(android.R.drawable.ic_input_add);
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onAddAccountClicked();
                }
            });
        }

        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            float scale = hasFocus ? 1.07f : 1.0f;
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
        });
    }

    static class ProfileViewHolder extends RecyclerView.ViewHolder {
        final ImageView avatar;
        final TextView name;
        final TextView subtitle;

        ProfileViewHolder(@NonNull View itemView) {
            super(itemView);
            this.avatar = itemView.findViewById(R.id.accountAvatar);
            this.name = itemView.findViewById(R.id.accountName);
            this.subtitle = itemView.findViewById(R.id.accountSubtitle);
        }
    }
}
