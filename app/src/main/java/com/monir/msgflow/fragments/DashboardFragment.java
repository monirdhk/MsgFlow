/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.fragments;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.CampaignCreateActivity;
import com.monir.msgflow.activities.CampaignDetailActivity;
import com.monir.msgflow.activities.ContactEditActivity;
import com.monir.msgflow.activities.ContactListDetailActivity;
import com.monir.msgflow.activities.MainActivity;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.model.ContactListWithCount;
import com.monir.msgflow.util.PhoneContactPicker;
import com.monir.msgflow.util.ToastUtil;

/**
 * Dynamic offline Dashboard loading all statistics, active campaign banner, and recent activity
 * directly from Room LiveData.
 */
public class DashboardFragment extends Fragment {
    private TextView tvContacts, tvLists, tvCampaigns, tvSent, tvPending, tvFailed, tvLatestList;
    private TextView tvGreeting, tvSuccessRate;
    private LinearProgressIndicator progressSuccess;
    private MaterialCardView cardActiveCampaign;
    private ImageView ivActiveIcon;
    private TextView tvActiveBadge, tvActiveName, tvActiveMeta;
    private LinearLayout containerCampaigns, containerRecentSms, containerRecentFailed;
    private View sectionRecentFailed;
    private PhoneContactPicker phoneContactPicker;
    private ContactListWithCount latestList;
    private CampaignEntity activeCampaign;
    private int sentCount = 0;
    private int failedCount = 0;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault());

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        phoneContactPicker = new PhoneContactPicker(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvGreeting = view.findViewById(R.id.tv_greeting);
        tvSuccessRate = view.findViewById(R.id.tv_success_rate);
        progressSuccess = view.findViewById(R.id.progress_success);

        cardActiveCampaign = view.findViewById(R.id.card_active_campaign);
        ivActiveIcon = view.findViewById(R.id.iv_active_icon);
        tvActiveBadge = view.findViewById(R.id.tv_active_badge);
        tvActiveName = view.findViewById(R.id.tv_active_name);
        tvActiveMeta = view.findViewById(R.id.tv_active_meta);

        tvContacts = view.findViewById(R.id.tv_stat_contacts);
        tvLists = view.findViewById(R.id.tv_stat_lists);
        tvCampaigns = view.findViewById(R.id.tv_stat_campaigns);
        tvSent = view.findViewById(R.id.tv_stat_sent);
        tvPending = view.findViewById(R.id.tv_stat_pending);
        tvFailed = view.findViewById(R.id.tv_stat_failed);
        tvLatestList = view.findViewById(R.id.tv_latest_list);

        containerCampaigns = view.findViewById(R.id.container_recent_campaigns);
        containerRecentSms = view.findViewById(R.id.container_recent_sms);
        containerRecentFailed = view.findViewById(R.id.container_recent_failed);
        sectionRecentFailed = view.findViewById(R.id.section_recent_failed);

        cardActiveCampaign.setOnClickListener(v -> {
            if (activeCampaign != null) {
                CampaignDetailActivity.open(requireContext(), activeCampaign.campaignId);
            }
        });

        view.findViewById(R.id.btn_quick_new_campaign).setOnClickListener(v ->
                CampaignCreateActivity.open(requireContext()));
        view.findViewById(R.id.btn_quick_import).setOnClickListener(v -> navigateMain(MainActivity.SECTION_IMPORT));
        view.findViewById(R.id.btn_quick_add_contact).setOnClickListener(v ->
                phoneContactPicker.showAddChooser(() -> ContactEditActivity.open(requireContext(), 0L)));
        view.findViewById(R.id.btn_quick_create_list).setOnClickListener(v -> showCreateListDialog());
        view.findViewById(R.id.btn_quick_history).setOnClickListener(v -> navigateMain(MainActivity.SECTION_HISTORY));

        View.OnClickListener toHistory = v -> navigateMain(MainActivity.SECTION_HISTORY);
        view.findViewById(R.id.stat_sent_box).setOnClickListener(toHistory);
        view.findViewById(R.id.stat_pending_box).setOnClickListener(toHistory);
        view.findViewById(R.id.stat_failed_box).setOnClickListener(toHistory);
        view.findViewById(R.id.btn_view_all_history).setOnClickListener(toHistory);

        view.findViewById(R.id.card_stat_contacts).setOnClickListener(v -> navigateMain(MainActivity.SECTION_CONTACTS));
        view.findViewById(R.id.card_stat_lists).setOnClickListener(v -> navigateMain(MainActivity.SECTION_CONTACTS));
        view.findViewById(R.id.card_stat_campaigns).setOnClickListener(v -> navigateMain(MainActivity.SECTION_CAMPAIGNS));
        view.findViewById(R.id.btn_view_all_campaigns).setOnClickListener(v -> navigateMain(MainActivity.SECTION_CAMPAIGNS));

        view.findViewById(R.id.card_latest_list).setOnClickListener(v -> {
            if (latestList != null) {
                ContactListDetailActivity.open(requireContext(), latestList.listId);
            } else {
                navigateMain(MainActivity.SECTION_CONTACTS);
            }
        });

        updateGreeting();
        updateSuccessRate();
        observeDashboardData();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateGreeting();
    }

    private void updateGreeting() {
        if (tvGreeting == null) return;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int res = hour < 12 ? R.string.greeting_morning
                : (hour < 18 ? R.string.greeting_afternoon : R.string.greeting_evening);
        tvGreeting.setText(res);
    }

    private void updateSuccessRate() {
        int total = sentCount + failedCount;
        if (total <= 0) {
            progressSuccess.setProgressCompat(0, false);
            tvSuccessRate.setText(R.string.delivery_rate_empty);
            tvSuccessRate.setTextColor(ContextCompat.getColor(requireContext(), R.color.md_theme_onSurfaceVariant));
            return;
        }
        int pct = Math.round(sentCount * 100f / total);
        progressSuccess.setProgressCompat(pct, true);
        tvSuccessRate.setText(getString(R.string.delivery_rate_format, pct));
        @ColorRes int colorRes = pct >= 80 ? R.color.status_success
                : (pct >= 50 ? R.color.status_warning : R.color.status_error);
        int color = ContextCompat.getColor(requireContext(), colorRes);
        tvSuccessRate.setTextColor(color);
        progressSuccess.setIndicatorColor(color);
    }

    private void navigateMain(int section) {
        if (getActivity() instanceof MainActivity ma) {
            ma.navigateTo(section);
        }
    }

    private void observeDashboardData() {
        AppDatabase db = AppDatabase.getInstance(requireContext());

        db.campaignDao().observeByStatuses(
                Arrays.asList(CampaignEntity.STATUS_RUNNING, CampaignEntity.STATUS_PAUSED))
                .observe(getViewLifecycleOwner(), this::renderActiveBanner);

        db.contactDao().observeTotalCount().observe(getViewLifecycleOwner(), n ->
                tvContacts.setText(String.valueOf(n != null ? n : 0)));
        db.contactListDao().observeTotalListCount().observe(getViewLifecycleOwner(), n ->
                tvLists.setText(String.valueOf(n != null ? n : 0)));
        db.campaignDao().observeTotalCount().observe(getViewLifecycleOwner(), n ->
                tvCampaigns.setText(String.valueOf(n != null ? n : 0)));
        db.smsQueueDao().observeGlobalSentCount().observe(getViewLifecycleOwner(), n -> {
            sentCount = n != null ? n : 0;
            tvSent.setText(String.valueOf(sentCount));
            updateSuccessRate();
        });
        db.smsQueueDao().observeGlobalPendingCount().observe(getViewLifecycleOwner(), n ->
                tvPending.setText(String.valueOf(n != null ? n : 0)));
        db.smsQueueDao().observeGlobalFailedCount().observe(getViewLifecycleOwner(), n -> {
            failedCount = n != null ? n : 0;
            tvFailed.setText(String.valueOf(failedCount));
            updateSuccessRate();
        });

        db.contactListDao().observeLatestList().observe(getViewLifecycleOwner(), list -> {
            latestList = list;
            if (list == null) {
                tvLatestList.setText(R.string.no_contact_lists_hint);
            } else {
                tvLatestList.setText(list.listName + " · " + getString(R.string.member_count_format, list.memberCount)
                        + " · " + timeFmt.format(new Date(list.updatedAt)));
            }
        });

        db.campaignDao().observeRecent(3).observe(getViewLifecycleOwner(), this::renderRecentCampaigns);
        db.smsHistoryDao().observeRecent(5).observe(getViewLifecycleOwner(), list ->
                renderHistoryItems(containerRecentSms, list, getString(R.string.no_recent_activity)));
        db.smsHistoryDao().observeRecentFailed(5).observe(getViewLifecycleOwner(), list -> {
            boolean hasFailed = list != null && !list.isEmpty();
            sectionRecentFailed.setVisibility(hasFailed ? View.VISIBLE : View.GONE);
            if (hasFailed) {
                renderHistoryItems(containerRecentFailed, list, getString(R.string.no_recent_failed));
            }
        });
    }

    private void renderActiveBanner(List<CampaignEntity> activeList) {
        if (activeList == null || activeList.isEmpty()) {
            activeCampaign = null;
            cardActiveCampaign.setVisibility(View.GONE);
            return;
        }
        CampaignEntity picked = activeList.get(0);
        for (CampaignEntity c : activeList) {
            if (CampaignEntity.STATUS_RUNNING.equals(c.campaignStatus)) {
                picked = c;
                break;
            }
        }
        activeCampaign = picked;
        boolean running = CampaignEntity.STATUS_RUNNING.equals(picked.campaignStatus);

        @ColorRes int fgRes = running ? R.color.status_info : R.color.status_warning;
        @ColorRes int bgRes = running ? R.color.status_info_container : R.color.status_warning_container;
        int fg = ContextCompat.getColor(requireContext(), fgRes);
        int bg = ContextCompat.getColor(requireContext(), bgRes);

        cardActiveCampaign.setCardBackgroundColor(bg);
        ivActiveIcon.setImageResource(running ? R.drawable.ic_send_small : R.drawable.ic_pause);
        ivActiveIcon.setImageTintList(ColorStateList.valueOf(fg));
        tvActiveBadge.setText(running ? R.string.active_campaign_running : R.string.active_campaign_paused);
        tvActiveBadge.setTextColor(fg);
        tvActiveName.setText(picked.campaignName);

        String meta = getString(R.string.recipients_format, picked.recipientCount);
        if (!running && !TextUtils.isEmpty(picked.pauseReason)) {
            meta += " · " + picked.pauseReason;
        } else {
            meta += " · " + getString(R.string.active_campaign_tap_to_open);
        }
        tvActiveMeta.setText(meta);
        cardActiveCampaign.setVisibility(View.VISIBLE);
    }

    private void renderRecentCampaigns(List<CampaignEntity> list) {
        containerCampaigns.removeAllViews();
        if (list == null || list.isEmpty()) {
            addEmptyRow(containerCampaigns, getString(R.string.empty_campaigns_short), R.drawable.ic_campaign);
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (CampaignEntity c : list) {
            View row = inflater.inflate(R.layout.item_dashboard_campaign, containerCampaigns, false);
            ((TextView) row.findViewById(R.id.tv_name)).setText(c.campaignName);
            ((TextView) row.findViewById(R.id.tv_meta)).setText(
                    getString(R.string.recipients_format, c.recipientCount) + " · "
                            + timeFmt.format(new Date(c.createdAt)));

            TextView chip = row.findViewById(R.id.tv_status);
            chip.setText(campaignStatusLabel(c.campaignStatus));
            chip.setTextColor(ContextCompat.getColor(requireContext(), campaignStatusColor(c.campaignStatus)));
            chip.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), campaignStatusContainer(c.campaignStatus))));

            row.setOnClickListener(v -> CampaignDetailActivity.open(requireContext(), c.campaignId));
            containerCampaigns.addView(row);
        }
    }

    private void renderHistoryItems(LinearLayout container, List<SmsHistoryEntity> list, String emptyText) {
        container.removeAllViews();
        if (list == null || list.isEmpty()) {
            addEmptyRow(container, emptyText, R.drawable.ic_history);
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (SmsHistoryEntity h : list) {
            View row = inflater.inflate(R.layout.item_dashboard_sms, container, false);

            boolean failed = "FAILED".equals(h.status);
            boolean ok = "SENT".equals(h.status) || "DELIVERED".equals(h.status);
            @ColorRes int fg = failed ? R.color.status_error : (ok ? R.color.status_success : R.color.status_warning);
            @ColorRes int bg = failed ? R.color.status_error_container
                    : (ok ? R.color.status_success_container : R.color.status_warning_container);
            @DrawableRes int icon = failed ? R.drawable.ic_warning : (ok ? R.drawable.ic_check_circle : R.drawable.ic_pause);

            ImageView iv = row.findViewById(R.id.iv_status);
            iv.setImageResource(icon);
            iv.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), fg)));
            iv.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), bg)));

            String who = TextUtils.isEmpty(h.recipientName) ? h.phoneNumber : (h.recipientName + " (" + h.phoneNumber + ")");
            ((TextView) row.findViewById(R.id.tv_who)).setText(who);

            long ts = h.sentAt != null && h.sentAt > 0 ? h.sentAt : h.createdAt;
            String err = !TextUtils.isEmpty(h.errorMessage) ? ("\n" + h.errorMessage) : "";
            TextView meta = row.findViewById(R.id.tv_meta);
            meta.setText(h.campaignName + " · " + timeFmt.format(new Date(ts)) + err);
            if (failed) {
                meta.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
            }

            row.setOnClickListener(v -> navigateMain(MainActivity.SECTION_HISTORY));
            container.addView(row);
        }
    }

    private void addEmptyRow(LinearLayout container, String text, @DrawableRes int iconRes) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        ImageView iv = new ImageView(requireContext());
        int size = (int) (32 * getResources().getDisplayMetrics().density);
        iv.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        iv.setImageResource(iconRes);
        iv.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.md_theme_outline)));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(iv);

        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.md_theme_onSurfaceVariant));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad / 2;
        tv.setLayoutParams(lp);
        box.addView(tv);

        container.addView(box);
    }

    private String campaignStatusLabel(String status) {
        if (status == null) return "";
        return switch (status) {
            case CampaignEntity.STATUS_DRAFT -> getString(R.string.status_draft);
            case CampaignEntity.STATUS_READY -> getString(R.string.status_ready);
            case CampaignEntity.STATUS_RUNNING -> getString(R.string.status_running);
            case CampaignEntity.STATUS_PAUSED -> getString(R.string.status_paused);
            case CampaignEntity.STATUS_COMPLETED -> getString(R.string.status_completed);
            case CampaignEntity.STATUS_FAILED -> getString(R.string.status_failed);
            case CampaignEntity.STATUS_CANCELLED -> getString(R.string.status_cancelled);
            default -> status;
        };
    }

    @ColorRes
    private int campaignStatusColor(String status) {
        if (status == null) return R.color.status_neutral;
        return switch (status) {
            case CampaignEntity.STATUS_COMPLETED -> R.color.status_success;
            case CampaignEntity.STATUS_RUNNING, CampaignEntity.STATUS_READY -> R.color.status_info;
            case CampaignEntity.STATUS_PAUSED -> R.color.status_warning;
            case CampaignEntity.STATUS_FAILED -> R.color.status_error;
            default -> R.color.status_neutral;
        };
    }

    @ColorRes
    private int campaignStatusContainer(String status) {
        if (status == null) return R.color.status_neutral_container;
        return switch (status) {
            case CampaignEntity.STATUS_COMPLETED -> R.color.status_success_container;
            case CampaignEntity.STATUS_RUNNING, CampaignEntity.STATUS_READY -> R.color.status_info_container;
            case CampaignEntity.STATUS_PAUSED -> R.color.status_warning_container;
            case CampaignEntity.STATUS_FAILED -> R.color.status_error_container;
            default -> R.color.status_neutral_container;
        };
    }

    private void showCreateListDialog() {
        View form = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_list_form, null, false);
        TextInputEditText etName = form.findViewById(R.id.et_list_name);
        TextInputEditText etDesc = form.findViewById(R.id.et_list_desc);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.create_list)
                .setView(form)
                .setPositiveButton(R.string.create, (d, w) -> {
                    String name = etName.getText() != null ? etName.getText().toString().trim() : "";
                    String desc = etDesc.getText() != null ? etDesc.getText().toString().trim() : "";
                    if (name.isEmpty()) {
                        ToastUtil.show(requireContext(), R.string.list_name_required);
                        return;
                    }
                    new ContactRepository(requireContext()).createList(name, desc, listId -> {
                        if (isAdded()) {
                            ToastUtil.show(requireContext(), "List created.");
                            ContactListDetailActivity.open(requireContext(), listId);
                        }
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
