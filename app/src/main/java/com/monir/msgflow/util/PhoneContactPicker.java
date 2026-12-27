/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.text.TextUtils;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import com.monir.msgflow.R;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.db.entity.ContactEntity;

/**
 * Imports a contact from the phone's address book through the system contact picker
 * ({@link Intent#ACTION_PICK}). No READ_CONTACTS permission is required: the system grants this app
 * temporary read access only to the single contact row the user selects.
 *
 * <p>Create the instance in {@link Fragment#onCreate} (it registers an activity-result launcher).
 */
public final class PhoneContactPicker {
    private final Fragment fragment;
    private final ActivityResultLauncher<Intent> launcher;

    public PhoneContactPicker(@NonNull Fragment fragment) {
        this.fragment = fragment;
        this.launcher = fragment.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK
                            && result.getData() != null
                            && result.getData().getData() != null) {
                        readPickedContact(result.getData().getData());
                    }
                });
    }

    /** Lets the user choose between typing a contact manually or picking one from the phone. */
    public void showAddChooser(@NonNull Runnable onManual) {
        if (!fragment.isAdded()) return;
        String[] options = {
                fragment.getString(R.string.add_manually),
                fragment.getString(R.string.pick_from_phone_contacts)
        };
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.add_contact)
                .setItems(options, (d, which) -> {
                    if (which == 0) onManual.run();
                    else launch();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Opens the system contact picker (single phone number per pick). */
    public void launch() {
        if (!fragment.isAdded()) return;
        Intent intent = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
        try {
            launcher.launch(intent);
        } catch (ActivityNotFoundException e) {
            ToastUtil.show(fragment.requireContext(), R.string.contact_picker_unavailable);
        }
    }

    private void readPickedContact(@NonNull Uri uri) {
        final Context app = fragment.requireContext().getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            String rawName = null;
            String rawNumber = null;
            try (Cursor c = app.getContentResolver().query(uri,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    rawName = c.getString(0);
                    rawNumber = c.getString(1);
                }
            } catch (RuntimeException ignored) {
                // Fall through; handled as an invalid read below.
            }
            final String finalName = rawName;
            final String finalNumber = rawNumber;
            AppExecutors.getInstance().mainThread().execute(() -> onContactRead(app, finalName, finalNumber));
        });
    }

    private void onContactRead(Context app, String rawName, String rawNumber) {
        if (!fragment.isAdded()) return;
        String number = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(rawNumber);
        if (!PhoneNumberUtils.isValidPhoneNumber(number)) {
            notifyUser(fragment.getString(R.string.picked_contact_invalid), false);
            return;
        }
        String name = TextUtils.isEmpty(rawName) ? number : rawName.trim();

        ContactRepository repository = new ContactRepository(app);
        repository.findDuplicate(number, 0L, dup -> {
            if (!fragment.isAdded()) return;
            if (dup != null) {
                notifyUser(fragment.getString(R.string.picked_contact_duplicate, dup.name), true);
                return;
            }
            ContactEntity entity = new ContactEntity();
            entity.name = name;
            entity.phoneNumber = number;
            repository.saveContact(entity, id -> {
                if (fragment.isAdded()) {
                    notifyUser(fragment.getString(R.string.picked_contact_added, name), true);
                }
            });
        });
    }

    private void notifyUser(String message, boolean offerAnother) {
        View root = fragment.getView();
        if (root == null) {
            ToastUtil.show(fragment.requireContext(), message);
            return;
        }
        Snackbar bar = Snackbar.make(root, message, Snackbar.LENGTH_LONG);
        if (offerAnother) {
            bar.setAction(R.string.add_another, v -> launch());
        }
        bar.show();
    }
}
