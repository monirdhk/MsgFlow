/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.adapters;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import com.monir.msgflow.R;
import com.monir.msgflow.db.model.ContactListWithCount;

public class ContactListAdapter extends RecyclerView.Adapter<ContactListAdapter.ViewHolder> {
    public interface Listener {
        void onListClick(ContactListWithCount item);
    }

    private final List<ContactListWithCount> items = new ArrayList<>();
    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<ContactListWithCount> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    public List<ContactListWithCount> getItems() {
        return new ArrayList<>(items);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_contact_list, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ContactListWithCount item = items.get(position);
        holder.tvName.setText(item.listName);
        if (TextUtils.isEmpty(item.description)) {
            holder.tvDesc.setVisibility(View.GONE);
        } else {
            holder.tvDesc.setVisibility(View.VISIBLE);
            holder.tvDesc.setText(item.description);
        }
        holder.tvCount.setText(holder.itemView.getContext()
                .getString(R.string.member_count_format, item.memberCount));
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onListClick(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvName, tvDesc, tvCount;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tv_list_name);
            tvDesc = itemView.findViewById(R.id.tv_list_desc);
            tvCount = itemView.findViewById(R.id.tv_member_count);
        }
    }
}
