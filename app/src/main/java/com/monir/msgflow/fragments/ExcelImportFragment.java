/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.ImportPreviewActivity;
import com.monir.msgflow.activities.MainActivity;
import com.monir.msgflow.activities.MarkdownActivity;
import com.monir.msgflow.data.ImportSessionHolder;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.data.SpreadsheetImportAnalyzer;
import com.monir.msgflow.exception.DataLoadFailed;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.FileUtil;
import com.monir.msgflow.util.SpreadsheetReader;
import com.monir.msgflow.util.ToastUtil;

public class ExcelImportFragment extends Fragment {
    public static final String ARG_PENDING_URI = "arg_pending_uri";
    private static final String SAMPLE_CSV_CONTENT =
            "\uFEFFName,Mobile,Note,Message\n"
                    + "Rahim Ahmed,01711000001,Family,\"Hello Rahim, you are invited tomorrow at 5 PM.\"\n"
                    + "Karim Mia,01811000002,Customer,\"Hi Karim, your order is ready for pickup.\"\n"
                    + "আফসানা আক্তার,01911000003,সদস্য,\"আসসালামু আলাইকুম আফসানা, আগামীকাল বিকেল ৪টায় সভা।\"\n";

    private String pendingMode = SpreadsheetImportAnalyzer.MODE_CONTACTS;
    private ActivityResultLauncher<Intent> filePickerLauncher;
    private ActivityResultLauncher<String> sampleSaveLauncher;

    public static ExcelImportFragment newInstance(@Nullable Uri externalUri) {
        ExcelImportFragment f = new ExcelImportFragment();
        if (externalUri != null) {
            Bundle b = new Bundle();
            b.putParcelable(ARG_PENDING_URI, externalUri);
            f.setArguments(b);
        }
        return f;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) loadSpreadsheetUri(uri, pendingMode);
                    }
                });
        sampleSaveLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/csv"),
                uri -> {
                    if (uri != null) writeSampleCsv(uri);
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_excel_import, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        view.findViewById(R.id.card_import_contacts).setOnClickListener(v -> {
            pendingMode = SpreadsheetImportAnalyzer.MODE_CONTACTS;
            openFilePicker();
        });
        view.findViewById(R.id.card_import_campaign).setOnClickListener(v -> {
            pendingMode = SpreadsheetImportAnalyzer.MODE_CAMPAIGN;
            openFilePicker();
        });
        view.findViewById(R.id.btn_download_sample).setOnClickListener(v ->
                sampleSaveLauncher.launch("MsgFlow_Sample.csv"));
        view.findViewById(R.id.btn_help).setOnClickListener(v ->
                MarkdownActivity.open(requireContext(), getString(R.string.help), R.raw.help));

        if (getArguments() != null) {
            Uri extUri = androidx.core.os.BundleCompat.getParcelable(getArguments(), ARG_PENDING_URI, Uri.class);
            getArguments().remove(ARG_PENDING_URI);
            if (extUri != null) promptModeForExternalFile(extUri);
        }
    }

    private void writeSampleCsv(Uri destinationUri) {
        android.content.Context appCtx = requireContext().getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            try (OutputStream os = appCtx.getContentResolver().openOutputStream(destinationUri)) {
                if (os == null) throw new IllegalStateException("Cannot open file");
                os.write(SAMPLE_CSV_CONTENT.getBytes(StandardCharsets.UTF_8));
                os.flush();
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) ToastUtil.show(requireContext(), R.string.sample_saved_success);
                });
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) ToastUtil.show(requireContext(),
                            getString(R.string.sample_save_failed, e.getMessage() != null ? e.getMessage() : "Error"));
                });
            }
        });
    }

    private void promptModeForExternalFile(Uri uri) {
        String[] modes = {getString(R.string.import_mode_contacts), getString(R.string.import_mode_campaign)};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Import Spreadsheet As…")
                .setItems(modes, (d, which) -> {
                    String mode = which == 0
                            ? SpreadsheetImportAnalyzer.MODE_CONTACTS
                            : SpreadsheetImportAnalyzer.MODE_CAMPAIGN;
                    loadSpreadsheetUri(uri, mode);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/vnd.ms-excel",
                "application/x-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.oasis.opendocument.spreadsheet",
                "text/csv",
                "text/comma-separated-values",
                "text/plain"
        });
        filePickerLauncher.launch(intent);
    }

    private void loadSpreadsheetUri(Uri uri, String mode) {
        if (getActivity() instanceof MainActivity ma) ma.setGlobalProgressVisible(true);
        AppExecutors.getInstance().diskIO().execute(() -> {
            String path = FileUtil.getFilePathFromContentUri(requireContext(), uri);
            if (path == null) {
                finishLoad(false, "Unable to read selected file.", null, mode);
                return;
            }
            SpreadsheetReader reader = new SpreadsheetReader();
            try {
                reader.read(path);
                ImportSessionHolder.setRawSpreadsheet(
                        FileUtil.getBriefFilename(path),
                        reader.getTitles(),
                        reader.readContent(),
                        reader.getSourceRowNumbers()
                );
                finishLoad(true, null, path, mode);
            } catch (DataLoadFailed e) {
                String msg;
                if (e.res_id == R.string.file_too_large) {
                    msg = getString(e.res_id, FileUtil.getFormatSize(Settings.EXCEL_FILE_SIZE_MAX));
                } else if (e.res_id == R.string.file_too_much_row) {
                    msg = getString(e.res_id, Settings.EXCEL_ROW_COUNT_MAX);
                } else if (e.res_id == R.string.unknown_error && e.e != null) {
                    msg = getString(e.res_id, e.e.getMessage());
                } else {
                    msg = getString(e.res_id);
                }
                finishLoad(false, msg, path, mode);
            } catch (Exception e) {
                finishLoad(false, e.getMessage(), path, mode);
            }
        });
    }

    private void finishLoad(boolean success, String error, String path, String mode) {
        AppExecutors.getInstance().mainThread().execute(() -> {
            if (!isAdded()) return;
            if (getActivity() instanceof MainActivity ma) ma.setGlobalProgressVisible(false);
            if (success) {
                ImportPreviewActivity.open(requireContext(), mode);
            } else {
                ToastUtil.show(requireContext(), getString(R.string.load_failed, error != null ? error : "Unknown error"));
            }
        });
    }
}
