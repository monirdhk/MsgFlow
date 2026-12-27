/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.monir.msgflow.R;
import com.monir.msgflow.data.CampaignDraftHolder;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.data.ImportSessionHolder;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.data.SpreadsheetImportAnalyzer;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.services.SimManager;
import com.monir.msgflow.util.PhoneNumberUtils;
import com.monir.msgflow.util.SmsSegmentCalculator;
import com.monir.msgflow.util.TextParser;
import com.monir.msgflow.util.ToastUtil;

public class CampaignCreateActivity extends AppCompatActivity {
    public static final String EXTRA_LIST_ID = "extra_list_id";
    public static final String EXTRA_LIST_NAME = "extra_list_name";
    public static final String EXTRA_SELECTED_CONTACT_IDS = "extra_selected_contact_ids";
    public static final String EXTRA_FROM_EXCEL_IMPORT = "extra_from_excel_import";

    private static final String[] TEMPLATE_VARS = {
            "name", "phone", "department", "designation", "employeeId", "organization", "email"
    };

    private ContactRepository contactRepo;
    private TextInputLayout tilName, tilMessage;
    private TextInputEditText etName, etMessage;
    private RadioButton rbAll, rbList, rbSelected, rbExcel, rbModeSame, rbModeIndividual;
    private TextView tvSourceSummary, tvSegmentInfo, tvIndividualNote, tvSimSelected;
    private View layoutComposer;
    private MaterialButton btnPickSource;

    private String sourceType = CampaignEntity.SOURCE_ALL_CONTACTS;
    private String sourceLabel = "All Contacts";
    private long selectedListId = -1L;
    private final List<Long> selectedContactIds = new ArrayList<>();
    private final List<ContactEntity> resolvedContacts = new ArrayList<>();

    private int selectedSimSubId = -1;
    private String selectedSimLabel = "";

    private ActivityResultLauncher<String[]> phonePermLauncher;

    public static void open(Context context) {
        context.startActivity(new Intent(context, CampaignCreateActivity.class));
    }

    public static void openForList(Context context, long listId, String listName) {
        Intent i = new Intent(context, CampaignCreateActivity.class);
        i.putExtra(EXTRA_LIST_ID, listId);
        i.putExtra(EXTRA_LIST_NAME, listName);
        context.startActivity(i);
    }

    public static void openForContacts(Context context, long[] contactIds) {
        Intent i = new Intent(context, CampaignCreateActivity.class);
        i.putExtra(EXTRA_SELECTED_CONTACT_IDS, contactIds);
        context.startActivity(i);
    }

    public static void openForExcelDraft(Context context) {
        Intent i = new Intent(context, CampaignCreateActivity.class);
        i.putExtra(EXTRA_FROM_EXCEL_IMPORT, true);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_campaign_create);

        contactRepo = new ContactRepository(this);
        phonePermLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> refreshDefaultSim(true));

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tilName = findViewById(R.id.til_campaign_name);
        tilMessage = findViewById(R.id.til_message);
        etName = findViewById(R.id.et_campaign_name);
        etMessage = findViewById(R.id.et_message);
        rbAll = findViewById(R.id.rb_all_contacts);
        rbList = findViewById(R.id.rb_contact_list);
        rbSelected = findViewById(R.id.rb_selected_contacts);
        rbExcel = findViewById(R.id.rb_excel_import);
        rbModeSame = findViewById(R.id.rb_mode_same);
        rbModeIndividual = findViewById(R.id.rb_mode_individual);
        tvSourceSummary = findViewById(R.id.tv_source_summary);
        tvSegmentInfo = findViewById(R.id.tv_segment_info);
        tvIndividualNote = findViewById(R.id.tv_individual_note);
        tvSimSelected = findViewById(R.id.tv_sim_selected);
        layoutComposer = findViewById(R.id.layout_message_composer);
        btnPickSource = findViewById(R.id.btn_pick_source);

        setupVariableChips(findViewById(R.id.chip_group_vars));
        setupListeners();
        applyIncomingSourceExtras();
        refreshDefaultSim(false);
    }

    private void setupVariableChips(ChipGroup group) {
        for (String v : TEMPLATE_VARS) {
            Chip chip = new Chip(this);
            chip.setText("{" + v + "}");
            chip.setOnClickListener(view -> {
                String token = "{" + v + "}";
                int start = Math.max(0, etMessage.getSelectionStart());
                if (etMessage.getText() != null) {
                    etMessage.getText().insert(start, token);
                }
            });
            group.addView(chip);
        }
    }

    private void setupListeners() {
        RadioGroup rgSource = findViewById(R.id.rg_source);
        rgSource.setOnCheckedChangeListener((g, checkedId) -> {
            if (checkedId == R.id.rb_all_contacts) {
                sourceType = CampaignEntity.SOURCE_ALL_CONTACTS;
                sourceLabel = "All Contacts";
                btnPickSource.setVisibility(View.GONE);
                loadAllContacts();
            } else if (checkedId == R.id.rb_contact_list) {
                sourceType = CampaignEntity.SOURCE_CONTACT_LIST;
                btnPickSource.setVisibility(View.VISIBLE);
                btnPickSource.setText("Choose List");
                if (selectedListId <= 0) tvSourceSummary.setText("Tap 'Choose List' to select a contact list");
            } else if (checkedId == R.id.rb_selected_contacts) {
                sourceType = CampaignEntity.SOURCE_SELECTED_CONTACTS;
                btnPickSource.setVisibility(View.VISIBLE);
                btnPickSource.setText("Pick Contacts");
                if (selectedContactIds.isEmpty()) tvSourceSummary.setText("Tap 'Pick Contacts' to choose recipients");
            } else if (checkedId == R.id.rb_excel_import) {
                sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
                btnPickSource.setVisibility(View.VISIBLE);
                btnPickSource.setText("Import File");
                updateExcelSummary();
            }
        });

        btnPickSource.setOnClickListener(v -> {
            if (CampaignEntity.SOURCE_CONTACT_LIST.equals(sourceType)) {
                showListPicker();
            } else if (CampaignEntity.SOURCE_SELECTED_CONTACTS.equals(sourceType)) {
                showContactPicker();
            } else if (CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType)) {
                Intent i = new Intent(this, MainActivity.class);
                i.putExtra(MainActivity.EXTRA_NAV_TARGET, MainActivity.SECTION_IMPORT);
                startActivity(i);
            }
        });

        RadioGroup rgMode = findViewById(R.id.rg_mode);
        rgMode.setOnCheckedChangeListener((g, checkedId) -> {
            boolean isSame = (checkedId == R.id.rb_mode_same);
            layoutComposer.setVisibility(isSame ? View.VISIBLE : View.GONE);
            tvIndividualNote.setVisibility(isSame ? View.GONE : View.VISIBLE);
        });

        etMessage.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String txt = s != null ? s.toString() : "";
                SmsSegmentCalculator.SegmentInfo info = SmsSegmentCalculator.calculate(txt);
                tvSegmentInfo.setText(info.charCount + " chars · " + info.encoding + " · " + info.segments + " segment(s)");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        findViewById(R.id.card_select_sim).setOnClickListener(v -> showSimPicker());
        findViewById(R.id.btn_preview).setOnClickListener(v -> buildDraftAndOpenPreview());
    }

    private void applyIncomingSourceExtras() {
        Intent i = getIntent();
        if (i.getBooleanExtra(EXTRA_FROM_EXCEL_IMPORT, false)) {
            rbExcel.setChecked(true);
            rbModeIndividual.setChecked(true);
            sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
            sourceLabel = ImportSessionHolder.getSourceFileName();
            if (TextUtils.isEmpty(etName.getText())) {
                etName.setText("Import: " + sourceLabel);
            }
            updateExcelSummary();
        } else if (i.getLongExtra(EXTRA_LIST_ID, -1L) > 0) {
            selectedListId = i.getLongExtra(EXTRA_LIST_ID, -1L);
            sourceLabel = i.getStringExtra(EXTRA_LIST_NAME);
            if (TextUtils.isEmpty(sourceLabel)) sourceLabel = "Contact List";
            rbList.setChecked(true);
            loadListMembers(selectedListId);
        } else if (i.hasExtra(EXTRA_SELECTED_CONTACT_IDS)) {
            long[] arr = i.getLongArrayExtra(EXTRA_SELECTED_CONTACT_IDS);
            if (arr != null && arr.length > 0) {
                selectedContactIds.clear();
                for (long id : arr) selectedContactIds.add(id);
                sourceLabel = selectedContactIds.size() + " selected contacts";
                rbSelected.setChecked(true);
                loadSelectedContacts();
            } else {
                btnPickSource.setVisibility(View.GONE);
                loadAllContacts();
            }
        } else {
            btnPickSource.setVisibility(View.GONE);
            loadAllContacts();
        }
    }

    private void loadAllContacts() {
        contactRepo.getAllContactsSync(list -> {
            resolvedContacts.clear();
            if (list != null) resolvedContacts.addAll(list);
            tvSourceSummary.setText(resolvedContacts.size() + " contact(s) loaded");
        });
    }

    private void loadListMembers(long listId) {
        contactRepo.getListMembersSync(listId, list -> {
            resolvedContacts.clear();
            if (list != null) resolvedContacts.addAll(list);
            tvSourceSummary.setText(sourceLabel + " (" + resolvedContacts.size() + " contacts)");
        });
    }

    private void loadSelectedContacts() {
        contactRepo.getAllContactsSync(all -> {
            Set<Long> set = new HashSet<>(selectedContactIds);
            resolvedContacts.clear();
            if (all != null) {
                for (ContactEntity c : all) {
                    if (set.contains(c.contactId)) resolvedContacts.add(c);
                }
            }
            sourceLabel = resolvedContacts.size() + " selected contacts";
            tvSourceSummary.setText(sourceLabel);
        });
    }

    private void updateExcelSummary() {
        List<SpreadsheetImportAnalyzer.ParsedRow> rows = ImportSessionHolder.getCampaignDraftRows();
        sourceLabel = TextUtils.isEmpty(ImportSessionHolder.getSourceFileName())
                ? "Excel Import" : ImportSessionHolder.getSourceFileName();
        if (rows.isEmpty()) {
            tvSourceSummary.setText("No imported campaign rows yet. Tap 'Import File'.");
        } else {
            tvSourceSummary.setText(sourceLabel + " (" + rows.size() + " ready rows)");
        }
    }

    private void showListPicker() {
        contactRepo.getAllListsSync(lists -> {
            if (lists == null || lists.isEmpty()) {
                ToastUtil.show(this, "No contact lists yet. Create one in Contacts > Contact Lists.");
                return;
            }
            String[] names = new String[lists.size()];
            for (int i = 0; i < lists.size(); i++) names[i] = lists.get(i).listName;
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Select Contact List")
                    .setItems(names, (d, which) -> {
                        ContactListEntity chosen = lists.get(which);
                        selectedListId = chosen.listId;
                        sourceLabel = chosen.listName;
                        loadListMembers(chosen.listId);
                    })
                    .show();
        });
    }

    private void showContactPicker() {
        contactRepo.getAllContactsSync(all -> {
            if (all == null || all.isEmpty()) {
                ToastUtil.show(this, "No contacts available yet.");
                return;
            }
            String[] labels = new String[all.size()];
            boolean[] checked = new boolean[all.size()];
            Set<Long> pre = new HashSet<>(selectedContactIds);
            for (int i = 0; i < all.size(); i++) {
                ContactEntity c = all.get(i);
                labels[i] = c.name + " (" + c.phoneNumber + ")";
                checked[i] = pre.contains(c.contactId);
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Select Recipients")
                    .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                    .setPositiveButton(R.string.ok, (d, w) -> {
                        selectedContactIds.clear();
                        resolvedContacts.clear();
                        for (int i = 0; i < all.size(); i++) {
                            if (checked[i]) {
                                selectedContactIds.add(all.get(i).contactId);
                                resolvedContacts.add(all.get(i));
                            }
                        }
                        sourceLabel = resolvedContacts.size() + " selected contacts";
                        tvSourceSummary.setText(sourceLabel);
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void refreshDefaultSim(boolean promptIfMultiple) {
        if (!SimManager.hasPhoneStatePermission(this)) {
            tvSimSelected.setText("Tap to grant Phone permission & choose SIM");
            return;
        }
        List<SimManager.SimOption> sims = SimManager.getActiveSims(this);
        if (sims.isEmpty()) {
            selectedSimSubId = -1;
            selectedSimLabel = "";
            tvSimSelected.setText("No active SIM detected (draft can still be saved)");
            return;
        }
        int savedDefault = SettingManager.getDefaultSimSubId();
        for (SimManager.SimOption s : sims) {
            if (s.subscriptionId == savedDefault) {
                selectedSimSubId = s.subscriptionId;
                selectedSimLabel = s.label;
                tvSimSelected.setText(selectedSimLabel);
                return;
            }
        }
        if (sims.size() == 1) {
            selectedSimSubId = sims.get(0).subscriptionId;
            selectedSimLabel = sims.get(0).label;
            tvSimSelected.setText(selectedSimLabel + " (confirm in Preview)");
        } else if (promptIfMultiple) {
            showSimPicker();
        } else {
            selectedSimSubId = sims.get(0).subscriptionId;
            selectedSimLabel = sims.get(0).label;
            tvSimSelected.setText(selectedSimLabel);
        }
    }

    private void showSimPicker() {
        if (!SimManager.hasPhoneStatePermission(this)) {
            phonePermLauncher.launch(new String[]{
                    Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.SEND_SMS
            });
            return;
        }
        List<SimManager.SimOption> sims = SimManager.getActiveSims(this);
        if (sims.isEmpty()) {
            ToastUtil.show(this, R.string.error_no_sim);
            return;
        }
        String[] labels = new String[sims.size()];
        int checked = 0;
        for (int i = 0; i < sims.size(); i++) {
            labels[i] = sims.get(i).label;
            if (sims.get(i).subscriptionId == selectedSimSubId) checked = i;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.select_sim_dialog_title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    selectedSimSubId = sims.get(which).subscriptionId;
                    selectedSimLabel = sims.get(which).label;
                    tvSimSelected.setText(selectedSimLabel);
                    d.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void buildDraftAndOpenPreview() {
        tilName.setError(null);
        tilMessage.setError(null);

        String name = etName.getText() != null ? etName.getText().toString().trim() : "";
        if (name.isEmpty()) {
            tilName.setError("Campaign name is required");
            return;
        }

        boolean isSameMode = rbModeSame.isChecked();
        String template = etMessage.getText() != null ? etMessage.getText().toString().trim() : "";
        if (isSameMode && template.isEmpty()) {
            tilMessage.setError("Enter a message template");
            return;
        }

        if (isSameMode) {
            Set<String> validKeys = new HashSet<>(Arrays.asList(TEMPLATE_VARS));
            if (CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType)) {
                validKeys.add("message");
                for (String t : ImportSessionHolder.getTitles()) validKeys.add(t);
            }
            List<String> unknownVars = TextParser.findUnresolvedVariables(template, validKeys);
            if (!unknownVars.isEmpty()) {
                tilMessage.setError("Unknown variable(s): " + TextUtils.join(", ", unknownVars));
                return;
            }
        }

        CampaignDraftHolder.Draft draft = new CampaignDraftHolder.Draft();
        draft.campaignName = name;
        draft.messageMode = isSameMode ? CampaignEntity.MODE_SAME : CampaignEntity.MODE_INDIVIDUAL;
        draft.sourceType = sourceType;
        draft.sourceLabel = sourceLabel;
        draft.templateText = isSameMode ? template : "";
        draft.selectedSimSubId = selectedSimSubId;
        draft.selectedSimLabel = selectedSimLabel;
        draft.delayMs = SettingManager.getDelay();
        draft.randomizeDelay = SettingManager.isRandomizeDelay();

        Set<String> seen = new HashSet<>();
        if (CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType)) {
            List<SpreadsheetImportAnalyzer.ParsedRow> excelRows = ImportSessionHolder.getCampaignDraftRows();
            if (excelRows.isEmpty()) {
                ToastUtil.show(this, "Import a spreadsheet first.");
                return;
            }
            for (SpreadsheetImportAnalyzer.ParsedRow pr : excelRows) {
                Map<String, String> vars = new HashMap<>(pr.rawRow);
                vars.put("name", pr.name);
                vars.put("phone", pr.phoneNumber);
                vars.put("department", pr.department);
                vars.put("designation", pr.designation);
                vars.put("employeeId", pr.employeeId);
                String body = isSameMode ? TextParser.parseTemplate(template, vars) : pr.message;
                addDraftRecipient(draft, seen, null, pr.name, pr.phoneNumber, body);
            }
        } else {
            if (resolvedContacts.isEmpty()) {
                ToastUtil.show(this, "No recipients found for this source.");
                return;
            }
            for (ContactEntity c : resolvedContacts) {
                Map<String, String> vars = new HashMap<>();
                vars.put("name", c.name);
                vars.put("phone", c.phoneNumber);
                vars.put("email", c.email != null ? c.email : "");
                vars.put("employeeId", c.employeeId != null ? c.employeeId : "");
                vars.put("designation", c.designation != null ? c.designation : "");
                vars.put("department", c.department != null ? c.department : "");
                vars.put("organization", c.organization != null ? c.organization : "");
                String body = isSameMode ? TextParser.parseTemplate(template, vars) : "";
                addDraftRecipient(draft, seen, c.contactId, c.name, c.phoneNumber, body);
            }
        }

        CampaignDraftHolder.setDraft(draft);
        startActivity(new Intent(this, CampaignPreviewActivity.class));
    }

    private void addDraftRecipient(CampaignDraftHolder.Draft draft, Set<String> seen,
                                   Long contactId, String name, String rawPhone, String body) {
        CampaignDraftHolder.DraftRecipient r = new CampaignDraftHolder.DraftRecipient();
        r.contactId = contactId;
        r.name = name != null ? name : "";
        r.phoneNumber = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(rawPhone);
        r.normalizedPhone = PhoneNumberUtils.normalizeForComparison(r.phoneNumber);
        r.message = body != null ? body.trim() : "";
        r.segments = Math.max(1, SmsSegmentCalculator.calculate(r.message).segments);

        if (!PhoneNumberUtils.isValidPhoneNumber(r.phoneNumber)) {
            r.valid = false;
            r.issue = "Invalid phone number";
        } else if (seen.contains(r.normalizedPhone)) {
            r.duplicate = true;
            r.valid = false;
            r.issue = "Duplicate mobile number";
        } else {
            seen.add(r.normalizedPhone);
            if (CampaignEntity.MODE_INDIVIDUAL.equals(draft.messageMode) && r.message.isEmpty()) {
                r.valid = false;
                r.issue = "Empty message (tap in Preview to edit)";
            }
        }
        draft.recipients.add(r);
    }
}
