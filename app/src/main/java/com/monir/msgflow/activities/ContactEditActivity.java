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

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import com.monir.msgflow.R;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.util.PhoneNumberUtils;
import com.monir.msgflow.util.ToastUtil;

public class ContactEditActivity extends AppCompatActivity {
    public static final String EXTRA_CONTACT_ID = "extra_contact_id";

    private TextInputLayout tilName, tilPhone;
    private TextInputEditText etName, etPhone, etEmail, etEmployeeId, etDesignation, etDepartment, etOrganization, etNotes;
    private View layoutMoreDetails;
    private MaterialButton btnToggleMoreDetails;
    private boolean moreDetailsExpanded = false;
    private ContactRepository repository;
    private long contactId = 0L;
    private ContactEntity existingContact;

    public static void open(Context context, long contactId) {
        Intent i = new Intent(context, ContactEditActivity.class);
        if (contactId > 0) i.putExtra(EXTRA_CONTACT_ID, contactId);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_contact_edit);

        repository = new ContactRepository(this);
        contactId = getIntent().getLongExtra(EXTRA_CONTACT_ID, 0L);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(contactId > 0 ? R.string.edit_contact : R.string.add_contact);
        toolbar.setNavigationOnClickListener(v -> finish());

        tilName = findViewById(R.id.til_name);
        tilPhone = findViewById(R.id.til_phone);
        etName = findViewById(R.id.et_name);
        etPhone = findViewById(R.id.et_phone);
        etEmail = findViewById(R.id.et_email);
        etEmployeeId = findViewById(R.id.et_employee_id);
        etDesignation = findViewById(R.id.et_designation);
        etDepartment = findViewById(R.id.et_department);
        etOrganization = findViewById(R.id.et_organization);
        etNotes = findViewById(R.id.et_notes);
        layoutMoreDetails = findViewById(R.id.layout_more_details);
        btnToggleMoreDetails = findViewById(R.id.btn_toggle_more_details);
        MaterialButton btnSave = findViewById(R.id.btn_save);

        btnToggleMoreDetails.setOnClickListener(v -> setMoreDetailsExpanded(!moreDetailsExpanded));

        if (contactId > 0) {
            repository.observeContact(contactId).observe(this, c -> {
                if (c != null && existingContact == null) {
                    existingContact = c;
                    populateFields(c);
                }
            });
        }

        btnSave.setOnClickListener(v -> validateAndSave());
    }

    private void setMoreDetailsExpanded(boolean expanded) {
        moreDetailsExpanded = expanded;
        layoutMoreDetails.setVisibility(expanded ? View.VISIBLE : View.GONE);
        btnToggleMoreDetails.setText(expanded
                ? R.string.contact_more_details_hide
                : R.string.contact_more_details_show);
        btnToggleMoreDetails.setIconResource(expanded ? R.drawable.ic_close : R.drawable.ic_add);
    }

    private void populateFields(ContactEntity c) {
        etName.setText(c.name);
        etPhone.setText(c.phoneNumber);
        etEmail.setText(c.email);
        etEmployeeId.setText(c.employeeId);
        etDesignation.setText(c.designation);
        etDepartment.setText(c.department);
        etOrganization.setText(c.organization);
        etNotes.setText(c.notes);

        boolean hasExtra = !TextUtils.isEmpty(c.email)
                || !TextUtils.isEmpty(c.employeeId)
                || !TextUtils.isEmpty(c.designation)
                || !TextUtils.isEmpty(c.department)
                || !TextUtils.isEmpty(c.organization);
        if (hasExtra) {
            setMoreDetailsExpanded(true);
        }
    }

    private void validateAndSave() {
        tilName.setError(null);
        tilPhone.setError(null);

        String name = textOf(etName);
        String rawPhone = textOf(etPhone);
        String sanitizedPhone = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(rawPhone);

        if (name.isEmpty()) {
            tilName.setError("Name is required");
            return;
        }
        if (!PhoneNumberUtils.isValidPhoneNumber(sanitizedPhone)) {
            tilPhone.setError("Enter a valid mobile number (e.g. 017XXXXXXXX)");
            return;
        }

        ContactEntity candidate = existingContact != null ? existingContact : new ContactEntity();
        candidate.contactId = contactId;
        candidate.name = name;
        candidate.phoneNumber = sanitizedPhone;
        candidate.email = emptyToNull(textOf(etEmail));
        candidate.employeeId = emptyToNull(textOf(etEmployeeId));
        candidate.designation = emptyToNull(textOf(etDesignation));
        candidate.department = emptyToNull(textOf(etDepartment));
        candidate.organization = emptyToNull(textOf(etOrganization));
        candidate.notes = emptyToNull(textOf(etNotes));

        repository.findDuplicate(sanitizedPhone, contactId, dup -> {
            if (dup != null) {
                showDuplicateDialog(candidate, dup);
            } else {
                persist(candidate);
            }
        });
    }

    private void showDuplicateDialog(ContactEntity candidate, ContactEntity existing) {
        String msg = "An existing contact already uses this number:\n\n"
                + "Name: " + existing.name + "\n"
                + "Mobile: " + existing.phoneNumber
                + (TextUtils.isEmpty(existing.department) ? "" : "\nDepartment: " + existing.department)
                + "\n\nChoose how to resolve this duplicate:";

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.duplicate_phone_title)
                .setMessage(msg)
                .setPositiveButton(R.string.update_existing, (d, w) -> {
                    candidate.contactId = existing.contactId;
                    candidate.createdAt = existing.createdAt;
                    persist(candidate);
                })
                .setNeutralButton("Keep Both", (d, w) -> persist(candidate))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void persist(ContactEntity contact) {
        repository.saveContact(contact, id -> {
            ToastUtil.show(this, R.string.save_success);
            setResult(RESULT_OK);
            finish();
        });
    }

    private String textOf(TextInputEditText et) {
        return et.getText() != null ? et.getText().toString().trim() : "";
    }

    private String emptyToNull(String s) {
        return s.isEmpty() ? null : s;
    }
}
