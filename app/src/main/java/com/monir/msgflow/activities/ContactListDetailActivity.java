/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.LiveData;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.monir.msgflow.R;
import com.monir.msgflow.adapters.ContactAdapter;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.util.ToastUtil;

public class ContactListDetailActivity extends AppCompatActivity {
    public static final String EXTRA_LIST_ID = "extra_list_id";

    private ContactRepository repository;
    private ContactAdapter adapter;
    private long listId;
    private ContactListEntity currentList;

    private MaterialToolbar toolbar;
    private TextView tvDescription, tvEmpty;
    private LiveData<List<ContactEntity>> membersLive;
    private final List<ContactEntity> currentMembers = new ArrayList<>();
    private boolean pendingExportXlsx = true;

    public static void open(Context context, long listId) {
        Intent i = new Intent(context, ContactListDetailActivity.class);
        i.putExtra(EXTRA_LIST_ID, listId);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_contact_list_detail);

        listId = getIntent().getLongExtra(EXTRA_LIST_ID, 0L);
        if (listId <= 0) {
            finish();
            return;
        }
        repository = new ContactRepository(this);

        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        tvDescription = findViewById(R.id.tv_list_description);
        tvEmpty = findViewById(R.id.tv_empty);
        TextInputEditText etSearch = findViewById(R.id.et_search);
        RecyclerView rv = findViewById(R.id.rv_members);

        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ContactAdapter();
        rv.setAdapter(adapter);
        adapter.setListener(new ContactAdapter.Listener() {
            @Override
            public void onContactClick(ContactEntity contact) {
                ContactDetailActivity.open(ContactListDetailActivity.this, contact.contactId);
            }

            @Override
            public void onContactLongClick(ContactEntity contact) {
                new MaterialAlertDialogBuilder(ContactListDetailActivity.this)
                        .setTitle(R.string.remove_from_list)
                        .setMessage("Remove \"" + contact.name + "\" from this list? The contact will remain in All Contacts.")
                        .setPositiveButton(R.string.yes, (d, w) ->
                                repository.removeContactFromList(listId, contact.contactId,
                                        () -> ToastUtil.show(ContactListDetailActivity.this, "Removed from list.")))
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            }

            @Override
            public void onSelectionChanged(int selectedCount) {
            }
        });

        findViewById(R.id.fab_add_members).setOnClickListener(v -> showAddMembersDialog());
        findViewById(R.id.btn_rename_list).setOnClickListener(v -> showRenameDialog());
        findViewById(R.id.btn_delete_list).setOnClickListener(v -> confirmDeleteList());
        androidx.activity.result.ActivityResultLauncher<Intent> exportLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                        exportListToUri(result.getData().getData());
                    }
                });

        findViewById(R.id.btn_export_list).setOnClickListener(v -> {
            if (currentMembers.isEmpty()) {
                ToastUtil.show(this, "No contacts in this list to export.");
                return;
            }
            String[] options = {"Excel (.xlsx)", "CSV (UTF-8)"};
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.export_contacts)
                    .setItems(options, (d, which) -> {
                        pendingExportXlsx = (which == 0);
                        String base = currentList != null ? currentList.listName.replaceAll("[^A-Za-z0-9_-]", "_") : "list";
                        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType(pendingExportXlsx
                                ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                : "text/csv");
                        i.putExtra(Intent.EXTRA_TITLE, base + (pendingExportXlsx ? ".xlsx" : ".csv"));
                        exportLauncher.launch(i);
                    })
                    .show();
        });
        findViewById(R.id.btn_send_campaign).setOnClickListener(v ->
                CampaignCreateActivity.openForList(this, listId, currentList != null ? currentList.listName : "Contact List"));

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                observeMembers(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        repository.observeList(listId).observe(this, list -> {
            if (list == null) return;
            currentList = list;
            toolbar.setTitle(list.listName);
            tvDescription.setText(TextUtils.isEmpty(list.description) ? "Custom contact list" : list.description);
        });

        observeMembers("");
    }

    private void observeMembers(String query) {
        if (membersLive != null) membersLive.removeObservers(this);
        membersLive = repository.observeListMembers(listId, query);
        membersLive.observe(this, members -> {
            currentMembers.clear();
            if (members != null) currentMembers.addAll(members);
            adapter.setItems(members);
            tvEmpty.setVisibility(currentMembers.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void showAddMembersDialog() {
        repository.getAllContactsSync(allContacts -> {
            if (allContacts == null || allContacts.isEmpty()) {
                ToastUtil.show(this, "No contacts available yet. Add or import contacts first.");
                return;
            }
            Set<Long> existingMemberIds = new HashSet<>();
            for (ContactEntity m : currentMembers) existingMemberIds.add(m.contactId);

            List<ContactEntity> candidates = new ArrayList<>();
            for (ContactEntity c : allContacts) {
                if (!existingMemberIds.contains(c.contactId)) candidates.add(c);
            }
            if (candidates.isEmpty()) {
                ToastUtil.show(this, "All contacts are already in this list.");
                return;
            }

            String[] labels = new String[candidates.size()];
            boolean[] checked = new boolean[candidates.size()];
            for (int i = 0; i < candidates.size(); i++) {
                ContactEntity c = candidates.get(i);
                labels[i] = c.name + " (" + c.phoneNumber + ")";
            }

            new MaterialAlertDialogBuilder(this)
                    .setTitle("Add Contacts to List")
                    .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                    .setPositiveButton(R.string.add, (d, w) -> {
                        List<Long> ids = new ArrayList<>();
                        for (int i = 0; i < candidates.size(); i++) {
                            if (checked[i]) ids.add(candidates.get(i).contactId);
                        }
                        if (!ids.isEmpty()) {
                            List<Long> targetLists = new ArrayList<>();
                            targetLists.add(listId);
                            repository.addContactsToLists(ids, targetLists,
                                    () -> ToastUtil.show(this, "Added " + ids.size() + " contact(s)."));
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void showRenameDialog() {
        if (currentList == null) return;
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint(R.string.list_name);
        etName.setText(currentList.listName);
        container.addView(etName);

        EditText etDesc = new EditText(this);
        etDesc.setHint(R.string.list_description);
        etDesc.setText(currentList.description != null ? currentList.description : "");
        container.addView(etDesc);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.edit_list)
                .setView(container)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        ToastUtil.show(this, "List name is required.");
                        return;
                    }
                    repository.updateList(listId, name, etDesc.getText().toString(),
                            () -> ToastUtil.show(this, R.string.save_success));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmDeleteList() {
        if (currentList == null) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete)
                .setMessage(getString(R.string.delete_list_confirm, currentList.listName))
                .setPositiveButton(R.string.delete, (d, w) ->
                        repository.deleteList(listId, () -> {
                            ToastUtil.show(this, "List deleted (contacts preserved).");
                            finish();
                        }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void exportListToUri(android.net.Uri uri) {
        List<ContactEntity> snapshot = new ArrayList<>(currentMembers);
        com.monir.msgflow.util.AppExecutors.getInstance().diskIO().execute(() -> {
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IllegalStateException("Cannot open export file");
                if (pendingExportXlsx) {
                    com.monir.msgflow.util.SpreadsheetExporter.exportContactsToXlsx(snapshot, out);
                } else {
                    com.monir.msgflow.util.SpreadsheetExporter.exportContactsToCsv(snapshot, out);
                }
                com.monir.msgflow.util.AppExecutors.getInstance().mainThread().execute(() ->
                        ToastUtil.show(this, "Exported " + snapshot.size() + " contact(s)."));
            } catch (Exception e) {
                com.monir.msgflow.util.AppExecutors.getInstance().mainThread().execute(() ->
                        ToastUtil.show(this, "Export failed: " + e.getMessage()));
            }
        });
    }
}
