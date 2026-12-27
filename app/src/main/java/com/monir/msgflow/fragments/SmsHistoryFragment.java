/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.fragments;

import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.CampaignDetailActivity;
import com.monir.msgflow.adapters.SmsHistoryAdapter;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.SpreadsheetExporter;
import com.monir.msgflow.util.ToastUtil;

/**
 * Full SMS History view supporting All / Sent / Failed / Pending / Unknown filters,
 * live search by recipient/mobile/campaign, and CSV/XLSX SAF export.
 */
public class SmsHistoryFragment extends Fragment {
    private SmsHistoryAdapter adapter;
    private TextView tvEmpty;
    private LiveData<List<SmsHistoryEntity>> currentLive;
    private String currentFilter = "ALL";
    private String currentQuery = "";
    private boolean exportAsXlsx = false;
    private ActivityResultLauncher<String> exportCsvLauncher;
    private ActivityResultLauncher<String> exportXlsxLauncher;
    private final SimpleDateFormat dtFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        exportCsvLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/csv"),
                uri -> {
                    if (uri != null) {
                        exportAsXlsx = false;
                        writeExport(uri);
                    }
                });
        exportXlsxLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                uri -> {
                    if (uri != null) {
                        exportAsXlsx = true;
                        writeExport(uri);
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_sms_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvEmpty = view.findViewById(R.id.tv_empty);
        RecyclerView rv = view.findViewById(R.id.rv_history);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new SmsHistoryAdapter();
        adapter.setListener(this::showHistoryDetail);
        rv.setAdapter(adapter);

        EditText etSearch = view.findViewById(R.id.et_search);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString().trim() : "";
                subscribeHistory();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        ChipGroup chipGroup = view.findViewById(R.id.chip_group_filter);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_sent) currentFilter = SmsQueueEntity.STATUS_SENT;
            else if (id == R.id.chip_failed) currentFilter = SmsQueueEntity.STATUS_FAILED;
            else if (id == R.id.chip_pending) currentFilter = SmsQueueEntity.STATUS_PENDING;
            else if (id == R.id.chip_unknown) currentFilter = SmsQueueEntity.STATUS_UNKNOWN;
            else currentFilter = "ALL";
            subscribeHistory();
        });

        view.findViewById(R.id.btn_export).setOnClickListener(v -> showExportFormatDialog());
        subscribeHistory();
    }

    private void subscribeHistory() {
        if (currentLive != null) currentLive.removeObservers(getViewLifecycleOwner());
        AppDatabase db = AppDatabase.getInstance(requireContext());
        if ("ALL".equals(currentFilter)) {
            currentLive = db.smsHistoryDao().observeAllCombined(currentQuery);
        } else if (SmsQueueEntity.STATUS_PENDING.equals(currentFilter)) {
            currentLive = db.smsHistoryDao().observePendingQueueAsHistory(currentQuery);
        } else {
            currentLive = db.smsHistoryDao().observeFiltered(currentFilter, currentQuery);
        }
        currentLive.observe(getViewLifecycleOwner(), list -> {
            adapter.setItems(list);
            tvEmpty.setVisibility(list == null || list.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void showExportFormatDialog() {
        String[] options = {"Export as CSV (.csv)", "Export as Excel (.xlsx)"};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.export_history)
                .setItems(options, (d, which) -> {
                    String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
                    if (which == 0) {
                        exportCsvLauncher.launch("MsgFlow_SMS_History_" + stamp + ".csv");
                    } else {
                        exportXlsxLauncher.launch("MsgFlow_SMS_History_" + stamp + ".xlsx");
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void writeExport(Uri uri) {
        final String filter = currentFilter;
        final String query = currentQuery;
        final boolean xlsx = exportAsXlsx;
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                AppDatabase db = AppDatabase.getInstance(requireContext());
                List<SmsHistoryEntity> rows;
                if ("ALL".equals(filter)) {
                    rows = db.smsHistoryDao().getAllCombinedSync(query);
                } else if (SmsQueueEntity.STATUS_PENDING.equals(filter)) {
                    rows = db.smsHistoryDao().getPendingQueueAsHistorySync(query);
                } else {
                    rows = db.smsHistoryDao().getFilteredSync(filter, query);
                }
                try (OutputStream out = requireContext().getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IllegalStateException("Cannot open export file.");
                    if (xlsx) {
                        SpreadsheetExporter.exportHistoryToXlsx(rows, out);
                    } else {
                        SpreadsheetExporter.exportHistoryToCsv(rows, out);
                    }
                }
                int count = rows.size();
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) ToastUtil.show(requireContext(), "Exported " + count + " history record(s).");
                });
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) ToastUtil.show(requireContext(), getString(R.string.export_log_failed_prefix, e.getMessage()));
                });
            }
        });
    }

    private void showHistoryDetail(SmsHistoryEntity item) {
        long ts = item.sentAt != null && item.sentAt > 0 ? item.sentAt : item.createdAt;
        StringBuilder sb = new StringBuilder();
        sb.append("Campaign: ").append(item.campaignName)
                .append("\nRecipient: ").append(TextUtils.isEmpty(item.recipientName) ? "(Unnamed)" : item.recipientName)
                .append("\nMobile: ").append(item.phoneNumber)
                .append("\nDate & Time: ").append(dtFmt.format(new Date(ts)))
                .append("\nStatus: ").append(item.status)
                .append("\nDelivery: ").append(item.deliveryStatus)
                .append("\nAttempt: ").append(Math.max(1, item.attemptNumber));
        if (item.errorCode != null || !TextUtils.isEmpty(item.errorMessage)) {
            sb.append("\nError: ");
            if (item.errorCode != null) sb.append("[").append(item.errorCode).append("] ");
            if (!TextUtils.isEmpty(item.errorMessage)) sb.append(item.errorMessage);
        }
        sb.append("\n\nMessage:\n").append(item.messageBody);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("SMS History Detail")
                .setMessage(sb.toString())
                .setPositiveButton("Open Campaign", (d, w) -> {
                    if (item.campaignId > 0) CampaignDetailActivity.open(requireContext(), item.campaignId);
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }
}
