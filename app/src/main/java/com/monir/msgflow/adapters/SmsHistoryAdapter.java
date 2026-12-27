/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;

public class SmsHistoryAdapter extends RecyclerView.Adapter<SmsHistoryAdapter.VH> {
    public interface Listener {
        void onItemClick(SmsHistoryEntity item);
    }

    private final List<SmsHistoryEntity> items = new ArrayList<>();
    private final SimpleDateFormat dtFmt = new SimpleDateFormat("dd MMM yyyy · HH:mm:ss", Locale.getDefault());
    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public List<SmsHistoryEntity> getItems() {
        return new ArrayList<>(items);
    }

    public void setItems(List<SmsHistoryEntity> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_sms_history, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Context ctx = h.itemView.getContext();
        SmsHistoryEntity item = items.get(position);

        h.tvRecipient.setText(TextUtils.isEmpty(item.recipientName) ? item.phoneNumber : item.recipientName);
        String camp = TextUtils.isEmpty(item.campaignName) ? "Campaign #" + item.campaignId : item.campaignName;
        h.tvPhoneCampaign.setText(item.phoneNumber + " · " + camp);
        h.tvMessage.setText(item.messageBody);

        int fg;
        int bg;
        String label;
        switch (item.status) {
            case SmsQueueEntity.STATUS_SENT -> {
                fg = ContextCompat.getColor(ctx, R.color.status_success);
                bg = ContextCompat.getColor(ctx, R.color.status_success_container);
                label = ctx.getString(R.string.status_sent);
            }
            case SmsQueueEntity.STATUS_FAILED -> {
                fg = ContextCompat.getColor(ctx, R.color.status_error);
                bg = ContextCompat.getColor(ctx, R.color.status_error_container);
                label = ctx.getString(R.string.status_failed);
            }
            case SmsQueueEntity.STATUS_SENDING -> {
                fg = ContextCompat.getColor(ctx, R.color.status_info);
                bg = ContextCompat.getColor(ctx, R.color.status_info_container);
                label = ctx.getString(R.string.status_sending);
            }
            case SmsQueueEntity.STATUS_UNKNOWN -> {
                fg = ContextCompat.getColor(ctx, R.color.status_warning);
                bg = ContextCompat.getColor(ctx, R.color.status_warning_container);
                label = ctx.getString(R.string.status_unknown);
            }
            default -> {
                fg = ContextCompat.getColor(ctx, R.color.status_neutral);
                bg = ContextCompat.getColor(ctx, R.color.status_neutral_container);
                label = ctx.getString(R.string.status_pending);
            }
        }
        h.tvStatusBadge.setText(label);
        h.tvStatusBadge.setTextColor(fg);
        h.tvStatusBadge.setBackgroundTintList(ColorStateList.valueOf(bg));

        if (SmsQueueEntity.DELIVERY_DELIVERED.equals(item.deliveryStatus)) {
            h.tvDeliveryBadge.setVisibility(View.VISIBLE);
            h.tvDeliveryBadge.setText(R.string.delivered);
            h.tvDeliveryBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_success));
            h.tvDeliveryBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_success_container)));
        } else if (SmsQueueEntity.DELIVERY_FAILED.equals(item.deliveryStatus)) {
            h.tvDeliveryBadge.setVisibility(View.VISIBLE);
            h.tvDeliveryBadge.setText(R.string.delivery_failed);
            h.tvDeliveryBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_error));
            h.tvDeliveryBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_error_container)));
        } else if (SmsQueueEntity.STATUS_SENT.equals(item.status)) {
            h.tvDeliveryBadge.setVisibility(View.VISIBLE);
            h.tvDeliveryBadge.setText(R.string.not_delivered_yet);
            h.tvDeliveryBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_neutral));
            h.tvDeliveryBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_neutral_container)));
        } else {
            h.tvDeliveryBadge.setVisibility(View.GONE);
        }

        long ts = item.sentAt != null && item.sentAt > 0 ? item.sentAt : item.createdAt;
        h.tvDateTime.setText(dtFmt.format(new Date(ts)) + " · Attempt " + Math.max(1, item.attemptNumber));

        if (!TextUtils.isEmpty(item.errorMessage)) {
            h.tvError.setVisibility(View.VISIBLE);
            h.tvError.setText(item.errorCode != null
                    ? "Code " + item.errorCode + ": " + item.errorMessage
                    : item.errorMessage);
            h.tvError.setTextColor(ContextCompat.getColor(ctx,
                    SmsQueueEntity.STATUS_UNKNOWN.equals(item.status) ? R.color.status_warning : R.color.status_error));
        } else {
            h.tvError.setVisibility(View.GONE);
        }

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvRecipient, tvPhoneCampaign, tvStatusBadge, tvMessage, tvDeliveryBadge, tvDateTime, tvError;

        VH(@NonNull View itemView) {
            super(itemView);
            tvRecipient = itemView.findViewById(R.id.tv_recipient);
            tvPhoneCampaign = itemView.findViewById(R.id.tv_phone_campaign);
            tvStatusBadge = itemView.findViewById(R.id.tv_status_badge);
            tvMessage = itemView.findViewById(R.id.tv_message);
            tvDeliveryBadge = itemView.findViewById(R.id.tv_delivery_badge);
            tvDateTime = itemView.findViewById(R.id.tv_datetime);
            tvError = itemView.findViewById(R.id.tv_error);
        }
    }
}
