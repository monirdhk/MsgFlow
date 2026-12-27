/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.adapters;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.monir.msgflow.R;
import com.monir.msgflow.db.entity.ContactEntity;

public class ContactAdapter extends RecyclerView.Adapter<ContactAdapter.ViewHolder> {
    public interface Listener {
        void onContactClick(ContactEntity contact);
        void onContactLongClick(ContactEntity contact);
        void onSelectionChanged(int selectedCount);
    }

    private final List<ContactEntity> items = new ArrayList<>();
    private final Set<Long> selectedIds = new HashSet<>();
    private boolean selectionMode = false;
    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<ContactEntity> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        // Remove stale selected IDs
        Set<Long> currentIds = new HashSet<>();
        for (ContactEntity c : items) currentIds.add(c.contactId);
        selectedIds.retainAll(currentIds);
        notifyDataSetChanged();
    }

    public void setSelectionMode(boolean enabled) {
        selectionMode = enabled;
        if (!enabled) selectedIds.clear();
        notifyDataSetChanged();
        if (listener != null) listener.onSelectionChanged(selectedIds.size());
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public void toggleSelection(long contactId) {
        if (selectedIds.contains(contactId)) selectedIds.remove(contactId);
        else selectedIds.add(contactId);
        notifyDataSetChanged();
        if (listener != null) listener.onSelectionChanged(selectedIds.size());
    }

    public void selectAll() {
        selectedIds.clear();
        for (ContactEntity c : items) selectedIds.add(c.contactId);
        selectionMode = true;
        notifyDataSetChanged();
        if (listener != null) listener.onSelectionChanged(selectedIds.size());
    }

    public List<Long> getSelectedIds() {
        return new ArrayList<>(selectedIds);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_contact, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ContactEntity c = items.get(position);
        String name = TextUtils.isEmpty(c.name) ? c.phoneNumber : c.name;
        holder.tvName.setText(name);
        holder.tvPhone.setText(c.phoneNumber);
        holder.tvAvatar.setText(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.getDefault()));

        String meta = buildMeta(c);
        if (meta.isEmpty()) {
            holder.tvMeta.setVisibility(View.GONE);
        } else {
            holder.tvMeta.setVisibility(View.VISIBLE);
            holder.tvMeta.setText(meta);
        }

        holder.cbSelect.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        holder.ivChevron.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        holder.cbSelect.setOnCheckedChangeListener(null);
        holder.cbSelect.setChecked(selectedIds.contains(c.contactId));

        holder.itemView.setOnClickListener(v -> {
            if (selectionMode) {
                toggleSelection(c.contactId);
            } else if (listener != null) {
                listener.onContactClick(c);
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) listener.onContactLongClick(c);
            return true;
        });

        holder.cbSelect.setOnClickListener(v -> toggleSelection(c.contactId));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private String buildMeta(ContactEntity c) {
        List<String> parts = new ArrayList<>();
        if (!TextUtils.isEmpty(c.designation)) parts.add(c.designation);
        if (!TextUtils.isEmpty(c.department)) parts.add(c.department);
        if (!TextUtils.isEmpty(c.employeeId)) parts.add("ID " + c.employeeId);
        if (parts.isEmpty() && !TextUtils.isEmpty(c.organization)) parts.add(c.organization);
        return TextUtils.join(" · ", parts);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final CheckBox cbSelect;
        final TextView tvAvatar, tvName, tvPhone, tvMeta;
        final ImageView ivChevron;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            cbSelect = itemView.findViewById(R.id.cb_select);
            tvAvatar = itemView.findViewById(R.id.tv_avatar);
            tvName = itemView.findViewById(R.id.tv_name);
            tvPhone = itemView.findViewById(R.id.tv_phone);
            tvMeta = itemView.findViewById(R.id.tv_meta);
            ivChevron = itemView.findViewById(R.id.iv_chevron);
        }
    }
}
