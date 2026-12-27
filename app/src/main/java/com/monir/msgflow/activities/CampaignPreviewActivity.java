/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.data.CampaignDraftHolder;
import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.data.ImportSessionHolder;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.services.SimManager;
import com.monir.msgflow.util.PhoneNumberUtils;
import com.monir.msgflow.util.SmsSegmentCalculator;
import com.monir.msgflow.util.ToastUtil;

public class CampaignPreviewActivity extends AppCompatActivity {
    private CampaignDraftHolder.Draft draft;
    private CampaignRepository repository;
    private TextView tvStats, tvTemplate;
    private PreviewAdapter adapter;
    private ActivityResultLauncher<String[]> permLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_campaign_preview);

        draft = CampaignDraftHolder.getDraft();
        if (draft == null || draft.recipients.isEmpty()) {
            finish();
            return;
        }
        repository = new CampaignRepository(this);
        permLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    if (SimManager.hasRequiredSendingPermissions(this)) {
                        showExplicitConfirmDialog();
                    } else {
                        ToastUtil.show(this, R.string.permission_denied_exit);
                    }
                });

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        ((TextView) findViewById(R.id.tv_campaign_title)).setText(draft.campaignName);
        tvStats = findViewById(R.id.tv_preview_stats);
        tvTemplate = findViewById(R.id.tv_template_preview);

        RecyclerView rv = findViewById(R.id.rv_recipients);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PreviewAdapter();
        rv.setAdapter(adapter);

        findViewById(R.id.btn_save_draft).setOnClickListener(v -> persistCampaign(false));
        findViewById(R.id.btn_confirm_start).setOnClickListener(v -> onStartClicked());

        renderStats();
    }

    private void renderStats() {
        int total = draft.recipients.size();
        int valid = 0, dup = 0, invalid = 0, totalSegments = 0;
        for (CampaignDraftHolder.DraftRecipient r : draft.recipients) {
            if (r.duplicate) dup++;
            else if (!r.valid) invalid++;
            else {
                valid++;
                totalSegments += Math.max(1, r.segments);
            }
        }
        double rate = SettingManager.getSmsRate();
        String simText = !TextUtils.isEmpty(draft.selectedSimLabel) ? draft.selectedSimLabel : "Not selected";
        StringBuilder sb = new StringBuilder();
        sb.append("Source: ").append(draft.sourceLabel)
                .append("\nSelected SIM: ").append(simText)
                .append("\nTotal: ").append(total)
                .append("  •  Valid: ").append(valid)
                .append("  •  Duplicates: ").append(dup)
                .append("  •  Invalid: ").append(invalid)
                .append("\nEstimated SMS Segments: ").append(totalSegments);
        if (rate > 0) {
            sb.append(String.format(Locale.getDefault(), "  •  Est. Cost: ৳%.2f", totalSegments * rate));
        }
        sb.append("\nInterval: ").append(String.format(Locale.getDefault(), "%.1fs", draft.delayMs / 1000f))
                .append(draft.randomizeDelay ? " (randomized)" : " (fixed)");
        tvStats.setText(sb.toString());

        if (CampaignEntity.MODE_SAME.equals(draft.messageMode)) {
            tvTemplate.setVisibility(View.VISIBLE);
            tvTemplate.setText("Template:\n" + draft.templateText);
        } else {
            tvTemplate.setVisibility(View.VISIBLE);
            tvTemplate.setText("Mode: Individual personalized message per recipient");
        }
        adapter.setItems(draft.recipients);
    }

    private void onStartClicked() {
        int validCount = countValid();
        if (validCount == 0) {
            ToastUtil.show(this, "No valid recipients to send.");
            return;
        }
        if (!SimManager.hasRequiredSendingPermissions(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Permissions Required")
                    .setMessage(R.string.permission_rationale_sms)
                    .setPositiveButton(R.string.grant_permissions, (d, w) -> {
                        List<String> perms = new ArrayList<>();
                        perms.add(Manifest.permission.SEND_SMS);
                        perms.add(Manifest.permission.READ_PHONE_STATE);
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS);
                        }
                        permLauncher.launch(perms.toArray(new String[0]));
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        if (!SimManager.isSubscriptionActive(this, draft.selectedSimSubId)) {
            ToastUtil.show(this, R.string.error_no_sim);
            return;
        }
        showExplicitConfirmDialog();
    }

    private void showExplicitConfirmDialog() {
        int validCount = countValid();
        String msg = "Start sequential SMS campaign \"" + draft.campaignName + "\"?\n\n"
                + "Valid recipients: " + validCount + "\n"
                + "Locked SIM: " + draft.selectedSimLabel + "\n\n"
                + "Messages are sent one at a time waiting for SMS_SENT confirmation. "
                + "Ensure you have appropriate permission for all recipients.";

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_send_title)
                .setMessage(msg)
                .setPositiveButton(R.string.start_campaign, (d, w) -> persistCampaign(true))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void persistCampaign(boolean startImmediately) {
        CampaignEntity campaign = new CampaignEntity();
        campaign.campaignName = draft.campaignName;
        campaign.messageMode = draft.messageMode;
        campaign.sourceType = draft.sourceType;
        campaign.sourceLabel = draft.sourceLabel;
        campaign.templateText = draft.templateText;
        campaign.selectedSimSubscriptionId = draft.selectedSimSubId;
        campaign.selectedSimDisplayName = draft.selectedSimLabel;
        campaign.campaignStatus = startImmediately ? CampaignEntity.STATUS_READY : CampaignEntity.STATUS_DRAFT;
        campaign.delayMs = draft.delayMs;
        campaign.randomizeDelay = draft.randomizeDelay;

        List<SmsQueueEntity> queueItems = new ArrayList<>();
        for (CampaignDraftHolder.DraftRecipient r : draft.recipients) {
            if (!r.valid || r.duplicate || r.message.isEmpty()) continue;
            SmsQueueEntity q = new SmsQueueEntity();
            q.contactId = r.contactId;
            q.recipientName = r.name;
            q.phoneNumber = r.phoneNumber;
            q.messageBody = r.message;
            q.segmentCount = Math.max(1, r.segments);
            queueItems.add(q);
        }
        if (queueItems.isEmpty()) {
            ToastUtil.show(this, "No valid recipients to queue.");
            return;
        }

        repository.createCampaignWithQueue(campaign, queueItems, campaignId -> {
            CampaignDraftHolder.clear();
            ImportSessionHolder.clearCampaignDraft();
            onCampaignPersisted(campaignId, startImmediately);
        });
    }

    protected void onCampaignPersisted(long campaignId, boolean startImmediately) {
        CampaignDetailActivity.open(this, campaignId, startImmediately);
        finish();
    }

    private int countValid() {
        int n = 0;
        for (CampaignDraftHolder.DraftRecipient r : draft.recipients) {
            if (r.valid && !r.duplicate && !r.message.isEmpty()) n++;
        }
        return n;
    }

    private void editRecipient(int pos) {
        CampaignDraftHolder.DraftRecipient r = draft.recipients.get(pos);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText etPhone = new EditText(this);
        etPhone.setHint("Mobile");
        etPhone.setText(r.phoneNumber);
        box.addView(etPhone);

        EditText etMsg = new EditText(this);
        etMsg.setHint("Message");
        etMsg.setMinLines(3);
        etMsg.setText(r.message);
        box.addView(etMsg);

        new MaterialAlertDialogBuilder(this)
                .setTitle(TextUtils.isEmpty(r.name) ? "Edit Recipient" : r.name)
                .setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    r.phoneNumber = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(etPhone.getText().toString());
                    r.normalizedPhone = PhoneNumberUtils.normalizeForComparison(r.phoneNumber);
                    r.message = etMsg.getText().toString().trim();
                    r.segments = Math.max(1, SmsSegmentCalculator.calculate(r.message).segments);
                    r.duplicate = false;
                    r.valid = PhoneNumberUtils.isValidPhoneNumber(r.phoneNumber) && !r.message.isEmpty();
                    r.issue = r.valid ? "" : (r.message.isEmpty() ? "Empty message" : "Invalid phone number");
                    renderStats();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private class PreviewAdapter extends RecyclerView.Adapter<PreviewAdapter.VH> {
        private final List<CampaignDraftHolder.DraftRecipient> list = new ArrayList<>();

        void setItems(List<CampaignDraftHolder.DraftRecipient> items) {
            list.clear();
            if (items != null) list.addAll(items);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_import_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            CampaignDraftHolder.DraftRecipient r = list.get(position);
            h.tvRow.setText("#" + (position + 1));
            h.tvTitle.setText(TextUtils.isEmpty(r.name) ? r.phoneNumber : r.name + " · " + r.phoneNumber);
            h.tvDetail.setText(TextUtils.isEmpty(r.message) ? "(Empty message)" : r.message);
            if (r.duplicate) {
                h.tvBadge.setText("DUPLICATE");
                h.tvBadge.setTextColor(ContextCompat.getColor(CampaignPreviewActivity.this, R.color.status_warning));
            } else if (!r.valid) {
                h.tvBadge.setText("INVALID");
                h.tvBadge.setTextColor(ContextCompat.getColor(CampaignPreviewActivity.this, R.color.status_error));
            } else {
                h.tvBadge.setText(r.segments + " SEG");
                h.tvBadge.setTextColor(ContextCompat.getColor(CampaignPreviewActivity.this, R.color.status_success));
            }
            if (!TextUtils.isEmpty(r.issue)) {
                h.tvReason.setVisibility(View.VISIBLE);
                h.tvReason.setText(r.issue);
            } else {
                h.tvReason.setVisibility(View.GONE);
            }
            h.itemView.setOnClickListener(v -> editRecipient(h.getBindingAdapterPosition()));
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView tvRow, tvTitle, tvBadge, tvDetail, tvReason;

            VH(@NonNull View itemView) {
                super(itemView);
                tvRow = itemView.findViewById(R.id.tv_row_num);
                tvTitle = itemView.findViewById(R.id.tv_name_phone);
                tvBadge = itemView.findViewById(R.id.tv_status_badge);
                tvDetail = itemView.findViewById(R.id.tv_preview_detail);
                tvReason = itemView.findViewById(R.id.tv_reason);
            }
        }
    }
}
