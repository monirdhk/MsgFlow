/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.monir.msgflow.R;
import com.monir.msgflow.data.CampaignDraftHolder;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.data.ImportSessionHolder;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.data.SpreadsheetImportAnalyzer;
import com.monir.msgflow.data.TemplateManager;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.services.SimManager;
import com.monir.msgflow.util.NumberPasteParser;
import com.monir.msgflow.util.PhoneNumberUtils;
import com.monir.msgflow.util.SmsSegmentCalculator;
import com.monir.msgflow.util.TextParser;
import com.monir.msgflow.util.ToastUtil;

public class CampaignCreateActivity extends AppCompatActivity {
    public static final String EXTRA_LIST_ID = "extra_list_id";
    public static final String EXTRA_LIST_NAME = "extra_list_name";
    public static final String EXTRA_SELECTED_CONTACT_IDS = "extra_selected_contact_ids";
    public static final String EXTRA_FROM_EXCEL_IMPORT = "extra_from_excel_import";
    public static final String EXTRA_REUSE_CAMPAIGN = "extra_reuse_campaign";

    private static final String[] TEMPLATE_VARS = {
            "name", "phone", "notes", "note", "email",
            "organization", "department", "designation", "id", "employeeId"
    };

    private ContactRepository contactRepo;
    private TextInputLayout tilName, tilMessage, tilPastedNumbers;
    private TextInputEditText etName, etMessage, etPastedNumbers;
    private ChipGroup chipGroupSource, chipGroupSims;
    private Chip chipSourceAll, chipSourceList, chipSourceSelected, chipSourcePaste, chipSourceExcel;
    private RadioButton rbModeSame, rbModeIndividual;
    private View layoutExcelMode, layoutComposer, cardLivePreview, layoutSimFallback;
    private TextView tvSourceSummary, tvSegmentInfo, tvSmsCount, tvIndividualNote;
    private TextView tvLivePreviewTitle, tvLivePreviewBody, tvSimSelected;
    private MaterialButton btnPickSource;

    private String sourceType = CampaignEntity.SOURCE_ALL_CONTACTS;
    private String sourceLabel = "All Contacts";
    private long selectedListId = -1L;
    private final List<Long> selectedContactIds = new ArrayList<>();
    private final List<ContactEntity> resolvedContacts = new ArrayList<>();
    private final List<NumberPasteParser.PastedEntry> parsedPastedNumbers = new ArrayList<>();

    private int selectedSimSubId = -1;
    private String selectedSimLabel = "";
    private int preferredSimSubId = -1;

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

    public static void openForReuse(Context context, CampaignDraftHolder.ReusePayload payload) {
        CampaignDraftHolder.setPendingReuse(payload);
        Intent i = new Intent(context, CampaignCreateActivity.class);
        i.putExtra(EXTRA_REUSE_CAMPAIGN, true);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SettingManager.init(this);
        setContentView(R.layout.activity_campaign_create);

        contactRepo = new ContactRepository(this);
        phonePermLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> refreshInlineSims());

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tilName = findViewById(R.id.til_campaign_name);
        tilMessage = findViewById(R.id.til_message);
        tilPastedNumbers = findViewById(R.id.til_pasted_numbers);
        etName = findViewById(R.id.et_campaign_name);
        etMessage = findViewById(R.id.et_message);
        etPastedNumbers = findViewById(R.id.et_pasted_numbers);

        chipGroupSource = findViewById(R.id.chip_group_source);
        chipSourceAll = findViewById(R.id.chip_source_all);
        chipSourceList = findViewById(R.id.chip_source_list);
        chipSourceSelected = findViewById(R.id.chip_source_selected);
        chipSourcePaste = findViewById(R.id.chip_source_paste);
        chipSourceExcel = findViewById(R.id.chip_source_excel);

        layoutExcelMode = findViewById(R.id.layout_excel_mode);
        rbModeSame = findViewById(R.id.rb_mode_same);
        rbModeIndividual = findViewById(R.id.rb_mode_individual);
        layoutComposer = findViewById(R.id.layout_message_composer);
        cardLivePreview = findViewById(R.id.card_live_preview);
        tvLivePreviewTitle = findViewById(R.id.tv_live_preview_title);
        tvLivePreviewBody = findViewById(R.id.tv_live_preview_body);

        tvSourceSummary = findViewById(R.id.tv_source_summary);
        tvSegmentInfo = findViewById(R.id.tv_segment_info);
        tvSmsCount = findViewById(R.id.tv_sms_count);
        tvIndividualNote = findViewById(R.id.tv_individual_note);
        btnPickSource = findViewById(R.id.btn_pick_source);

        chipGroupSims = findViewById(R.id.chip_group_sims);
        layoutSimFallback = findViewById(R.id.layout_sim_fallback);
        tvSimSelected = findViewById(R.id.tv_sim_selected);

        setupVariableChips(findViewById(R.id.chip_group_vars));
        setupListeners();
        applyIncomingSourceExtras();
        refreshInlineSims();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshInlineSims();
    }

    private void setupVariableChips(ChipGroup group) {
        group.removeAllViews();
        addQuickVarChip(group, R.string.chip_var_name, "name");
        addQuickVarChip(group, R.string.chip_var_phone, "phone");
        addQuickVarChip(group, R.string.chip_var_note, "notes");

        Chip moreChip = new Chip(this);
        moreChip.setText(R.string.chip_var_more);
        moreChip.setOnClickListener(v -> showMoreVariablesDialog());
        group.addView(moreChip);
    }

    private void addQuickVarChip(ChipGroup group, @StringRes int labelRes, String varName) {
        Chip chip = new Chip(this);
        chip.setText(labelRes);
        chip.setOnClickListener(v -> insertVariableToken(varName));
        group.addView(chip);
    }

    private void insertVariableToken(String varName) {
        if (etMessage == null) return;
        etMessage.requestFocus();
        Editable editable = etMessage.getText();
        if (editable == null) return;
        String token = "{" + varName + "}";
        int len = editable.length();
        int rawStart = etMessage.getSelectionStart();
        int rawEnd = etMessage.getSelectionEnd();
        int start = rawStart < 0 ? len : Math.min(rawStart, len);
        int end = rawEnd < 0 ? len : Math.min(rawEnd, len);
        editable.replace(Math.min(start, end), Math.max(start, end), token);
    }

    private void showMoreVariablesDialog() {
        if (isFinishing() || isDestroyed()) return;
        List<String> labels = new ArrayList<>();
        List<String> keys = new ArrayList<>();

        addDialogVarOption(labels, keys, getString(R.string.var_label_email), "email");
        addDialogVarOption(labels, keys, getString(R.string.var_label_organization), "organization");
        addDialogVarOption(labels, keys, getString(R.string.var_label_group), "department");
        addDialogVarOption(labels, keys, getString(R.string.var_label_role), "designation");
        addDialogVarOption(labels, keys, getString(R.string.var_label_id), "id");

        if (CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType)) {
            Set<String> builtIn = new HashSet<>(Arrays.asList(
                    "name", "phone", "mobile", "number", "message",
                    "notes", "note", "email", "organization",
                    "department", "designation", "id", "employeeid"
            ));
            for (String col : ImportSessionHolder.getTitles()) {
                if (col == null) continue;
                String trimmed = col.trim();
                if (!trimmed.isEmpty() && !builtIn.contains(trimmed.toLowerCase(Locale.ROOT))) {
                    builtIn.add(trimmed.toLowerCase(Locale.ROOT));
                    addDialogVarOption(labels, keys,
                            getString(R.string.var_label_custom_column, trimmed), trimmed);
                }
            }
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.more_variables_title)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which >= 0 && which < keys.size()) {
                        insertVariableToken(keys.get(which));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void addDialogVarOption(List<String> labels, List<String> keys, String label, String key) {
        labels.add(label);
        keys.add(key);
    }

    private void setupListeners() {
        chipGroupSource.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            onSourceChipChanged(checkedIds.get(0));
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
        rgMode.setOnCheckedChangeListener((g, checkedId) -> updateComposerModeVisibility());

        etMessage.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String txt = s != null ? s.toString() : "";
                updateMessageCounter(txt);
                updateLiveExamplePreview();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        etPastedNumbers.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshPastedNumbersSummary();
                updateLiveExamplePreview();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        findViewById(R.id.btn_templates).setOnClickListener(v -> showTemplatesDialog());
        findViewById(R.id.btn_save_template).setOnClickListener(v -> showSaveTemplateDialog());
        layoutSimFallback.setOnClickListener(v -> requestSimPermissionOrRefresh());
        findViewById(R.id.btn_preview).setOnClickListener(v -> buildDraftAndOpenPreview());
    }

    private void onSourceChipChanged(int checkedId) {
        boolean isExcel = (checkedId == R.id.chip_source_excel);
        boolean isPaste = (checkedId == R.id.chip_source_paste);

        tilPastedNumbers.setVisibility(isPaste ? View.VISIBLE : View.GONE);
        layoutExcelMode.setVisibility(isExcel ? View.VISIBLE : View.GONE);
        if (!isExcel) {
            rbModeSame.setChecked(true);
        }
        updateComposerModeVisibility();

        if (checkedId == R.id.chip_source_all) {
            sourceType = CampaignEntity.SOURCE_ALL_CONTACTS;
            sourceLabel = getString(R.string.source_all_contacts);
            btnPickSource.setVisibility(View.GONE);
            loadAllContacts();
        } else if (checkedId == R.id.chip_source_list) {
            sourceType = CampaignEntity.SOURCE_CONTACT_LIST;
            btnPickSource.setVisibility(View.VISIBLE);
            btnPickSource.setText(R.string.choose_list);
            if (selectedListId <= 0) {
                tvSourceSummary.setText(R.string.select);
            } else {
                loadListMembers(selectedListId);
            }
        } else if (checkedId == R.id.chip_source_selected) {
            sourceType = CampaignEntity.SOURCE_SELECTED_CONTACTS;
            btnPickSource.setVisibility(View.VISIBLE);
            btnPickSource.setText(R.string.pick_contacts);
            if (selectedContactIds.isEmpty()) {
                tvSourceSummary.setText(R.string.no_recipients_selected);
            } else {
                loadSelectedContacts();
            }
        } else if (isPaste) {
            sourceType = CampaignEntity.SOURCE_PASTE_NUMBERS;
            sourceLabel = getString(R.string.source_paste_numbers);
            btnPickSource.setVisibility(View.GONE);
            refreshPastedNumbersSummary();
        } else if (isExcel) {
            sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
            btnPickSource.setVisibility(View.VISIBLE);
            btnPickSource.setText(R.string.import_file);
            updateExcelSummary();
        }
        updateLiveExamplePreview();
    }

    private void updateComposerModeVisibility() {
        boolean isSame = !CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType) || rbModeSame.isChecked();
        layoutComposer.setVisibility(isSame ? View.VISIBLE : View.GONE);
        tvIndividualNote.setVisibility(isSame ? View.GONE : View.VISIBLE);
    }

    private void applyIncomingSourceExtras() {
        Intent i = getIntent();
        if (i.getBooleanExtra(EXTRA_REUSE_CAMPAIGN, false)) {
            CampaignDraftHolder.ReusePayload payload = CampaignDraftHolder.consumePendingReuse();
            if (payload != null) {
                preferredSimSubId = payload.preferredSimSubId;
                if (!TextUtils.isEmpty(payload.suggestedName)) {
                    etName.setText(payload.suggestedName);
                }
                if (!TextUtils.isEmpty(payload.templateText)) {
                    etMessage.setText(payload.templateText);
                }
                if (!TextUtils.isEmpty(payload.pastedNumbersText)) {
                    etPastedNumbers.setText(payload.pastedNumbersText);
                    chipSourcePaste.setChecked(true);
                    onSourceChipChanged(R.id.chip_source_paste);
                    return;
                }
            }
        }

        if (i.getBooleanExtra(EXTRA_FROM_EXCEL_IMPORT, false)) {
            chipSourceExcel.setChecked(true);
            sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
            layoutExcelMode.setVisibility(View.VISIBLE);
            rbModeIndividual.setChecked(true);
            updateComposerModeVisibility();
            sourceLabel = ImportSessionHolder.getSourceFileName();
            if (TextUtils.isEmpty(etName.getText()) && !TextUtils.isEmpty(sourceLabel)) {
                etName.setText(sourceLabel);
            }
            btnPickSource.setVisibility(View.VISIBLE);
            btnPickSource.setText(R.string.import_file);
            updateExcelSummary();
        } else if (i.getLongExtra(EXTRA_LIST_ID, -1L) > 0) {
            selectedListId = i.getLongExtra(EXTRA_LIST_ID, -1L);
            sourceLabel = i.getStringExtra(EXTRA_LIST_NAME);
            if (TextUtils.isEmpty(sourceLabel)) sourceLabel = getString(R.string.source_contact_list);
            chipSourceList.setChecked(true);
            onSourceChipChanged(R.id.chip_source_list);
        } else if (i.hasExtra(EXTRA_SELECTED_CONTACT_IDS)) {
            long[] arr = i.getLongArrayExtra(EXTRA_SELECTED_CONTACT_IDS);
            if (arr != null && arr.length > 0) {
                selectedContactIds.clear();
                for (long id : arr) selectedContactIds.add(id);
                chipSourceSelected.setChecked(true);
                onSourceChipChanged(R.id.chip_source_selected);
            } else {
                chipSourceAll.setChecked(true);
                onSourceChipChanged(R.id.chip_source_all);
            }
        } else {
            chipSourceAll.setChecked(true);
            onSourceChipChanged(R.id.chip_source_all);
        }
    }

    private void loadAllContacts() {
        contactRepo.getAllContactsSync(list -> {
            if (isFinishing() || isDestroyed() || !CampaignEntity.SOURCE_ALL_CONTACTS.equals(sourceType)) return;
            resolvedContacts.clear();
            if (list != null) resolvedContacts.addAll(list);
            tvSourceSummary.setText(getString(R.string.member_count_format, resolvedContacts.size()));
            updateLiveExamplePreview();
        });
    }

    private void loadListMembers(long listId) {
        contactRepo.getListMembersSync(listId, list -> {
            if (isFinishing() || isDestroyed()
                    || !CampaignEntity.SOURCE_CONTACT_LIST.equals(sourceType)
                    || selectedListId != listId) {
                return;
            }
            resolvedContacts.clear();
            if (list != null) resolvedContacts.addAll(list);
            tvSourceSummary.setText(sourceLabel + " (" + resolvedContacts.size() + ")");
            updateLiveExamplePreview();
        });
    }

    private void loadSelectedContacts() {
        contactRepo.getAllContactsSync(all -> {
            if (isFinishing() || isDestroyed() || !CampaignEntity.SOURCE_SELECTED_CONTACTS.equals(sourceType)) return;
            Set<Long> set = new HashSet<>(selectedContactIds);
            resolvedContacts.clear();
            if (all != null) {
                for (ContactEntity c : all) {
                    if (set.contains(c.contactId)) resolvedContacts.add(c);
                }
            }
            sourceLabel = getString(R.string.recipients_format, resolvedContacts.size());
            tvSourceSummary.setText(sourceLabel);
            updateLiveExamplePreview();
        });
    }

    private void refreshPastedNumbersSummary() {
        String raw = etPastedNumbers.getText() != null ? etPastedNumbers.getText().toString() : "";
        parsedPastedNumbers.clear();
        parsedPastedNumbers.addAll(NumberPasteParser.parse(raw));
        if (parsedPastedNumbers.isEmpty()) {
            tvSourceSummary.setText(R.string.paste_numbers_empty);
        } else {
            tilPastedNumbers.setError(null);
            tvSourceSummary.setText(getString(R.string.paste_numbers_count, parsedPastedNumbers.size()));
        }
    }

    private void updateExcelSummary() {
        List<SpreadsheetImportAnalyzer.ParsedRow> rows = ImportSessionHolder.getCampaignDraftRows();
        sourceLabel = TextUtils.isEmpty(ImportSessionHolder.getSourceFileName())
                ? getString(R.string.source_excel_import) : ImportSessionHolder.getSourceFileName();
        if (rows.isEmpty()) {
            tvSourceSummary.setText(R.string.error_import_data_first);
        } else {
            tvSourceSummary.setText(sourceLabel + " (" + rows.size() + ")");
        }
    }

    private static String safePreviewSnippet(String text, int maxChars) {
        if (text == null || text.isEmpty()) return "";
        if (text.length() <= maxChars) return text;
        int cut = maxChars;
        if (Character.isHighSurrogate(text.charAt(cut - 1))) {
            cut--;
        }
        return text.substring(0, Math.max(0, cut)) + "…";
    }

    private void showTemplatesDialog() {
        if (isFinishing() || isDestroyed()) return;
        List<TemplateManager.MessageTemplate> templates = TemplateManager.getTemplates(this);
        if (templates.isEmpty()) {
            ToastUtil.show(this, R.string.templates_empty);
            return;
        }
        String[] titles = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) {
            TemplateManager.MessageTemplate t = templates.get(i);
            String title = safe(t.title);
            String preview = safePreviewSnippet(safe(t.body), 48);
            titles[i] = title.isEmpty() ? preview : (title + "\n" + preview);
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.templates_dialog_title)
                .setItems(titles, (d, which) -> {
                    if (which < 0 || which >= templates.size() || etMessage == null) return;
                    TemplateManager.MessageTemplate chosen = templates.get(which);
                    String body = safe(chosen.body);
                    etMessage.setText(body);
                    Editable editable = etMessage.getText();
                    if (editable != null) {
                        etMessage.setSelection(editable.length());
                    }
                })
                .setNeutralButton(R.string.delete, (d, w) -> showDeleteTemplateDialog(templates))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showDeleteTemplateDialog(List<TemplateManager.MessageTemplate> templates) {
        if (isFinishing() || isDestroyed() || templates == null || templates.isEmpty()) return;
        String[] titles = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) titles[i] = safe(templates.get(i).title);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete)
                .setItems(titles, (d, which) -> {
                    if (which >= 0 && which < templates.size()) {
                        TemplateManager.deleteTemplate(this, templates.get(which).id);
                        ToastUtil.show(this, R.string.template_deleted);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showSaveTemplateDialog() {
        if (isFinishing() || isDestroyed() || etMessage == null) return;
        String body = etMessage.getText() != null ? etMessage.getText().toString().trim() : "";
        if (body.isEmpty()) {
            ToastUtil.show(this, R.string.template_empty_error);
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_text, null);
        TextInputLayout inputLayout = view.findViewById(R.id.edit_text_container);
        if (inputLayout != null) {
            inputLayout.setHint(R.string.save_template_name_hint);
        }
        EditText field = view.findViewById(R.id.edit_text);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.save_template_title)
                .setView(view)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String title = field != null && field.getText() != null ? field.getText().toString().trim() : "";
                    if (title.isEmpty()) {
                        title = safePreviewSnippet(body, 24);
                    }
                    TemplateManager.addTemplate(this, title, body);
                    ToastUtil.show(this, R.string.template_saved);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showListPicker() {
        contactRepo.getAllListsSync(lists -> {
            if (isFinishing() || isDestroyed()) return;
            if (lists == null || lists.isEmpty()) {
                ToastUtil.show(this, R.string.empty_lists);
                return;
            }
            String[] names = new String[lists.size()];
            for (int i = 0; i < lists.size(); i++) names[i] = safe(lists.get(i).listName);
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.source_contact_list)
                    .setItems(names, (d, which) -> {
                        if (which >= 0 && which < lists.size()) {
                            ContactListEntity chosen = lists.get(which);
                            selectedListId = chosen.listId;
                            sourceLabel = chosen.listName;
                            loadListMembers(chosen.listId);
                        }
                    })
                    .show();
        });
    }

    private void showContactPicker() {
        contactRepo.getAllContactsSync(all -> {
            if (isFinishing() || isDestroyed()) return;
            if (all == null || all.isEmpty()) {
                ToastUtil.show(this, R.string.empty_contacts);
                return;
            }
            String[] labels = new String[all.size()];
            boolean[] checked = new boolean[all.size()];
            Set<Long> pre = new HashSet<>(selectedContactIds);
            for (int i = 0; i < all.size(); i++) {
                ContactEntity c = all.get(i);
                labels[i] = safe(c.name) + " (" + safe(c.phoneNumber) + ")";
                checked[i] = pre.contains(c.contactId);
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.pick_contacts)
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
                        sourceLabel = getString(R.string.recipients_format, resolvedContacts.size());
                        tvSourceSummary.setText(sourceLabel);
                        updateLiveExamplePreview();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void refreshInlineSims() {
        if (!SimManager.hasPhoneStatePermission(this)) {
            chipGroupSims.setVisibility(View.GONE);
            layoutSimFallback.setVisibility(View.VISIBLE);
            tvSimSelected.setText(R.string.sim_tap_to_grant);
            return;
        }
        List<SimManager.SimOption> sims = SimManager.getActiveSims(this);
        if (sims.isEmpty()) {
            selectedSimSubId = -1;
            selectedSimLabel = "";
            chipGroupSims.setVisibility(View.GONE);
            layoutSimFallback.setVisibility(View.VISIBLE);
            tvSimSelected.setText(R.string.sim_none_detected);
            return;
        }

        layoutSimFallback.setVisibility(View.GONE);
        chipGroupSims.setVisibility(View.VISIBLE);
        chipGroupSims.removeAllViews();

        int targetSubId = selectedSimSubId >= 0 ? selectedSimSubId
                : (preferredSimSubId >= 0 ? preferredSimSubId : SettingManager.getDefaultSimSubId());
        int matchedIndex = 0;
        for (int i = 0; i < sims.size(); i++) {
            if (sims.get(i).subscriptionId == targetSubId) {
                matchedIndex = i;
                break;
            }
        }

        for (int i = 0; i < sims.size(); i++) {
            SimManager.SimOption sim = sims.get(i);
            Chip chip = new Chip(this);
            chip.setId(View.generateViewId());
            chip.setCheckable(true);
            chip.setCheckedIconVisible(true);
            chip.setChipIconResource(R.drawable.ic_sim);
            chip.setText(sim.label);
            chip.setOnClickListener(v -> {
                selectedSimSubId = sim.subscriptionId;
                selectedSimLabel = sim.label;
            });
            chipGroupSims.addView(chip);
            if (i == matchedIndex) {
                chip.setChecked(true);
                selectedSimSubId = sim.subscriptionId;
                selectedSimLabel = sim.label;
            }
        }
    }

    private void requestSimPermissionOrRefresh() {
        if (!SimManager.hasRequiredSendingPermissions(this)) {
            List<String> perms = new ArrayList<>();
            perms.add(Manifest.permission.READ_PHONE_STATE);
            perms.add(Manifest.permission.SEND_SMS);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS);
            }
            phonePermLauncher.launch(perms.toArray(new String[0]));
        } else {
            refreshInlineSims();
        }
    }

    private void buildDraftAndOpenPreview() {
        tilName.setError(null);
        tilMessage.setError(null);

        String name = etName.getText() != null ? etName.getText().toString().trim() : "";
        if (name.isEmpty()) {
            name = generateDefaultCampaignName();
        }

        boolean isSameMode = !CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType) || rbModeSame.isChecked();
        String template = etMessage.getText() != null ? etMessage.getText().toString().trim() : "";
        if (isSameMode && template.isEmpty()) {
            tilMessage.setError(getString(R.string.error_edit_content_first));
            return;
        }

        if (isSameMode) {
            Set<String> validKeys = new HashSet<>(Arrays.asList(TEMPLATE_VARS));
            if (CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType)) {
                validKeys.add("message");
                Collections.addAll(validKeys, ImportSessionHolder.getTitles());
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
                ToastUtil.show(this, R.string.error_import_data_first);
                return;
            }
            for (SpreadsheetImportAnalyzer.ParsedRow pr : excelRows) {
                Map<String, String> vars = buildExcelVars(pr);
                String body = isSameMode ? TextParser.parseTemplate(template, vars) : pr.message;
                addDraftRecipient(draft, seen, null, pr.name, pr.phoneNumber, body);
            }
        } else if (CampaignEntity.SOURCE_PASTE_NUMBERS.equals(sourceType)) {
            refreshPastedNumbersSummary();
            if (parsedPastedNumbers.isEmpty()) {
                tilPastedNumbers.setError(getString(R.string.paste_numbers_empty));
                return;
            }
            tilPastedNumbers.setError(null);
            for (NumberPasteParser.PastedEntry entry : parsedPastedNumbers) {
                Map<String, String> vars = new HashMap<>();
                vars.put("name", safe(entry.name));
                vars.put("phone", safe(entry.phoneNumber));
                vars.put("notes", "");
                vars.put("note", "");
                String body = TextParser.parseTemplate(template, vars);
                addDraftRecipient(draft, seen, null, entry.name, entry.phoneNumber, body);
            }
        } else {
            if (resolvedContacts.isEmpty()) {
                ToastUtil.show(this, R.string.no_recipients_selected);
                return;
            }
            for (ContactEntity c : resolvedContacts) {
                Map<String, String> vars = buildContactVars(c);
                String body = isSameMode ? TextParser.parseTemplate(template, vars) : "";
                addDraftRecipient(draft, seen, c.contactId, c.name, c.phoneNumber, body);
            }
        }

        CampaignDraftHolder.setDraft(draft);
        startActivity(new Intent(this, CampaignPreviewActivity.class));
    }

    private String generateDefaultCampaignName() {
        String stamp = new SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()).format(new Date());
        if (CampaignEntity.SOURCE_CONTACT_LIST.equals(sourceType) && !TextUtils.isEmpty(sourceLabel)) {
            return sourceLabel + " · " + stamp;
        }
        return "SMS · " + stamp;
    }

    private Map<String, String> buildExcelVars(SpreadsheetImportAnalyzer.ParsedRow pr) {
        Map<String, String> vars = new HashMap<>(pr.rawRow);
        vars.put("name", safe(pr.name));
        vars.put("phone", safe(pr.phoneNumber));
        vars.put("email", safe(pr.email));
        vars.put("notes", safe(pr.notes));
        if (!vars.containsKey("note")) vars.put("note", safe(pr.notes));
        vars.put("organization", safe(pr.organization));
        vars.put("department", safe(pr.department));
        vars.put("designation", safe(pr.designation));
        vars.put("employeeId", safe(pr.employeeId));
        if (!vars.containsKey("id")) vars.put("id", safe(pr.employeeId));
        return vars;
    }

    private Map<String, String> buildContactVars(ContactEntity c) {
        Map<String, String> vars = new HashMap<>();
        vars.put("name", safe(c.name));
        vars.put("phone", safe(c.phoneNumber));
        vars.put("email", safe(c.email));
        vars.put("notes", safe(c.notes));
        vars.put("note", safe(c.notes));
        vars.put("employeeId", safe(c.employeeId));
        vars.put("id", safe(c.employeeId));
        vars.put("designation", safe(c.designation));
        vars.put("department", safe(c.department));
        vars.put("organization", safe(c.organization));
        return vars;
    }

    private void addDraftRecipient(CampaignDraftHolder.Draft draft, Set<String> seen,
                                   Long contactId, String name, String rawPhone, String body) {
        CampaignDraftHolder.DraftRecipient r = new CampaignDraftHolder.DraftRecipient();
        r.contactId = contactId;
        r.name = safe(name);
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

    private void updateMessageCounter(String txt) {
        SmsSegmentCalculator.SegmentInfo info = SmsSegmentCalculator.calculate(txt);
        if (info.charCount == 0) {
            tvSegmentInfo.setText(R.string.composer_char_initial);
        } else if (info.isUnicode) {
            tvSegmentInfo.setText(getString(
                    info.segments <= 1 ? R.string.composer_char_limit_unicode : R.string.composer_char_multi_unicode,
                    info.charCount));
        } else {
            tvSegmentInfo.setText(getString(
                    info.segments <= 1 ? R.string.composer_char_limit_standard : R.string.composer_char_multi_standard,
                    info.charCount));
        }
        tvSmsCount.setText(getString(R.string.composer_sms_count_format, info.segments));
        tvSmsCount.setTextColor(ContextCompat.getColor(this,
                info.segments > 0 ? R.color.status_info : R.color.status_neutral));
    }

    private void updateLiveExamplePreview() {
        String txt = etMessage.getText() != null ? etMessage.getText().toString().trim() : "";
        if (txt.isEmpty() || !txt.contains("{")) {
            cardLivePreview.setVisibility(View.GONE);
            return;
        }

        Map<String, String> sampleVars = new HashMap<>();
        String sampleWho = getString(R.string.live_preview_sample_name);

        if (CampaignEntity.SOURCE_EXCEL_IMPORT.equals(sourceType)) {
            List<SpreadsheetImportAnalyzer.ParsedRow> rows = ImportSessionHolder.getCampaignDraftRows();
            if (!rows.isEmpty()) {
                SpreadsheetImportAnalyzer.ParsedRow first = rows.get(0);
                sampleVars.putAll(buildExcelVars(first));
                if (!TextUtils.isEmpty(first.name)) sampleWho = first.name;
            }
        } else if (CampaignEntity.SOURCE_PASTE_NUMBERS.equals(sourceType)) {
            if (!parsedPastedNumbers.isEmpty()) {
                NumberPasteParser.PastedEntry first = parsedPastedNumbers.get(0);
                sampleVars.put("name", !TextUtils.isEmpty(first.name) ? first.name : sampleWho);
                sampleVars.put("phone", safe(first.phoneNumber));
                if (!TextUtils.isEmpty(first.name)) sampleWho = first.name;
            }
        } else if (!resolvedContacts.isEmpty()) {
            ContactEntity first = resolvedContacts.get(0);
            sampleVars.putAll(buildContactVars(first));
            if (!TextUtils.isEmpty(first.name)) sampleWho = first.name;
        }

        if (TextUtils.isEmpty(sampleVars.get("name"))) sampleVars.put("name", sampleWho);
        if (TextUtils.isEmpty(sampleVars.get("phone"))) sampleVars.put("phone", "01712345678");
        if (TextUtils.isEmpty(sampleVars.get("notes"))) sampleVars.put("notes", "VIP");
        if (TextUtils.isEmpty(sampleVars.get("note"))) sampleVars.put("note", sampleVars.get("notes"));
        if (TextUtils.isEmpty(sampleVars.get("email"))) sampleVars.put("email", "example@mail.com");
        if (TextUtils.isEmpty(sampleVars.get("organization"))) sampleVars.put("organization", "Dhaka");
        if (TextUtils.isEmpty(sampleVars.get("department"))) sampleVars.put("department", "Group A");
        if (TextUtils.isEmpty(sampleVars.get("designation"))) sampleVars.put("designation", "Member");
        if (TextUtils.isEmpty(sampleVars.get("id"))) sampleVars.put("id", "101");
        if (TextUtils.isEmpty(sampleVars.get("employeeId"))) sampleVars.put("employeeId", "101");

        String rendered = TextParser.parseTemplate(txt, sampleVars);
        tvLivePreviewTitle.setText(getString(R.string.live_preview_title, sampleWho));
        tvLivePreviewBody.setText(rendered);
        cardLivePreview.setVisibility(View.VISIBLE);
    }

    private static String safe(String val) {
        return val != null ? val : "";
    }
}
