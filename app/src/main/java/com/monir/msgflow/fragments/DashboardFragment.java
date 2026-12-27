/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.fragments;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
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
import com.monir.msgflow.util.ToastUtil;

/**
 * Dynamic offline Dashboard loading all statistics and recent activity directly from Room LiveData.
 */
public class DashboardFragment extends Fragment {
    private TextView tvContacts, tvLists, tvCampaigns, tvSent, tvPending, tvFailed, tvLatestList;
    private LinearLayout containerCampaigns, containerRecentSms, containerRecentFailed;
    private ContactListWithCount latestList;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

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

        view.findViewById(R.id.btn_quick_new_campaign).setOnClickListener(v ->
                CampaignCreateActivity.open(requireContext()));
        view.findViewById(R.id.btn_quick_import).setOnClickListener(v -> navigateMain(MainActivity.SECTION_IMPORT));
        view.findViewById(R.id.btn_quick_add_contact).setOnClickListener(v ->
                ContactEditActivity.open(requireContext(), 0L));
        view.findViewById(R.id.btn_quick_create_list).setOnClickListener(v -> showCreateListDialog());
        view.findViewById(R.id.btn_quick_history).setOnClickListener(v -> navigateMain(MainActivity.SECTION_HISTORY));
        view.findViewById(R.id.card_latest_list).setOnClickListener(v -> {
            if (latestList != null) {
                ContactListDetailActivity.open(requireContext(), latestList.listId);
            } else {
                navigateMain(MainActivity.SECTION_CONTACTS);
            }
        });

        observeDashboardData();
    }

    private void navigateMain(int section) {
        if (getActivity() instanceof MainActivity ma) {
            ma.navigateTo(section);
        }
    }

    private void observeDashboardData() {
        AppDatabase db = AppDatabase.getInstance(requireContext());

        db.contactDao().observeTotalCount().observe(getViewLifecycleOwner(), n ->
                tvContacts.setText(String.valueOf(n != null ? n : 0)));
        db.contactListDao().observeTotalListCount().observe(getViewLifecycleOwner(), n ->
                tvLists.setText(String.valueOf(n != null ? n : 0)));
        db.campaignDao().observeTotalCount().observe(getViewLifecycleOwner(), n ->
                tvCampaigns.setText(String.valueOf(n != null ? n : 0)));
        db.smsQueueDao().observeGlobalSentCount().observe(getViewLifecycleOwner(), n ->
                tvSent.setText(String.valueOf(n != null ? n : 0)));
        db.smsQueueDao().observeGlobalPendingCount().observe(getViewLifecycleOwner(), n ->
                tvPending.setText(String.valueOf(n != null ? n : 0)));
        db.smsQueueDao().observeGlobalFailedCount().observe(getViewLifecycleOwner(), n ->
                tvFailed.setText(String.valueOf(n != null ? n : 0)));

        db.contactListDao().observeLatestList().observe(getViewLifecycleOwner(), list -> {
            latestList = list;
            if (list == null) {
                tvLatestList.setText("No contact lists yet. Tap Create List to organize contacts.");
            } else {
                tvLatestList.setText(list.listName + " · " + getString(R.string.member_count_format, list.memberCount)
                        + " · Updated " + timeFmt.format(new Date(list.updatedAt)));
            }
        });

        db.campaignDao().observeRecent(3).observe(getViewLifecycleOwner(), this::renderRecentCampaigns);
        db.smsHistoryDao().observeRecent(5).observe(getViewLifecycleOwner(), list ->
                renderHistoryItems(containerRecentSms, list, getString(R.string.no_recent_activity)));
        db.smsHistoryDao().observeRecentFailed(5).observe(getViewLifecycleOwner(), list ->
                renderHistoryItems(containerRecentFailed, list, getString(R.string.no_recent_failed)));
    }

    private void renderRecentCampaigns(List<CampaignEntity> list) {
        containerCampaigns.removeAllViews();
        if (list == null || list.isEmpty()) {
            addMutedRow(containerCampaigns, getString(R.string.empty_campaigns));
            return;
        }
        int padV = (int) (8 * getResources().getDisplayMetrics().density);
        for (CampaignEntity c : list) {
            TextView tv = new TextView(requireContext());
            tv.setPadding(0, padV, 0, padV);
            tv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.md_theme_onSurface));
            tv.setText(c.campaignName + "\n" + c.campaignStatus + " · " + c.recipientCount + " recipients · "
                    + timeFmt.format(new Date(c.createdAt)));
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> CampaignDetailActivity.open(requireContext(), c.campaignId));
            containerCampaigns.addView(tv);
        }
    }

    private void renderHistoryItems(LinearLayout container, List<SmsHistoryEntity> list, String emptyText) {
        container.removeAllViews();
        if (list == null || list.isEmpty()) {
            addMutedRow(container, emptyText);
            return;
        }
        int padV = (int) (6 * getResources().getDisplayMetrics().density);
        for (SmsHistoryEntity h : list) {
            TextView tv = new TextView(requireContext());
            tv.setPadding(0, padV, 0, padV);
            tv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
            String who = TextUtils.isEmpty(h.recipientName) ? h.phoneNumber : (h.recipientName + " (" + h.phoneNumber + ")");
            long ts = h.sentAt != null && h.sentAt > 0 ? h.sentAt : h.createdAt;
            String err = !TextUtils.isEmpty(h.errorMessage) ? (" — " + h.errorMessage) : "";
            tv.setText(who + " · " + h.status + "\n" + h.campaignName + " · " + timeFmt.format(new Date(ts)) + err);
            tv.setTextColor(ContextCompat.getColor(requireContext(),
                    "FAILED".equals(h.status) ? R.color.status_error : R.color.md_theme_onSurfaceVariant));
            tv.setOnClickListener(v -> navigateMain(MainActivity.SECTION_HISTORY));
            container.addView(tv);
        }
    }

    private void addMutedRow(LinearLayout container, String text) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.md_theme_onSurfaceVariant));
        container.addView(tv);
    }

    private void showCreateListDialog() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(requireContext());
        etName.setHint(R.string.list_name);
        box.addView(etName);

        EditText etDesc = new EditText(requireContext());
        etDesc.setHint(R.string.list_description);
        box.addView(etDesc);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.create_list)
                .setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        ToastUtil.show(requireContext(), "List name is required.");
                        return;
                    }
                    new ContactRepository(requireContext()).createList(name, etDesc.getText().toString().trim(), listId -> {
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
