/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.adapters;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import com.monir.msgflow.R;
import com.monir.msgflow.db.entity.CampaignEntity;

public class CampaignAdapter extends RecyclerView.Adapter<CampaignAdapter.VH> {
    public interface Listener {
        void onCampaignClick(CampaignEntity campaign);
    }

    private final List<CampaignEntity> items = new ArrayList<>();
    private final DateFormat df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<CampaignEntity> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_campaign, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Context ctx = h.itemView.getContext();
        CampaignEntity c = items.get(position);
        h.tvName.setText(c.campaignName);
        h.tvStatus.setText(c.campaignStatus);
        int colorRes = switch (c.campaignStatus) {
            case CampaignEntity.STATUS_COMPLETED -> R.color.status_success;
            case CampaignEntity.STATUS_RUNNING -> R.color.status_info;
            case CampaignEntity.STATUS_PAUSED -> R.color.status_warning;
            case CampaignEntity.STATUS_FAILED, CampaignEntity.STATUS_CANCELLED -> R.color.status_error;
            default -> R.color.status_neutral;
        };
        h.tvStatus.setTextColor(ContextCompat.getColor(ctx, colorRes));

        String modeLabel = CampaignEntity.MODE_INDIVIDUAL.equals(c.messageMode) ? "Individual" : "Same Msg";
        String sim = !TextUtils.isEmpty(c.selectedSimDisplayName) ? c.selectedSimDisplayName : "SIM unset";
        h.tvMeta.setText(c.recipientCount + " recipients · " + modeLabel + " · " + sim);
        h.tvDate.setText(c.createdAt > 0 ? df.format(new Date(c.createdAt)) : "");

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onCampaignClick(c);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvName, tvStatus, tvMeta, tvDate;

        VH(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tv_campaign_name);
            tvStatus = itemView.findViewById(R.id.tv_status);
            tvMeta = itemView.findViewById(R.id.tv_meta);
            tvDate = itemView.findViewById(R.id.tv_date);
        }
    }
}
