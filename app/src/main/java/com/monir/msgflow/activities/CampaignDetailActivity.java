/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LiveData;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.adapters.SmsQueueAdapter;
import com.monir.msgflow.data.CampaignDraftHolder;
import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;
import com.monir.msgflow.services.CampaignScheduleManager;
import com.monir.msgflow.services.SimManager;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.ToastUtil;

/**
 * Displays live campaign queue progress and provides explicit user controls:
 * Start, Pause, Resume, Cancel (preserving history), selective Retry Failed, Review Unknown, and Report.
 */
public class CampaignDetailActivity extends AppCompatActivity {
    public static final String EXTRA_CAMPAIGN_ID = "extra_campaign_id";
    public static final String EXTRA_AUTO_START = "extra_auto_start";

    private long campaignId;
    private boolean pendingAutoStart;
    private CampaignRepository repository;
    private CampaignEntity currentCampaign;
    private CampaignStatusCounts currentCounts;
    private String currentFilter = "ALL";
    private LiveData<List<SmsQueueEntity>> queueLive;
    private SmsQueueAdapter adapter;

    private TextView tvName, tvStatus, tvMeta, tvPauseBanner, tvScheduleBanner, tvCounts, tvEmpty;
    private LinearProgressIndicator progressBar;
    private MaterialButton btnStartResume, btnPause, btnRetryFailed, btnReviewUnknown, btnSchedule, btnReuse, btnCancel, btnReport;
    private ActivityResultLauncher<String[]> permLauncher;
    private boolean pendingStartAfterPerm = false;
    private final SimpleDateFormat dtFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    public static void open(Context context, long campaignId) {
        open(context, campaignId, false);
    }

    public static void open(Context context, long campaignId, boolean autoStart) {
        Intent i = new Intent(context, CampaignDetailActivity.class);
        i.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        i.putExtra(EXTRA_AUTO_START, autoStart);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_campaign_detail);

        campaignId = getIntent().getLongExtra(EXTRA_CAMPAIGN_ID, -1L);
        pendingAutoStart = getIntent().getBooleanExtra(EXTRA_AUTO_START, false);
        if (campaignId <= 0) {
            finish();
            return;
        }
        repository = new CampaignRepository(this);

        permLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    boolean granted = SimManager.hasRequiredSendingPermissions(this);
                    if (granted && pendingStartAfterPerm && currentCampaign != null) {
                        pendingStartAfterPerm = false;
                        onStartResumeClicked();
                    } else {
                        pendingStartAfterPerm = false;
                        if (!granted) ToastUtil.show(this, R.string.permission_denied_exit);
                    }
                });

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvName = findViewById(R.id.tv_campaign_name);
        tvStatus = findViewById(R.id.tv_campaign_status);
        tvMeta = findViewById(R.id.tv_campaign_meta);
        tvPauseBanner = findViewById(R.id.tv_pause_banner);
        tvScheduleBanner = findViewById(R.id.tv_schedule_banner);
        progressBar = findViewById(R.id.progress_campaign);
        tvCounts = findViewById(R.id.tv_counts_summary);
        tvEmpty = findViewById(R.id.tv_empty);

        btnStartResume = findViewById(R.id.btn_start_resume);
        btnPause = findViewById(R.id.btn_pause);
        btnRetryFailed = findViewById(R.id.btn_retry_failed);
        btnReviewUnknown = findViewById(R.id.btn_review_unknown);
        btnSchedule = findViewById(R.id.btn_schedule);
        btnReuse = findViewById(R.id.btn_reuse);
        btnReport = findViewById(R.id.btn_report);
        btnCancel = findViewById(R.id.btn_cancel);

        RecyclerView rv = findViewById(R.id.rv_queue);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SmsQueueAdapter();
        adapter.setListener(this::showQueueItemDetails);
        rv.setAdapter(adapter);

        ChipGroup chipGroup = findViewById(R.id.chip_group_filter);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_pending) currentFilter = SmsQueueEntity.STATUS_PENDING;
            else if (id == R.id.chip_sending) currentFilter = SmsQueueEntity.STATUS_SENDING;
            else if (id == R.id.chip_sent) currentFilter = SmsQueueEntity.STATUS_SENT;
            else if (id == R.id.chip_failed) currentFilter = SmsQueueEntity.STATUS_FAILED;
            else if (id == R.id.chip_unknown) currentFilter = SmsQueueEntity.STATUS_UNKNOWN;
            else currentFilter = "ALL";
            subscribeQueue();
        });

        btnStartResume.setOnClickListener(v -> onStartResumeClicked());
        btnPause.setOnClickListener(v -> onPauseClicked());
        btnRetryFailed.setOnClickListener(v -> showRetryFailedDialog());
        btnReviewUnknown.setOnClickListener(v -> showReviewUnknownDialog());
        btnSchedule.setOnClickListener(v -> showScheduleOptionsDialog());
        tvScheduleBanner.setOnClickListener(v -> showScheduleOptionsDialog());
        btnReuse.setOnClickListener(v -> reuseCampaign());
        btnReport.setOnClickListener(v -> onReportClicked());
        btnCancel.setOnClickListener(v -> showCancelConfirmation());

        repository.observeCampaign(campaignId).observe(this, campaign -> {
            currentCampaign = campaign;
            if (campaign == null) {
                finish();
                return;
            }
            renderCampaignHeader(campaign);
            updateControlsVisibility();
            maybeRunPendingAutoStart();
        });

        repository.observeCounts(campaignId).observe(this, counts -> {
            currentCounts = counts;
            renderCounts(counts);
            updateControlsVisibility();
        });

        subscribeQueue();
    }

    @Override
    protected void onResume() {
        super.onResume();
        maybeRunPendingAutoStart();
    }

    private void maybeRunPendingAutoStart() {
        if (!pendingAutoStart || currentCampaign == null) return;
        if (!getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) return;
        pendingAutoStart = false;
        CampaignEntity campaign = currentCampaign;
        boolean isPaused = CampaignEntity.STATUS_PAUSED.equals(campaign.campaignStatus);
        if (CampaignEntity.STATUS_READY.equals(campaign.campaignStatus)
                || CampaignEntity.STATUS_DRAFT.equals(campaign.campaignStatus)
                || isPaused) {
            proceedStartOrResume(campaign, isPaused);
        }
    }

    private void subscribeQueue() {
        if (queueLive != null) queueLive.removeObservers(this);
        queueLive = repository.observeQueue(campaignId, currentFilter);
        queueLive.observe(this, items -> {
            adapter.setItems(items);
            tvEmpty.setVisibility(items == null || items.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void renderCampaignHeader(CampaignEntity c) {
        tvName.setText(c.campaignName);

        int fg;
        int bg;
        String label;
        switch (c.campaignStatus) {
            case CampaignEntity.STATUS_RUNNING -> {
                fg = ContextCompat.getColor(this, R.color.status_info);
                bg = ContextCompat.getColor(this, R.color.status_info_container);
                label = getString(R.string.status_running);
            }
            case CampaignEntity.STATUS_PAUSED -> {
                fg = ContextCompat.getColor(this, R.color.status_warning);
                bg = ContextCompat.getColor(this, R.color.status_warning_container);
                label = getString(R.string.status_paused);
            }
            case CampaignEntity.STATUS_COMPLETED -> {
                fg = ContextCompat.getColor(this, R.color.status_success);
                bg = ContextCompat.getColor(this, R.color.status_success_container);
                label = getString(R.string.status_completed);
            }
            case CampaignEntity.STATUS_FAILED, CampaignEntity.STATUS_CANCELLED -> {
                fg = ContextCompat.getColor(this, R.color.status_error);
                bg = ContextCompat.getColor(this, R.color.status_error_container);
                label = getString(CampaignEntity.STATUS_CANCELLED.equals(c.campaignStatus)
                        ? R.string.status_cancelled : R.string.status_failed);
            }
            case CampaignEntity.STATUS_READY -> {
                fg = ContextCompat.getColor(this, R.color.status_info);
                bg = ContextCompat.getColor(this, R.color.status_info_container);
                label = getString(R.string.status_ready);
            }
            default -> {
                fg = ContextCompat.getColor(this, R.color.status_neutral);
                bg = ContextCompat.getColor(this, R.color.status_neutral_container);
                label = getString(R.string.status_draft);
            }
        }
        tvStatus.setText(label);
        tvStatus.setTextColor(fg);
        tvStatus.setBackgroundTintList(ColorStateList.valueOf(bg));

        String sim = !TextUtils.isEmpty(c.selectedSimDisplayName)
                ? c.selectedSimDisplayName
                : (c.selectedSimSubscriptionId >= 0
                        ? ("SIM subId " + c.selectedSimSubscriptionId)
                        : getString(R.string.not_selected));
        String mode = CampaignEntity.MODE_INDIVIDUAL.equals(c.messageMode)
                ? getString(R.string.mode_individual_message) : getString(R.string.mode_same_message);
        String src = !TextUtils.isEmpty(c.sourceLabel) ? c.sourceLabel : c.sourceType;
        tvMeta.setText(sim + " · " + mode + " · " + src);

        if (!TextUtils.isEmpty(c.pauseReason)) {
            tvPauseBanner.setVisibility(View.VISIBLE);
            tvPauseBanner.setText(c.pauseReason);
        } else {
            tvPauseBanner.setVisibility(View.GONE);
        }
    }

    private void renderCounts(CampaignStatusCounts counts) {
        if (counts == null) return;
        int processed = counts.sent + counts.failed + counts.unknown;
        int pct = counts.total > 0 ? Math.min(100, (int) Math.round(processed * 100.0 / counts.total)) : 0;
        progressBar.setProgressCompat(pct, true);
        tvCounts.setText(String.format(Locale.getDefault(),
                "Sent: %d · Delivered: %d · Pending: %d · Failed: %d · Unknown: %d (Total: %d)",
                counts.sent, counts.delivered, counts.pending + counts.sending,
                counts.failed, counts.unknown, counts.total));
    }

    private void updateControlsVisibility() {
        if (currentCampaign == null) return;
        String status = currentCampaign.campaignStatus;
        int pending = currentCounts != null ? currentCounts.pending : 0;
        int failed = currentCounts != null ? currentCounts.failed : 0;
        int unknown = currentCounts != null ? currentCounts.unknown : 0;
        boolean running = CampaignEntity.STATUS_RUNNING.equals(status);
        boolean terminal = CampaignEntity.STATUS_COMPLETED.equals(status)
                || CampaignEntity.STATUS_CANCELLED.equals(status);

        boolean canStartOrResume = !running && pending > 0 && (
                CampaignEntity.STATUS_DRAFT.equals(status)
                        || CampaignEntity.STATUS_READY.equals(status)
                        || CampaignEntity.STATUS_PAUSED.equals(status)
                        || CampaignEntity.STATUS_FAILED.equals(status));
        btnStartResume.setVisibility(canStartOrResume ? View.VISIBLE : View.GONE);
        btnStartResume.setText(CampaignEntity.STATUS_PAUSED.equals(status)
                ? R.string.resume_campaign : R.string.start_campaign);

        btnPause.setVisibility(running ? View.VISIBLE : View.GONE);
        btnRetryFailed.setVisibility(!running && failed > 0 ? View.VISIBLE : View.GONE);
        btnReviewUnknown.setVisibility(unknown > 0 ? View.VISIBLE : View.GONE);
        btnSchedule.setVisibility(canStartOrResume ? View.VISIBLE : View.GONE);
        btnCancel.setVisibility(!terminal ? View.VISIBLE : View.GONE);
        refreshScheduleBanner(canStartOrResume);
    }

    private void refreshScheduleBanner(boolean canSchedule) {
        long scheduledAt = CampaignScheduleManager.getScheduledTime(this, campaignId);
        if (canSchedule && scheduledAt > System.currentTimeMillis()) {
            tvScheduleBanner.setVisibility(View.VISIBLE);
            tvScheduleBanner.setText(getString(R.string.schedule_banner_format,
                    CampaignScheduleManager.formatTime(scheduledAt)));
        } else {
            tvScheduleBanner.setVisibility(View.GONE);
        }
    }

    private void showScheduleOptionsDialog() {
        long existing = CampaignScheduleManager.getScheduledTime(this, campaignId);
        if (existing > System.currentTimeMillis()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.schedule_campaign)
                    .setMessage(getString(R.string.schedule_subtitle_set,
                            CampaignScheduleManager.formatTime(existing)))
                    .setPositiveButton(R.string.edit, (d, w) -> showScheduleDateTimePicker(existing))
                    .setNeutralButton(R.string.schedule_clear, (d, w) -> {
                        CampaignScheduleManager.cancel(this, campaignId);
                        ToastUtil.show(this, R.string.schedule_cleared_toast);
                        updateControlsVisibility();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        } else {
            showScheduleDateTimePicker(-1L);
        }
    }

    private void showScheduleDateTimePicker(long existingMillis) {
        Calendar cal = Calendar.getInstance();
        if (existingMillis > System.currentTimeMillis()) {
            cal.setTimeInMillis(existingMillis);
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
                                CampaignScheduleManager.schedule(this, campaignId, picked.getTimeInMillis());
                                ToastUtil.show(this, getString(R.string.schedule_saved_toast,
                                        CampaignScheduleManager.formatTime(picked.getTimeInMillis())));
                                updateControlsVisibility();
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

    private void onStartResumeClicked() {
        if (currentCampaign == null) return;
        if (!SimManager.hasRequiredSendingPermissions(this)) {
            pendingStartAfterPerm = true;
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
        if (currentCampaign.selectedSimSubscriptionId < 0) {
            promptSimForUnassignedDraft();
            return;
        }
        if (!SimManager.isSubscriptionActive(this, currentCampaign.selectedSimSubscriptionId)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.error_no_sim)
                    .setMessage("The selected SIM (" + currentCampaign.selectedSimDisplayName
                            + ") is not currently available. MsgFlow will never silently switch to another SIM.")
                    .setPositiveButton(R.string.ok, null)
                    .show();
            return;
        }
        confirmOrResumeCampaign(currentCampaign);
    }

    private void promptSimForUnassignedDraft() {
        if (isFinishing() || isDestroyed()) return;
        List<SimManager.SimOption> sims = SimManager.getActiveSims(this);
        if (sims.isEmpty()) {
            ToastUtil.show(this, R.string.error_no_sim);
            return;
        }
        String[] labels = new String[sims.size()];
        for (int i = 0; i < sims.size(); i++) {
            labels[i] = sims.get(i).label;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.select_sim_dialog_title)
                .setItems(labels, (d, which) -> {
                    if (which < 0 || which >= sims.size()) return;
                    SimManager.SimOption chosen = sims.get(which);
                    repository.assignSimIfUnassigned(campaignId, chosen.subscriptionId, chosen.label, updated -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (updated > 0 && currentCampaign != null) {
                            currentCampaign.selectedSimSubscriptionId = chosen.subscriptionId;
                            currentCampaign.selectedSimDisplayName = chosen.label;
                            renderCampaignHeader(currentCampaign);
                            confirmOrResumeCampaign(currentCampaign);
                        }
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmOrResumeCampaign(CampaignEntity campaign) {
        if (isFinishing() || isDestroyed()) return;
        boolean isPaused = CampaignEntity.STATUS_PAUSED.equals(campaign.campaignStatus);
        if (isPaused) {
            proceedStartOrResume(campaign, true);
        } else {
            int pendingCount = currentCounts != null ? currentCounts.pending : campaign.recipientCount;
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.confirm_send_title)
                    .setMessage("Send " + pendingCount + " pending SMS sequentially via "
                            + campaign.selectedSimDisplayName + "?\n\n"
                            + "Only send to recipients for whom you have appropriate permission.")
                    .setPositiveButton(R.string.start_campaign, (d, w) -> proceedStartOrResume(campaign, false))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }
    }

    protected void proceedStartOrResume(CampaignEntity campaign, boolean isResume) {
        if (!SimManager.hasRequiredSendingPermissions(this)) {
            pendingStartAfterPerm = true;
            ToastUtil.show(this, R.string.permission_rationale_sms);
            return;
        }
        if (campaign.selectedSimSubscriptionId < 0) {
            promptSimForUnassignedDraft();
            return;
        }
        if (!SimManager.isSubscriptionActive(this, campaign.selectedSimSubscriptionId)) {
            ToastUtil.show(this, R.string.error_no_sim);
            return;
        }
        CampaignScheduleManager.cancel(this, campaign.campaignId);
        boolean started = isResume
                ? com.monir.msgflow.services.CampaignSendingService.resumeCampaign(this, campaign.campaignId)
                : com.monir.msgflow.services.CampaignSendingService.startCampaign(this, campaign.campaignId);
        if (!started) {
            ToastUtil.show(this, R.string.service_start_failed);
        }
    }

    protected void onPauseClicked() {
        com.monir.msgflow.services.CampaignSendingService.pauseCampaign(this, campaignId);
    }

    protected void onReportClicked() {
        CampaignReportActivity.open(this, campaignId);
    }

    private void reuseCampaign() {
        if (currentCampaign == null) return;
        CampaignEntity snapshot = currentCampaign;
        AppExecutors.getInstance().serialIO().execute(() -> {
            List<SmsQueueEntity> items = AppDatabase.getInstance(this).smsQueueDao().getByCampaignSync(campaignId);
            StringBuilder pasted = new StringBuilder();
            for (SmsQueueEntity q : items) {
                if (TextUtils.isEmpty(q.phoneNumber)) continue;
                if (pasted.length() > 0) pasted.append('\n');
                if (!TextUtils.isEmpty(q.recipientName)) {
                    pasted.append(q.recipientName).append(", ").append(q.phoneNumber);
                } else {
                    pasted.append(q.phoneNumber);
                }
            }
            CampaignDraftHolder.ReusePayload payload = new CampaignDraftHolder.ReusePayload();
            payload.suggestedName = getString(R.string.reuse_copy_suffix, snapshot.campaignName);
            payload.templateText = !TextUtils.isEmpty(snapshot.templateText)
                    ? snapshot.templateText
                    : (!items.isEmpty() ? items.get(0).messageBody : "");
            payload.pastedNumbersText = pasted.toString();
            payload.preferredSimSubId = snapshot.selectedSimSubscriptionId;
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    CampaignCreateActivity.openForReuse(this, payload);
                }
            });
        });
    }

    private void showCancelConfirmation() {
        if (isFinishing() || isDestroyed()) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.cancel_campaign)
                .setMessage("Cancel this campaign? Already submitted SMS history will be preserved, and no further pending messages will be sent.")
                .setPositiveButton(R.string.cancel_campaign, (d, w) -> performCancel())
                .setNegativeButton(R.string.no, null)
                .show();
    }

    protected void performCancel() {
        CampaignScheduleManager.cancel(this, campaignId);
        if (com.monir.msgflow.services.CampaignSendingService.isRunning()
                && com.monir.msgflow.services.CampaignSendingService.getActiveCampaignId() == campaignId) {
            com.monir.msgflow.services.CampaignSendingService.cancelCampaign(this, campaignId);
            ToastUtil.show(this, R.string.cancelled);
        } else {
            repository.cancelCampaign(campaignId, () -> ToastUtil.show(this, R.string.cancelled));
        }
    }

    private void showRetryFailedDialog() {
        AppExecutors.getInstance().serialIO().execute(() -> {
            List<SmsQueueEntity> failedItems = AppDatabase.getInstance(this).smsQueueDao().getFailedByCampaignSync(campaignId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (failedItems.isEmpty()) {
                    ToastUtil.show(this, "No failed messages available to retry.");
                    return;
                }
                String[] labels = new String[failedItems.size()];
                boolean[] checked = new boolean[failedItems.size()];
                for (int i = 0; i < failedItems.size(); i++) {
                    SmsQueueEntity q = failedItems.get(i);
                    String who = TextUtils.isEmpty(q.recipientName) ? q.phoneNumber : (q.recipientName + " (" + q.phoneNumber + ")");
                    String err = !TextUtils.isEmpty(q.errorMessage) ? (" — " + q.errorMessage) : "";
                    labels[i] = who + err;
                    checked[i] = true;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle("Retry Selected Failed SMS")
                        .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                        .setPositiveButton("Queue Selected", (dialog, which) -> {
                            List<Long> selectedIds = new ArrayList<>();
                            for (int i = 0; i < failedItems.size(); i++) {
                                if (checked[i]) selectedIds.add(failedItems.get(i).smsId);
                            }
                            if (selectedIds.isEmpty()) {
                                ToastUtil.show(this, "No records selected.");
                                return;
                            }
                            repository.retrySelectedFailed(campaignId, selectedIds, count -> {
                                if (isFinishing() || isDestroyed()) return;
                                ToastUtil.show(this, count + " failed message(s) moved back to Pending.");
                                if (count > 0) {
                                    new MaterialAlertDialogBuilder(this)
                                            .setTitle("Ready to Resume")
                                            .setMessage(count + " selected FAILED record(s) are now PENDING. SENT and UNKNOWN records were untouched.\n\nResume sending now?")
                                            .setPositiveButton(R.string.resume_campaign, (d2, w2) -> onStartResumeClicked())
                                            .setNegativeButton(R.string.close, null)
                                            .show();
                                }
                            });
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            });
        });
    }

    private void showReviewUnknownDialog() {
        int count = currentCounts != null ? currentCounts.unknown : 0;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Review Unknown Outcomes (" + count + ")")
                .setMessage("These SMS records were marked UNKNOWN because the app was interrupted or the telephony callback timed out after submission.\n\n"
                        + "To prevent duplicate SMS messages, MsgFlow NEVER automatically retries UNKNOWN records. "
                        + "Please check your device's default Messages app or recipient confirmation before manually creating a new campaign for unreceived numbers.")
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void showQueueItemDetails(SmsQueueEntity item) {
        StringBuilder sb = new StringBuilder();
        sb.append("Recipient: ").append(TextUtils.isEmpty(item.recipientName) ? "(Unnamed)" : item.recipientName)
                .append("\nMobile: ").append(item.phoneNumber)
                .append("\nStatus: ").append(item.status)
                .append("\nDelivery: ").append(describeDelivery(item))
                .append("\nAttempts: ").append(item.attemptCount)
                .append("\nSegments: ").append(Math.max(1, item.segmentCount));
        if (item.sentAt != null && item.sentAt > 0) {
            sb.append("\nSubmitted At: ").append(dtFmt.format(new Date(item.sentAt)));
        }
        if (item.deliveredAt != null && item.deliveredAt > 0) {
            sb.append("\nDelivered At: ").append(dtFmt.format(new Date(item.deliveredAt)));
        }
        if (item.errorCode != null || !TextUtils.isEmpty(item.errorMessage)) {
            sb.append("\nError: ");
            if (item.errorCode != null) sb.append("[").append(item.errorCode).append("] ");
            if (!TextUtils.isEmpty(item.errorMessage)) sb.append(item.errorMessage);
        }
        sb.append("\n\nMessage:\n").append(item.messageBody);

        new MaterialAlertDialogBuilder(this)
                .setTitle("SMS Record #" + item.smsId)
                .setMessage(sb.toString())
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private String describeDelivery(SmsQueueEntity item) {
        if (SmsQueueEntity.DELIVERY_DELIVERED.equals(item.deliveryStatus)) {
            return getString(R.string.delivered);
        }
        if (SmsQueueEntity.DELIVERY_FAILED.equals(item.deliveryStatus)) {
            return getString(R.string.delivery_failed);
        }
        if (SmsQueueEntity.STATUS_SENT.equals(item.status)) {
            return getString(R.string.not_delivered_yet);
        }
        return getString(R.string.none);
    }
}
