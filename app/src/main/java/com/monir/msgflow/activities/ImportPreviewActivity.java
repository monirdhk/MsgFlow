/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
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

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.monir.msgflow.R;
import com.monir.msgflow.data.ImportSessionHolder;
import com.monir.msgflow.data.SpreadsheetImportAnalyzer;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.dao.ContactDao;
import com.monir.msgflow.db.dao.ContactListDao;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.db.entity.ContactListMemberEntity;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.PhoneNumberUtils;
import com.monir.msgflow.util.SpreadsheetExporter;
import com.monir.msgflow.util.ToastUtil;

public class ImportPreviewActivity extends AppCompatActivity {
    public static final String EXTRA_MODE = "extra_mode";
    private static final int DUP_SKIP = 0;
    private static final int DUP_UPDATE = 1;
    private static final int DUP_MANUAL = 2;

    private String mode = SpreadsheetImportAnalyzer.MODE_CONTACTS;
    private String[] titles;
    private SpreadsheetImportAnalyzer.ColumnMapping mapping;
    private SpreadsheetImportAnalyzer.AnalysisReport report;
    private final Map<String, ContactEntity> existingByPhone = new HashMap<>();

    private int duplicateStrategy = DUP_SKIP;
    private long targetListId = -1L;
    private String targetListName = "None";
    private String newListToCreate = null;
    private boolean pendingExportXlsx = true;

    private TextView tvSummaryStats;
    private MaterialButton btnDupStrategy, btnTargetList, btnConfirm;
    private PreviewAdapter adapter;
    private ActivityResultLauncher<Intent> exportLauncher;

    public static void open(Context context, String mode) {
        Intent i = new Intent(context, ImportPreviewActivity.class);
        i.putExtra(EXTRA_MODE, mode);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import_preview);

        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (mode == null) mode = SpreadsheetImportAnalyzer.MODE_CONTACTS;
        titles = ImportSessionHolder.getTitles();
        if (titles == null || titles.length == 0) {
            ToastUtil.show(this, R.string.error_load_data_first);
            finish();
            return;
        }

        exportLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) writeExport(uri);
                    }
                });

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        boolean isCampaign = SpreadsheetImportAnalyzer.MODE_CAMPAIGN.equals(mode);
        toolbar.setTitle(isCampaign ? R.string.import_mode_campaign : R.string.import_mode_contacts);
        toolbar.setNavigationOnClickListener(v -> finish());

        TextView tvFileName = findViewById(R.id.tv_file_name);
        tvFileName.setText(ImportSessionHolder.getSourceFileName() + " (" + ImportSessionHolder.getRawRows().size() + " rows)");
        tvSummaryStats = findViewById(R.id.tv_summary_stats);
        btnDupStrategy = findViewById(R.id.btn_dup_strategy);
        btnTargetList = findViewById(R.id.btn_target_list);
        btnConfirm = findViewById(R.id.btn_confirm_import);

        View contactOpts = findViewById(R.id.layout_contact_options);
        contactOpts.setVisibility(isCampaign ? View.GONE : View.VISIBLE);
        btnConfirm.setText(isCampaign ? getString(R.string.create_campaign_draft) : "Import Valid Contacts");

        RecyclerView rv = findViewById(R.id.rv_preview);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PreviewAdapter();
        rv.setAdapter(adapter);

        findViewById(R.id.btn_edit_mapping).setOnClickListener(v -> showColumnMappingDialog());
        findViewById(R.id.btn_export_preview).setOnClickListener(v -> showExportFormatDialog());
        btnDupStrategy.setOnClickListener(v -> showDuplicateStrategyDialog());
        btnTargetList.setOnClickListener(v -> showTargetListDialog());
        btnConfirm.setOnClickListener(v -> onConfirmClicked());

        mapping = SpreadsheetImportAnalyzer.autoDetectMapping(titles);
        loadExistingContactsAndAnalyze();
    }

    private void loadExistingContactsAndAnalyze() {
        AppExecutors.getInstance().diskIO().execute(() -> {
            existingByPhone.clear();
            if (SpreadsheetImportAnalyzer.MODE_CONTACTS.equals(mode)) {
                List<ContactEntity> existing = AppDatabase.getInstance(this).contactDao().getAllSortedByName();
                for (ContactEntity c : existing) {
                    existingByPhone.put(c.normalizedPhone, c);
                }
            }
            report = SpreadsheetImportAnalyzer.analyze(
                    mode,
                    ImportSessionHolder.getRawRows(),
                    ImportSessionHolder.getSourceRowNumbers(),
                    mapping,
                    existingByPhone
            );
            AppExecutors.getInstance().mainThread().execute(this::renderReport);
        });
    }

    private void revalidateCurrentRows() {
        report = SpreadsheetImportAnalyzer.revalidateEditedRows(mode, report.rows, existingByPhone);
        renderReport();
    }

    private void renderReport() {
        if (report == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("Total: ").append(report.totalRows)
                .append("  •  Valid: ").append(report.validCount)
                .append("  •  Duplicates: ").append(report.totalDuplicates())
                .append("\nInvalid Numbers: ").append(report.invalidPhoneCount);
        if (SpreadsheetImportAnalyzer.MODE_CAMPAIGN.equals(mode)) {
            sb.append("  •  Empty Messages: ").append(report.emptyMessageCount);
        } else {
            sb.append("  •  In DB: ").append(report.duplicateInDbCount)
                    .append("  •  In File: ").append(report.duplicateInFileCount);
        }
        tvSummaryStats.setText(sb.toString());
        adapter.setRows(report.rows);
    }

    private void showColumnMappingDialog() {
        boolean isCampaign = SpreadsheetImportAnalyzer.MODE_CAMPAIGN.equals(mode);
        List<String> fieldKeys = new ArrayList<>();
        fieldKeys.add("Mobile Number *");
        if (isCampaign) fieldKeys.add("Message *");
        fieldKeys.add("Name");
        fieldKeys.add("Employee ID");
        fieldKeys.add("Designation");
        fieldKeys.add("Department");
        if (!isCampaign) {
            fieldKeys.add("Email");
            fieldKeys.add("Organization");
            fieldKeys.add("Notes");
        }

        String[] items = new String[fieldKeys.size()];
        for (int i = 0; i < fieldKeys.size(); i++) {
            String key = fieldKeys.get(i);
            items[i] = key + " → " + displayCol(getMappingValue(key));
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.column_mapping_title)
                .setItems(items, (d, which) -> showSingleFieldColumnPicker(fieldKeys.get(which)))
                .setPositiveButton("Apply", (d, w) -> loadExistingContactsAndAnalyze())
                .show();
    }

    private void showSingleFieldColumnPicker(String fieldKey) {
        String[] choices = new String[titles.length + 1];
        choices[0] = "(None)";
        System.arraycopy(titles, 0, choices, 1, titles.length);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Map " + fieldKey)
                .setItems(choices, (d, which) -> {
                    String val = which == 0 ? "" : choices[which];
                    setMappingValue(fieldKey, val);
                    loadExistingContactsAndAnalyze();
                    showColumnMappingDialog();
                })
                .show();
    }

    private String getMappingValue(String key) {
        return switch (key) {
            case "Mobile Number *" -> mapping.phoneCol;
            case "Message *" -> mapping.messageCol;
            case "Name" -> mapping.nameCol;
            case "Employee ID" -> mapping.employeeIdCol;
            case "Designation" -> mapping.designationCol;
            case "Department" -> mapping.departmentCol;
            case "Email" -> mapping.emailCol;
            case "Organization" -> mapping.organizationCol;
            case "Notes" -> mapping.notesCol;
            default -> "";
        };
    }

    private void setMappingValue(String key, String val) {
        switch (key) {
            case "Mobile Number *" -> mapping.phoneCol = val;
            case "Message *" -> mapping.messageCol = val;
            case "Name" -> mapping.nameCol = val;
            case "Employee ID" -> mapping.employeeIdCol = val;
            case "Designation" -> mapping.designationCol = val;
            case "Department" -> mapping.departmentCol = val;
            case "Email" -> mapping.emailCol = val;
            case "Organization" -> mapping.organizationCol = val;
            case "Notes" -> mapping.notesCol = val;
        }
    }

    private String displayCol(String s) {
        return TextUtils.isEmpty(s) ? "(Unmapped)" : s;
    }

    private void showDuplicateStrategyDialog() {
        String[] options = {"Skip Duplicates", "Update Existing Contacts", "Manual Review (tap rows)"};
        new MaterialAlertDialogBuilder(this)
                .setTitle("Duplicate Handling")
                .setSingleChoiceItems(options, duplicateStrategy, (d, which) -> {
                    duplicateStrategy = which;
                    btnDupStrategy.setText(which == DUP_SKIP ? R.string.skip_duplicates
                            : (which == DUP_UPDATE ? R.string.update_existing : R.string.manual_resolution));
                    d.dismiss();
                })
                .show();
    }

    private void showTargetListDialog() {
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<ContactListEntity> lists = AppDatabase.getInstance(this).contactListDao().getAllListsSync();
            AppExecutors.getInstance().mainThread().execute(() -> {
                String[] options = new String[lists.size() + 2];
                options[0] = "None (All Contacts only)";
                options[1] = "+ Create New List…";
                for (int i = 0; i < lists.size(); i++) options[i + 2] = lists.get(i).listName;

                new MaterialAlertDialogBuilder(this)
                        .setTitle("Assign Imported Contacts to List")
                        .setItems(options, (d, which) -> {
                            if (which == 0) {
                                targetListId = -1L;
                                newListToCreate = null;
                                targetListName = "None";
                                btnTargetList.setText("Target List: None");
                            } else if (which == 1) {
                                promptNewTargetList();
                            } else {
                                ContactListEntity chosen = lists.get(which - 2);
                                targetListId = chosen.listId;
                                newListToCreate = null;
                                targetListName = chosen.listName;
                                btnTargetList.setText("List: " + targetListName);
                            }
                        })
                        .show();
            });
        });
    }

    private void promptNewTargetList() {
        EditText et = new EditText(this);
        et.setHint(R.string.list_name);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.create_list)
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (!name.isEmpty()) {
                        targetListId = -2L;
                        newListToCreate = name;
                        targetListName = name;
                        btnTargetList.setText("New: " + name);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showEditRowDialog(int position) {
        SpreadsheetImportAnalyzer.ParsedRow pr = report.rows.get(position);
        boolean isCampaign = SpreadsheetImportAnalyzer.MODE_CAMPAIGN.equals(mode);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("Name");
        etName.setText(pr.name);
        box.addView(etName);

        EditText etPhone = new EditText(this);
        etPhone.setHint("Mobile Number");
        etPhone.setText(pr.phoneNumber);
        box.addView(etPhone);

        EditText etMessage = null;
        if (isCampaign) {
            etMessage = new EditText(this);
            etMessage.setHint("Message");
            etMessage.setMinLines(3);
            etMessage.setText(pr.message);
            box.addView(etMessage);
        }

        EditText finalEtMessage = etMessage;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle("Edit Row #" + pr.sourceRowNumber)
                .setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    pr.name = etName.getText().toString().trim();
                    pr.phoneNumber = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(etPhone.getText().toString());
                    if (finalEtMessage != null) pr.message = finalEtMessage.getText().toString().trim();
                    pr.skip = false;
                    revalidateCurrentRows();
                })
                .setNegativeButton(R.string.cancel, null);

        if (!isCampaign && pr.existingContactId != null) {
            builder.setNeutralButton(pr.updateExisting ? "Skip Duplicate" : "Update Existing", (d, w) -> {
                pr.updateExisting = !pr.updateExisting;
                pr.skip = !pr.updateExisting;
                adapter.notifyItemChanged(position);
            });
        } else {
            builder.setNeutralButton(pr.skip ? "Include Row" : "Skip Row", (d, w) -> {
                pr.skip = !pr.skip;
                adapter.notifyItemChanged(position);
            });
        }
        builder.show();
    }

    private void showExportFormatDialog() {
        String[] options = {"Excel (.xlsx)", "CSV (UTF-8)"};
        new MaterialAlertDialogBuilder(this)
                .setTitle("Export Preview Data")
                .setItems(options, (d, which) -> {
                    pendingExportXlsx = (which == 0);
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType(pendingExportXlsx
                            ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            : "text/csv");
                    intent.putExtra(Intent.EXTRA_TITLE, pendingExportXlsx ? "msgflow_import_preview.xlsx" : "msgflow_import_preview.csv");
                    exportLauncher.launch(intent);
                })
                .show();
    }

    private void writeExport(Uri uri) {
        if (report == null) return;
        AppExecutors.getInstance().diskIO().execute(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IllegalStateException("Cannot open export file");
                if (pendingExportXlsx) {
                    SpreadsheetExporter.exportCampaignRowsToXlsx(report.rows, out);
                } else {
                    SpreadsheetExporter.exportCampaignRowsToCsv(report.rows, out);
                }
                AppExecutors.getInstance().mainThread().execute(() ->
                        ToastUtil.show(this, "Exported " + report.rows.size() + " row(s)."));
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() ->
                        ToastUtil.show(this, "Export failed: " + e.getMessage()));
            }
        });
    }

    private void onConfirmClicked() {
        if (report == null || report.rows.isEmpty()) return;
        if (SpreadsheetImportAnalyzer.MODE_CAMPAIGN.equals(mode)) {
            List<SpreadsheetImportAnalyzer.ParsedRow> valid = new ArrayList<>();
            for (SpreadsheetImportAnalyzer.ParsedRow pr : report.rows) {
                if (pr.isValid() && !pr.skip) valid.add(pr);
            }
            if (valid.isEmpty()) {
                ToastUtil.show(this, "No valid campaign rows to use.");
                return;
            }
            // Store draft rows cleanly — NEVER auto-send immediately after import!
            ImportSessionHolder.setCampaignDraftRows(ImportSessionHolder.getSourceFileName(), valid);
            ToastUtil.show(this, "Prepared " + valid.size() + " rows for campaign draft.");
            CampaignCreateActivity.openForExcelDraft(this);
            finish();
        } else {
            importContactsToDb();
        }
    }

    private void importContactsToDb() {
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(this);
            ContactDao contactDao = db.contactDao();
            ContactListDao listDao = db.contactListDao();
            long now = System.currentTimeMillis();

            int[] stats = new int[3]; // inserted, updated, skipped
            db.runInTransaction(() -> {
                long resolvedListId = targetListId;
                if (resolvedListId == -2L && !TextUtils.isEmpty(newListToCreate)) {
                    ContactListEntity newList = new ContactListEntity();
                    newList.listName = newListToCreate;
                    newList.description = "Imported from " + ImportSessionHolder.getSourceFileName();
                    newList.createdAt = now;
                    newList.updatedAt = now;
                    resolvedListId = listDao.insertList(newList);
                }

                List<ContactListMemberEntity> memberships = new ArrayList<>();
                for (SpreadsheetImportAnalyzer.ParsedRow pr : report.rows) {
                    if (SpreadsheetImportAnalyzer.ParsedRow.STATUS_INVALID_PHONE.equals(pr.status) || pr.skip) {
                        stats[2]++;
                        continue;
                    }
                    if (SpreadsheetImportAnalyzer.ParsedRow.STATUS_DUPLICATE_IN_FILE.equals(pr.status)) {
                        stats[2]++;
                        continue;
                    }
                    if (SpreadsheetImportAnalyzer.ParsedRow.STATUS_DUPLICATE_IN_DB.equals(pr.status)) {
                        boolean shouldUpdate = (duplicateStrategy == DUP_UPDATE)
                                || (duplicateStrategy == DUP_MANUAL && pr.updateExisting);
                        if (shouldUpdate && pr.existingContactId != null) {
                            ContactEntity existing = contactDao.getById(pr.existingContactId);
                            if (existing != null) {
                                applyRowToContact(existing, pr);
                                existing.updatedAt = now;
                                contactDao.update(existing);
                                if (resolvedListId > 0) {
                                    memberships.add(new ContactListMemberEntity(resolvedListId, existing.contactId, now));
                                }
                                stats[1]++;
                                continue;
                            }
                        }
                        stats[2]++;
                        continue;
                    }
                    ContactEntity entity = new ContactEntity();
                    applyRowToContact(entity, pr);
                    entity.createdAt = now;
                    entity.updatedAt = now;
                    long newId = contactDao.insert(entity);
                    if (resolvedListId > 0) {
                        memberships.add(new ContactListMemberEntity(resolvedListId, newId, now));
                    }
                    stats[0]++;
                }
                if (!memberships.isEmpty()) {
                    listDao.insertMembers(memberships);
                }
            });

            AppExecutors.getInstance().mainThread().execute(() -> {
                String msg = "Imported: " + stats[0] + " added, " + stats[1] + " updated, " + stats[2] + " skipped.";
                ToastUtil.show(this, msg);
                Intent i = new Intent(this, MainActivity.class);
                i.putExtra(MainActivity.EXTRA_NAV_TARGET, MainActivity.SECTION_CONTACTS);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(i);
                finish();
            });
        });
    }

    private void applyRowToContact(ContactEntity c, SpreadsheetImportAnalyzer.ParsedRow pr) {
        c.name = TextUtils.isEmpty(pr.name) ? pr.phoneNumber : pr.name;
        c.phoneNumber = pr.phoneNumber;
        c.normalizedPhone = pr.normalizedPhone;
        if (!TextUtils.isEmpty(pr.email)) c.email = pr.email;
        if (!TextUtils.isEmpty(pr.employeeId)) c.employeeId = pr.employeeId;
        if (!TextUtils.isEmpty(pr.designation)) c.designation = pr.designation;
        if (!TextUtils.isEmpty(pr.department)) c.department = pr.department;
        if (!TextUtils.isEmpty(pr.organization)) c.organization = pr.organization;
        if (!TextUtils.isEmpty(pr.notes)) c.notes = pr.notes;
    }

    private class PreviewAdapter extends RecyclerView.Adapter<PreviewAdapter.VH> {
        private final List<SpreadsheetImportAnalyzer.ParsedRow> rows = new ArrayList<>();

        void setRows(List<SpreadsheetImportAnalyzer.ParsedRow> newRows) {
            rows.clear();
            if (newRows != null) rows.addAll(newRows);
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
            SpreadsheetImportAnalyzer.ParsedRow pr = rows.get(position);
            h.tvRowNum.setText("#" + pr.sourceRowNumber);
            String title = TextUtils.isEmpty(pr.name) ? pr.phoneNumber : pr.name + " · " + pr.phoneNumber;
            h.tvNamePhone.setText(title);

            if (SpreadsheetImportAnalyzer.MODE_CAMPAIGN.equals(mode)) {
                h.tvDetail.setText(TextUtils.isEmpty(pr.message) ? "(Empty message)" : pr.message);
            } else {
                List<String> meta = new ArrayList<>();
                if (!TextUtils.isEmpty(pr.employeeId)) meta.add("ID " + pr.employeeId);
                if (!TextUtils.isEmpty(pr.designation)) meta.add(pr.designation);
                if (!TextUtils.isEmpty(pr.department)) meta.add(pr.department);
                if (!TextUtils.isEmpty(pr.organization)) meta.add(pr.organization);
                h.tvDetail.setText(meta.isEmpty() ? pr.email : TextUtils.join(" · ", meta));
            }

            if (pr.skip) {
                h.tvBadge.setText("SKIP");
                h.tvBadge.setTextColor(ContextCompat.getColor(ImportPreviewActivity.this, R.color.status_neutral));
            } else if (pr.isValid()) {
                h.tvBadge.setText("VALID");
                h.tvBadge.setTextColor(ContextCompat.getColor(ImportPreviewActivity.this, R.color.status_success));
            } else if (pr.isDuplicate()) {
                h.tvBadge.setText(pr.updateExisting ? "UPDATE" : "DUPLICATE");
                h.tvBadge.setTextColor(ContextCompat.getColor(ImportPreviewActivity.this, R.color.status_warning));
            } else {
                h.tvBadge.setText("INVALID");
                h.tvBadge.setTextColor(ContextCompat.getColor(ImportPreviewActivity.this, R.color.status_error));
            }

            if (!TextUtils.isEmpty(pr.reason)) {
                h.tvReason.setVisibility(View.VISIBLE);
                h.tvReason.setText(pr.reason);
            } else {
                h.tvReason.setVisibility(View.GONE);
            }

            h.itemView.setOnClickListener(v -> showEditRowDialog(h.getBindingAdapterPosition()));
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView tvRowNum, tvNamePhone, tvBadge, tvDetail, tvReason;

            VH(@NonNull View itemView) {
                super(itemView);
                tvRowNum = itemView.findViewById(R.id.tv_row_num);
                tvNamePhone = itemView.findViewById(R.id.tv_name_phone);
                tvBadge = itemView.findViewById(R.id.tv_status_badge);
                tvDetail = itemView.findViewById(R.id.tv_preview_detail);
                tvReason = itemView.findViewById(R.id.tv_reason);
            }
        }
    }
}
