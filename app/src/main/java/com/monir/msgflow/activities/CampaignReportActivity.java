/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.adapters.SmsQueueAdapter;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.SpreadsheetExporter;
import com.monir.msgflow.util.ToastUtil;

/**
 * Generates and exports comprehensive campaign reports in CSV and multi-sheet XLSX formats.
 */
public class CampaignReportActivity extends AppCompatActivity {
    public static final String EXTRA_CAMPAIGN_ID = "extra_campaign_id";

    private long campaignId;
    private CampaignEntity currentCampaign;
    private CampaignStatusCounts currentCounts;
    private List<SmsQueueEntity> currentItems;
    private TextView tvTitle, tvDetails;
    private SmsQueueAdapter adapter;
    private ActivityResultLauncher<String> csvLauncher;
    private ActivityResultLauncher<String> xlsxLauncher;
    private final SimpleDateFormat dtFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    public static void open(Context context, long campaignId) {
        Intent i = new Intent(context, CampaignReportActivity.class);
        i.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_campaign_report);

        campaignId = getIntent().getLongExtra(EXTRA_CAMPAIGN_ID, -1L);
        if (campaignId <= 0) {
            finish();
            return;
        }

        csvLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/csv"),
                uri -> {
                    if (uri != null) exportReport(uri, false);
                });
        xlsxLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                uri -> {
                    if (uri != null) exportReport(uri, true);
                });

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvTitle = findViewById(R.id.tv_report_title);
        tvDetails = findViewById(R.id.tv_report_details);

        RecyclerView rv = findViewById(R.id.rv_report_items);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SmsQueueAdapter();
        rv.setAdapter(adapter);

        findViewById(R.id.btn_export_csv).setOnClickListener(v -> {
            if (currentCampaign == null) return;
            csvLauncher.launch(safeFilename(currentCampaign.campaignName) + "_report.csv");
        });
        findViewById(R.id.btn_export_xlsx).setOnClickListener(v -> {
            if (currentCampaign == null) return;
            xlsxLauncher.launch(safeFilename(currentCampaign.campaignName) + "_report.xlsx");
        });

        loadReport();
    }

    private void loadReport() {
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(this);
            CampaignEntity c = db.campaignDao().getById(campaignId);
            CampaignStatusCounts counts = db.smsQueueDao().getCampaignCountsSync(campaignId);
            List<SmsQueueEntity> items = db.smsQueueDao().getByCampaignSync(campaignId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (c == null) {
                    finish();
                    return;
                }
                currentCampaign = c;
                currentCounts = counts;
                currentItems = items;
                renderReport(c, counts, items);
            });
        });
    }

    private void renderReport(CampaignEntity c, CampaignStatusCounts counts, List<SmsQueueEntity> items) {
        tvTitle.setText(c.campaignName);
        String created = c.createdAt > 0 ? dtFmt.format(new Date(c.createdAt)) : "—";
        String started = c.startedAt != null && c.startedAt > 0 ? dtFmt.format(new Date(c.startedAt)) : "Not started";
        String completed = c.completedAt != null && c.completedAt > 0 ? dtFmt.format(new Date(c.completedAt)) : "—";
        String sim = !TextUtils.isEmpty(c.selectedSimDisplayName) ? c.selectedSimDisplayName : ("SIM subId " + c.selectedSimSubscriptionId);
        String mode = CampaignEntity.MODE_INDIVIDUAL.equals(c.messageMode) ? "Individual Messages" : "Same Message";

        String summary = "Status: " + c.campaignStatus
                + "\nMode: " + mode
                + "\nSource: " + (!TextUtils.isEmpty(c.sourceLabel) ? c.sourceLabel : c.sourceType)
                + "\nSelected SIM: " + sim
                + "\nCreated: " + created
                + "\nStarted: " + started
                + "\nCompleted: " + completed
                + "\n\nTotal Recipients: " + counts.total
                + "\nSent (Submitted to Carrier): " + counts.sent
                + "\nDelivery Confirmed: " + counts.delivered
                + "\nDelivery Failed: " + counts.deliveryFailed
                + "\nFailed Submissions: " + counts.failed
                + "\nPending: " + (counts.pending + counts.sending)
                + "\nUnknown / Needs Review: " + counts.unknown;
        tvDetails.setText(summary);
        adapter.setItems(items);
    }

    private void exportReport(Uri uri, boolean asXlsx) {
        if (currentCampaign == null || currentCounts == null || currentItems == null) return;
        final CampaignEntity c = currentCampaign;
        final CampaignStatusCounts counts = currentCounts;
        final List<SmsQueueEntity> items = currentItems;
        AppExecutors.getInstance().diskIO().execute(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IllegalStateException("Cannot open export destination.");
                if (asXlsx) {
                    SpreadsheetExporter.exportCampaignReportToXlsx(c, counts, items, out);
                } else {
                    SpreadsheetExporter.exportCampaignReportToCsv(c, counts, items, out);
                }
                AppExecutors.getInstance().mainThread().execute(() ->
                        ToastUtil.show(this, "Campaign report exported."));
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() ->
                        ToastUtil.show(this, getString(R.string.export_log_failed_prefix, e.getMessage())));
            }
        });
    }

    private String safeFilename(String name) {
        String clean = name == null ? "campaign" : name.replaceAll("[^a-zA-Z0-9_-]", "_");
        return clean.isEmpty() ? "campaign" : clean;
    }
}
