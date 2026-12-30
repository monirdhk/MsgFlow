/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import com.monir.msgflow.R;
import com.monir.msgflow.data.CampaignDraftHolder;
import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.data.ImportSessionHolder;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.services.CampaignScheduleManager;
import com.monir.msgflow.services.SimManager;
import com.monir.msgflow.util.PhoneNumberUtils;
import com.monir.msgflow.util.SmsSegmentCalculator;
import com.monir.msgflow.util.ToastUtil;

public class CampaignPreviewActivity extends AppCompatActivity {
    private CampaignDraftHolder.Draft draft;
    private CampaignRepository repository;
    private TextView tvSourceLabel, tvStatRecipients, tvStatSegments, tvStatSim, tvSkippedSummary, tvMetaExtra, tvTemplate;
    private TextView tvScheduleSummary;
    private MaterialButton btnClearSchedule, btnSaveDraft;
    private long scheduledAtMillis = -1L;
    private boolean isPersisting = false;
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
                        ensureSimSelectedAndConfirm();
                    } else {
                        ToastUtil.show(this, R.string.permission_denied_exit);
                    }
                });

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        ((TextView) findViewById(R.id.tv_campaign_title)).setText(draft.campaignName);
        tvSourceLabel = findViewById(R.id.tv_source_label);
        tvStatRecipients = findViewById(R.id.tv_stat_recipients);
        tvStatSegments = findViewById(R.id.tv_stat_segments);
        tvStatSim = findViewById(R.id.tv_stat_sim);
        tvSkippedSummary = findViewById(R.id.tv_skipped_summary);
        tvMetaExtra = findViewById(R.id.tv_meta_extra);
        tvTemplate = findViewById(R.id.tv_template_preview);
        tvScheduleSummary = findViewById(R.id.tv_schedule_summary);
        btnClearSchedule = findViewById(R.id.btn_clear_schedule);
        btnSaveDraft = findViewById(R.id.btn_save_draft);

        RecyclerView rv = findViewById(R.id.rv_recipients);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PreviewAdapter();
        rv.setAdapter(adapter);

        findViewById(R.id.card_schedule_reminder).setOnClickListener(v -> showScheduleDateTimePicker());
        btnClearSchedule.setOnClickListener(v -> {
            scheduledAtMillis = -1L;
            updateScheduleUi();
        });
        btnSaveDraft.setOnClickListener(v -> persistCampaign(false));
        findViewById(R.id.btn_confirm_start).setOnClickListener(v -> onStartClicked());

        preselectSimIfUnset();
        updateScheduleUi();
        renderStats();
    }

    private void showScheduleDateTimePicker() {
        Calendar cal = Calendar.getInstance();
        if (scheduledAtMillis > System.currentTimeMillis()) {
            cal.setTimeInMillis(scheduledAtMillis);
        } else {
            cal.add(Calendar.HOUR_OF_DAY, 1);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
        }
        DatePickerDialog datePicker = new DatePickerDialog(
                this,
                (dp, year, month, dayOfMonth) -> {
                    Calendar picked = Calendar.getInstance();
                    picked.set(Calendar.YEAR, year);
                    picked.set(Calendar.MONTH, month);
                    picked.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    new TimePickerDialog(
                            this,
                            (tp, hourOfDay, minute) -> {
                                picked.set(Calendar.HOUR_OF_DAY, hourOfDay);
                                picked.set(Calendar.MINUTE, minute);
                                picked.set(Calendar.SECOND, 0);
                                picked.set(Calendar.MILLISECOND, 0);
                                if (picked.getTimeInMillis() <= System.currentTimeMillis() + 30_000L) {
                                    ToastUtil.show(this, R.string.schedule_past_time_error);
                                    return;
                                }
                                scheduledAtMillis = picked.getTimeInMillis();
                                updateScheduleUi();
                            },
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            false
                    ).show();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        );
        datePicker.getDatePicker().setMinDate(System.currentTimeMillis() - 1000L);
        datePicker.show();
    }

    private void updateScheduleUi() {
        if (scheduledAtMillis > System.currentTimeMillis()) {
            String formatted = CampaignScheduleManager.formatTime(scheduledAtMillis);
            tvScheduleSummary.setText(getString(R.string.schedule_subtitle_set, formatted));
            btnClearSchedule.setVisibility(View.VISIBLE);
            btnSaveDraft.setText(R.string.schedule_save_and_set);
        } else {
            tvScheduleSummary.setText(R.string.schedule_subtitle_none);
            btnClearSchedule.setVisibility(View.GONE);
            btnSaveDraft.setText(R.string.save_draft);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (draft != null) {
            renderStats();
        }
    }

    private void renderStats() {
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
        String simText = !TextUtils.isEmpty(draft.selectedSimLabel)
                ? draft.selectedSimLabel : getString(R.string.not_selected);

        tvSourceLabel.setText(draft.sourceLabel);
        tvStatRecipients.setText(String.valueOf(valid));
        tvStatSegments.setText(String.valueOf(totalSegments));
        tvStatSim.setText(simText);

        int skipped = dup + invalid;
        if (skipped > 0) {
            tvSkippedSummary.setVisibility(View.VISIBLE);
            tvSkippedSummary.setText(getString(R.string.preview_skipped_summary, skipped, dup, invalid));
        } else {
            tvSkippedSummary.setVisibility(View.GONE);
        }

        String metaText;
        if (rate > 0) {
            String formattedCost = SettingManager.formatCurrencyAmount(
                    SettingManager.getSmsCurrency(), totalSegments * rate);
            metaText = getString(R.string.preview_cost_interval_format,
                    formattedCost, draft.delayMs / 1000f);
        } else {
            String modeText = getString(draft.randomizeDelay ? R.string.delay_randomized : R.string.delay_fixed);
            metaText = getString(R.string.preview_interval_only_format,
                    draft.delayMs / 1000f, modeText);
        }
        int batchLimit = SettingManager.getBatchLimit();
        if (valid > batchLimit) {
            metaText = metaText + "\n" + getString(R.string.preview_batch_note_format, batchLimit);
        }
        tvMetaExtra.setText(metaText);

        if (CampaignEntity.MODE_SAME.equals(draft.messageMode)) {
            tvTemplate.setVisibility(View.VISIBLE);
            tvTemplate.setText(draft.templateText);
        } else {
            tvTemplate.setVisibility(View.VISIBLE);
            tvTemplate.setText(R.string.individual_mode_note);
        }
        adapter.setItems(draft.recipients);
    }

    private void preselectSimIfUnset() {
        if (draft == null || draft.selectedSimSubId >= 0 || !SimManager.hasPhoneStatePermission(this)) {
            return;
        }
        List<SimManager.SimOption> sims = SimManager.getActiveSims(this);
        if (sims.isEmpty()) return;
        if (sims.size() == 1) {
            applySelectedSim(sims.get(0));
            return;
        }
        int defaultSubId = SettingManager.getDefaultSimSubId();
        for (SimManager.SimOption sim : sims) {
            if (sim.subscriptionId == defaultSubId) {
                applySelectedSim(sim);
                return;
            }
        }
    }

    private void applySelectedSim(SimManager.SimOption sim) {
        draft.selectedSimSubId = sim.subscriptionId;
        draft.selectedSimLabel = sim.label;
    }

    private void onStartClicked() {
        if (isPersisting || isFinishing() || isDestroyed()) return;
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
        ensureSimSelectedAndConfirm();
    }

    private void ensureSimSelectedAndConfirm() {
        if (draft == null || isFinishing() || isDestroyed()) return;
        if (draft.selectedSimSubId >= 0) {
            SimManager.SimOption active = SimManager.findBySubscriptionId(this, draft.selectedSimSubId);
            if (active != null) {
                if (TextUtils.isEmpty(draft.selectedSimLabel)) {
                    draft.selectedSimLabel = active.label;
                    renderStats();
                }
                showExplicitConfirmDialog();
                return;
            }
            // Previously chosen SIM is no longer active; never silently switch — require explicit choice.
            List<SimManager.SimOption> sims = SimManager.getActiveSims(this);
            if (sims.isEmpty()) {
                ToastUtil.show(this, R.string.error_no_sim);
                return;
            }
            showSimPickerDialog(sims);
            return;
        }

        // No SIM was selected yet (e.g. permissions were just granted in Preview).
        List<SimManager.SimOption> sims = SimManager.getActiveSims(this);
        if (sims.isEmpty()) {
            ToastUtil.show(this, R.string.error_no_sim);
            return;
        }
        if (sims.size() == 1) {
            applySelectedSim(sims.get(0));
            renderStats();
            showExplicitConfirmDialog();
            return;
        }
        int defaultSubId = SettingManager.getDefaultSimSubId();
        for (SimManager.SimOption sim : sims) {
            if (sim.subscriptionId == defaultSubId) {
                applySelectedSim(sim);
                renderStats();
                showExplicitConfirmDialog();
                return;
            }
        }
        showSimPickerDialog(sims);
    }

    private void showSimPickerDialog(List<SimManager.SimOption> sims) {
        if (isFinishing() || isDestroyed() || sims.isEmpty()) return;
        String[] labels = new String[sims.size()];
        for (int i = 0; i < sims.size(); i++) {
            labels[i] = sims.get(i).label;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.select_sim_dialog_title)
                .setItems(labels, (d, which) -> {
                    if (which >= 0 && which < sims.size()) {
                        applySelectedSim(sims.get(which));
                        renderStats();
                        showExplicitConfirmDialog();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showExplicitConfirmDialog() {
        if (isFinishing() || isDestroyed() || draft == null) return;
        int validCount = countValid();
        int batchLimit = SettingManager.getBatchLimit();
        String batchLine = validCount > batchLimit
                ? ("Batch limit: " + batchLimit + " SMS at once (auto-pause; tap Resume to continue)\n")
                : ("Batch limit: " + batchLimit + " SMS at once\n");
        String msg = "Start sequential SMS campaign \"" + draft.campaignName + "\"?\n\n"
                + "Valid recipients: " + validCount + "\n"
                + "Locked SIM: " + draft.selectedSimLabel + "\n"
                + batchLine + "\n"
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
        if (isPersisting || draft == null) return;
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

        isPersisting = true;
        repository.createCampaignWithQueue(campaign, queueItems, campaignId -> {
            if (!startImmediately && scheduledAtMillis > System.currentTimeMillis()) {
                CampaignScheduleManager.schedule(this, campaignId, scheduledAtMillis);
                ToastUtil.show(this, getString(R.string.schedule_saved_toast,
                        CampaignScheduleManager.formatTime(scheduledAtMillis)));
            }
            CampaignDraftHolder.clear();
            ImportSessionHolder.clearCampaignDraft();
            if (!isDestroyed()) {
                onCampaignPersisted(campaignId, startImmediately);
            }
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
        if (isFinishing() || isDestroyed() || draft == null || pos < 0 || pos >= draft.recipients.size()) {
            return;
        }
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
