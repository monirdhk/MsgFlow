/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.util.ToastUtil;

public class ContactDetailActivity extends AppCompatActivity {
    public static final String EXTRA_CONTACT_ID = "extra_contact_id";

    private ContactRepository repository;
    private long contactId;
    private ContactEntity currentContact;

    private TextView tvAvatar, tvName, tvPhone, tvDetails, tvNoLists;
    private ChipGroup chipGroupLists;

    public static void open(Context context, long contactId) {
        Intent i = new Intent(context, ContactDetailActivity.class);
        i.putExtra(EXTRA_CONTACT_ID, contactId);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_contact_detail);

        contactId = getIntent().getLongExtra(EXTRA_CONTACT_ID, 0L);
        if (contactId <= 0) {
            finish();
            return;
        }
        repository = new ContactRepository(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvAvatar = findViewById(R.id.tv_avatar);
        tvName = findViewById(R.id.tv_name);
        tvPhone = findViewById(R.id.tv_phone);
        tvDetails = findViewById(R.id.tv_details);
        tvNoLists = findViewById(R.id.tv_no_lists);
        chipGroupLists = findViewById(R.id.chip_group_lists);

        MaterialButton btnEdit = findViewById(R.id.btn_edit);
        MaterialButton btnSend = findViewById(R.id.btn_send_sms);
        MaterialButton btnManageLists = findViewById(R.id.btn_manage_lists);
        MaterialButton btnDelete = findViewById(R.id.btn_delete);

        btnEdit.setOnClickListener(v -> ContactEditActivity.open(this, contactId));
        btnManageLists.setOnClickListener(v -> showAddToListDialog());
        btnSend.setOnClickListener(v -> CampaignCreateActivity.openForContacts(this, new long[]{contactId}));
        btnDelete.setOnClickListener(v -> confirmDelete());

        repository.observeContact(contactId).observe(this, c -> {
            if (c == null) return;
            currentContact = c;
            bindContact(c);
        });

        repository.observeListsForContact(contactId).observe(this, this::bindLists);
    }

    private void bindContact(ContactEntity c) {
        String name = TextUtils.isEmpty(c.name) ? c.phoneNumber : c.name;
        tvName.setText(name);
        tvPhone.setText(c.phoneNumber);
        tvAvatar.setText(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.getDefault()));

        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
        StringBuilder sb = new StringBuilder();
        appendField(sb, getString(R.string.var_label_email), c.email);
        appendField(sb, getString(R.string.var_label_id), c.employeeId);
        appendField(sb, getString(R.string.var_label_role), c.designation);
        appendField(sb, getString(R.string.var_label_group), c.department);
        appendField(sb, getString(R.string.var_label_organization), c.organization);
        appendField(sb, "Notes", c.notes);
        if (c.createdAt > 0) appendField(sb, "Created", df.format(new Date(c.createdAt)));
        if (c.updatedAt > 0) appendField(sb, "Updated", df.format(new Date(c.updatedAt)));
        tvDetails.setText(sb.length() == 0 ? "No additional details." : sb.toString().trim());
    }

    private void appendField(StringBuilder sb, String label, String value) {
        if (!TextUtils.isEmpty(value)) {
            sb.append(label).append(": ").append(value).append("\n");
        }
    }

    private void bindLists(List<ContactListEntity> lists) {
        chipGroupLists.removeAllViews();
        if (lists == null || lists.isEmpty()) {
            tvNoLists.setVisibility(View.VISIBLE);
            return;
        }
        tvNoLists.setVisibility(View.GONE);
        for (ContactListEntity list : lists) {
            Chip chip = new Chip(this);
            chip.setText(list.listName);
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v ->
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.remove_from_list)
                            .setMessage("Remove this contact from \"" + list.listName + "\"? The contact will remain in All Contacts.")
                            .setPositiveButton(R.string.yes, (d, w) ->
                                    repository.removeContactFromList(list.listId, contactId,
                                            () -> ToastUtil.show(this, "Removed from " + list.listName)))
                            .setNegativeButton(R.string.cancel, null)
                            .show());
            chipGroupLists.addView(chip);
        }
    }

    private void showAddToListDialog() {
        repository.getAllListsSync(lists -> {
            if (lists == null || lists.isEmpty()) {
                ToastUtil.show(this, "Create a contact list first from Contacts > Contact Lists.");
                return;
            }
            String[] names = new String[lists.size()];
            boolean[] checked = new boolean[lists.size()];
            for (int i = 0; i < lists.size(); i++) names[i] = lists.get(i).listName;

            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.add_to_list)
                    .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                    .setPositiveButton(R.string.add, (dialog, which) -> {
                        List<Long> targetIds = new ArrayList<>();
                        for (int i = 0; i < lists.size(); i++) {
                            if (checked[i]) targetIds.add(lists.get(i).listId);
                        }
                        if (!targetIds.isEmpty()) {
                            repository.addContactsToLists(Collections.singletonList(contactId), targetIds,
                                    () -> ToastUtil.show(this, "Updated list membership."));
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void confirmDelete() {
        if (currentContact == null) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete)
                .setMessage(R.string.delete_contact_confirm)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        repository.deleteContact(currentContact, () -> {
                            ToastUtil.show(this, "Contact deleted.");
                            finish();
                        }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
