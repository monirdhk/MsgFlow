/*
 * Copyright (C) 2026 Monir Hossain / MsgFlow contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 */

package com.monir.msgflow.fragments;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.transition.MaterialSharedAxis;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.AboutActivity;
import com.monir.msgflow.activities.MarkdownActivity;
import com.monir.msgflow.data.DataCleaner;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.db.DatabaseBackupManager;
import com.monir.msgflow.services.CampaignSendingService;
import com.monir.msgflow.services.SimManager;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.LocaleUtils;
import com.monir.msgflow.util.ToastUtil;

/**
 * Offline Settings screen for sending delay, default SIM, local DB backup/restore,
 * cache cleanup, theme, language, phone-redacted debug log export, licenses, and about.
 */
public class SettingFrag extends Fragment {
    private static final String TAG = "SettingFrag";
    private static final String RELEASES_URL = "https://github.com/monirdhk/MsgFlow/releases";
    private static final Pattern BD_PHONE_PATTERN = Pattern.compile("(?:\\+?880|0)1[3-9]\\d{8}");

    private Slider delaySlider;
    private MaterialSwitch randomizeSwitch;
    private TextView delayValueText;
    private TextView batchLimitSummary;
    private TextView smsRateText;
    private TextView defaultSimSummary;
    private TextView cacheSummary;
    private TextView themeSummary;
    private TextView languageSummary;

    private boolean bindingUi;
    private boolean draggingSlider;

    private ActivityResultLauncher<String> backupLauncher;
    private ActivityResultLauncher<String[]> restoreLauncher;
    private ActivityResultLauncher<String> phonePermissionLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setEnterTransition(new MaterialSharedAxis(MaterialSharedAxis.X, true));
        setReturnTransition(new MaterialSharedAxis(MaterialSharedAxis.X, false));

        backupLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/octet-stream"),
                uri -> {
                    if (uri != null) runBackup(uri);
                });
        restoreLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) confirmRestore(uri);
                });
        phonePermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (!isAdded()) return;
                    if (granted) showDefaultSimPicker();
                    else ToastUtil.show(requireContext(), R.string.permission_denied_exit);
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.layout_setting, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        delaySlider = view.findViewById(R.id.slider_delay);
        delayValueText = view.findViewById(R.id.tv_delay_value);
        batchLimitSummary = view.findViewById(R.id.tv_batch_limit_summary);
        randomizeSwitch = view.findViewById(R.id.switch_randomize_delay);
        smsRateText = view.findViewById(R.id.tv_sms_rate_value);
        defaultSimSummary = view.findViewById(R.id.tv_default_sim_summary);
        cacheSummary = view.findViewById(R.id.tv_cache);
        themeSummary = view.findViewById(R.id.tv_dark_mode_summary);
        languageSummary = view.findViewById(R.id.tv_language);

        delaySlider.setValueFrom(Settings.SEND_DELAY_MIN);
        delaySlider.setValueTo(Settings.SEND_DELAY_MAX);
        delaySlider.setStepSize(Settings.SEND_DELAY_STEP_UNIT);
        delaySlider.setLabelFormatter(v -> String.format(Locale.getDefault(), "%.1fs", v / 1000f));

        wireListeners(view);
        refreshUi();
    }

    private void wireListeners(@NonNull View root) {
        randomizeSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!bindingUi) SettingManager.setRandomizeDelay(checked);
        });

        delaySlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser) return;
            delayValueText.setText(String.format(Locale.getDefault(), "%.1fs", value / 1000f));
            if (!draggingSlider) {
                SettingManager.setDelay((int) value);
            }
        });

        delaySlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                draggingSlider = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                draggingSlider = false;
                SettingManager.setDelay((int) slider.getValue());
            }
        });

        root.findViewById(R.id.row_batch_limit).setOnClickListener(v -> showBatchLimitDialog());
        root.findViewById(R.id.card_sms_rate).setOnClickListener(v -> showSmsRateDialog());

        root.findViewById(R.id.row_default_sim).setOnClickListener(v -> {
            Context ctx = requireContext();
            if (!SimManager.hasPhoneStatePermission(ctx)) {
                phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE);
            } else {
                showDefaultSimPicker();
            }
        });

        root.findViewById(R.id.row_backup_db).setOnClickListener(v -> {
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
            backupLauncher.launch("MsgFlow_Backup_" + stamp + ".db");
        });

        root.findViewById(R.id.row_restore_db).setOnClickListener(v -> {
            if (CampaignSendingService.isRunning()) {
                ToastUtil.show(requireContext(), R.string.pause_before_restore);
                return;
            }
            restoreLauncher.launch(new String[]{"*/*"});
        });

        root.findViewById(R.id.card_clear_cache).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.clear_cache)
                        .setMessage(R.string.confirm_clear_cache_msg)
                        .setPositiveButton(R.string.clear, (d, w) -> {
                            DataCleaner.cleanInternalCache(requireContext());
                            ToastUtil.show(requireContext(), R.string.cache_cleared);
                            refreshUi();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show());

        root.findViewById(R.id.row_dark_mode).setOnClickListener(v -> showThemeDialog());
        root.findViewById(R.id.row_language).setOnClickListener(v -> showLanguageDialog());
        root.findViewById(R.id.row_check_update).setOnClickListener(v -> confirmOpenReleases());
        root.findViewById(R.id.row_export_log).setOnClickListener(v -> exportRedactedLogs());
        root.findViewById(R.id.row_licenses).setOnClickListener(v ->
                MarkdownActivity.open(requireContext(), getString(R.string.open_source_licenses), R.raw.licenses));
        root.findViewById(R.id.row_about_app).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AboutActivity.class)));
    }

    private void showSmsRateDialog() {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_sms_rate, null);
        MaterialAutoCompleteTextView currencyDropdown = view.findViewById(R.id.dropdown_sms_currency);
        TextInputLayout customCurrencyLayout = view.findViewById(R.id.til_custom_currency);
        EditText customCurrencyField = view.findViewById(R.id.et_custom_currency);
        TextInputLayout rateInputLayout = view.findViewById(R.id.til_sms_rate);
        EditText field = view.findViewById(R.id.et_sms_rate);

        final String[] presetSymbols = {
                "৳", "$", "€", "£", "₹", "Rs", "SAR", "AED", "RM", "S$", "C$", "A$", "¥"
        };
        final String[] labels = {
                "BDT (৳)", "USD ($)", "EUR (€)", "GBP (£)", "INR (₹)", "PKR (Rs)",
                "SAR", "AED", "MYR (RM)", "SGD (S$)", "CAD (C$)", "AUD (A$)", "JPY / CNY (¥)",
                getString(R.string.sms_currency_custom_option)
        };
        final int customIndex = presetSymbols.length;
        final int[] selectedIndex = {customIndex};

        String currentCurrency = SettingManager.getSmsCurrency();
        for (int i = 0; i < presetSymbols.length; i++) {
            if (presetSymbols[i].equals(currentCurrency)) {
                selectedIndex[0] = i;
                break;
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_list_item_1, labels);
        currencyDropdown.setAdapter(adapter);
        currencyDropdown.setText(labels[selectedIndex[0]], false);

        if (selectedIndex[0] == customIndex) {
            customCurrencyLayout.setVisibility(View.VISIBLE);
            customCurrencyField.setText(currentCurrency);
            customCurrencyField.setSelection(customCurrencyField.getText().length());
            rateInputLayout.setPrefixText(currentCurrency + " ");
        } else {
            customCurrencyLayout.setVisibility(View.GONE);
            rateInputLayout.setPrefixText(presetSymbols[selectedIndex[0]] + " ");
        }

        currencyDropdown.setOnItemClickListener((parent, itemView, position, id) -> {
            selectedIndex[0] = position;
            if (position == customIndex) {
                customCurrencyLayout.setVisibility(View.VISIBLE);
                String customText = customCurrencyField.getText() != null
                        ? customCurrencyField.getText().toString().trim() : "";
                rateInputLayout.setPrefixText(customText.isEmpty() ? "" : customText + " ");
                customCurrencyField.requestFocus();
            } else {
                customCurrencyLayout.setVisibility(View.GONE);
                rateInputLayout.setPrefixText(presetSymbols[position] + " ");
            }
        });

        customCurrencyField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (selectedIndex[0] == customIndex) {
                    String prefix = s != null ? s.toString().trim() : "";
                    rateInputLayout.setPrefixText(prefix.isEmpty() ? "" : prefix + " ");
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        field.setInputType(EditorInfo.TYPE_CLASS_NUMBER | EditorInfo.TYPE_NUMBER_FLAG_DECIMAL);
        field.setText(String.format(Locale.US, "%.2f", SettingManager.getSmsRate()));
        field.setSelection(field.getText().length());

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.set_sms_rate_title)
                .setView(view)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    if (selectedIndex[0] == customIndex) {
                        String customSymbol = customCurrencyField.getText() != null
                                ? customCurrencyField.getText().toString().trim() : "";
                        if (customSymbol.isEmpty()) {
                            ToastUtil.show(requireContext(), R.string.error_invalid_currency);
                        } else {
                            SettingManager.setSmsCurrency(customSymbol);
                        }
                    } else {
                        SettingManager.setSmsCurrency(presetSymbols[selectedIndex[0]]);
                    }

                    String raw = field.getText() != null ? field.getText().toString().trim() : "";
                    if (TextUtils.isEmpty(raw)) {
                        SettingManager.setSmsRate(0f);
                    } else {
                        try {
                            float rate = Float.parseFloat(raw);
                            if (rate >= Settings.SMS_RATE_MIN && rate <= Settings.SMS_RATE_MAX) {
                                SettingManager.setSmsRate(rate);
                            } else {
                                ToastUtil.show(requireContext(), R.string.error_invalid_rate_range);
                            }
                        } catch (NumberFormatException ignored) {
                            ToastUtil.show(requireContext(), R.string.error_invalid_number);
                        }
                    }
                    refreshUi();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showBatchLimitDialog() {
        int[] presets = {50, 100, 200, 500};
        String[] labels = new String[presets.length + 1];
        for (int i = 0; i < presets.length; i++) {
            int resId = (presets[i] == Settings.BATCH_LIMIT_MAX)
                    ? R.string.batch_limit_option_max_format
                    : R.string.batch_limit_option_format;
            labels[i] = getString(resId, presets[i]);
        }
        labels[presets.length] = getString(R.string.batch_limit_custom);

        int current = SettingManager.getBatchLimit();
        int checked = presets.length;
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] == current) {
                checked = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.batch_limit_title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (which < presets.length) {
                        SettingManager.setBatchLimit(presets[which]);
                        refreshUi();
                    } else {
                        showCustomBatchLimitDialog();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showCustomBatchLimitDialog() {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_text, null);
        TextInputLayout inputLayout = view.findViewById(R.id.edit_text_container);
        inputLayout.setHint(R.string.batch_limit_custom_hint);
        EditText field = view.findViewById(R.id.edit_text);
        field.setInputType(EditorInfo.TYPE_CLASS_NUMBER);
        int current = SettingManager.getBatchLimit();
        if (current > 0) {
            field.setText(String.valueOf(current));
            field.setSelection(field.getText().length());
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.batch_limit_title)
                .setView(view)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String raw = field.getText() != null ? field.getText().toString().trim() : "";
                    if (raw.isEmpty()) {
                        SettingManager.setBatchLimit(Settings.BATCH_LIMIT_DEFAULT);
                    } else {
                        try {
                            int val = Integer.parseInt(raw);
                            if (val >= Settings.BATCH_LIMIT_MIN && val <= Settings.BATCH_LIMIT_MAX) {
                                SettingManager.setBatchLimit(val);
                            } else {
                                ToastUtil.show(requireContext(), R.string.batch_limit_invalid);
                            }
                        } catch (NumberFormatException ignored) {
                            ToastUtil.show(requireContext(), R.string.error_invalid_number);
                        }
                    }
                    refreshUi();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showDefaultSimPicker() {
        Context ctx = requireContext();
        List<SimManager.SimOption> sims = SimManager.getActiveSims(ctx);
        String[] labels = new String[sims.size() + 1];
        int[] ids = new int[sims.size() + 1];
        labels[0] = getString(R.string.ask_every_campaign);
        ids[0] = Settings.DEFAULT_SIM_SUB_ID_UNSET;
        int current = SettingManager.getDefaultSimSubId();
        int checked = 0;
        for (int i = 0; i < sims.size(); i++) {
            labels[i + 1] = sims.get(i).label;
            ids[i + 1] = sims.get(i).subscriptionId;
            if (sims.get(i).subscriptionId == current) checked = i + 1;
        }
        new MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.select_sim_dialog_title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    SettingManager.setDefaultSimSubId(ids[which]);
                    d.dismiss();
                    refreshUi();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showThemeDialog() {
        String[] labels = {
                getString(R.string.dark_mode_option_system),
                getString(R.string.dark_mode_option_off),
                getString(R.string.dark_mode_option_on)
        };
        int[] modes = {
                SettingManager.DARK_MODE_SYSTEM,
                SettingManager.DARK_MODE_LIGHT,
                SettingManager.DARK_MODE_DARK
        };
        int current = SettingManager.getDarkMode();
        int checked = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == current) checked = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dark_mode)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    SettingManager.setDarkMode(modes[which]);
                    AppCompatDelegate.setDefaultNightMode(modes[which]);
                    d.dismiss();
                    refreshUi();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showLanguageDialog() {
        Context ctx = requireContext();
        String[] tags = LocaleUtils.getSupportedLanguages(ctx);
        String[] names = new String[tags.length];
        String current = SettingManager.getLanguage();
        int checked = 0;
        for (int i = 0; i < tags.length; i++) {
            names[i] = LocaleUtils.getLanguageDisplayName(ctx, tags[i]);
            if (tags[i].equals(current)) checked = i;
        }
        new MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.switch_language)
                .setSingleChoiceItems(names, checked, (d, which) -> {
                    LocaleUtils.setLocale(tags[which]);
                    d.dismiss();
                    refreshUi();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmOpenReleases() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.check_update)
                .setMessage(getString(R.string.going_to_url, RELEASES_URL))
                .setPositiveButton(R.string.visit, (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL)));
                    } catch (RuntimeException e) {
                        ToastUtil.show(requireContext(), getString(R.string.cannot_open_link, e.getMessage()));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void runBackup(Uri destinationUri) {
        Context appCtx = requireContext().getApplicationContext();
        AppExecutors.getInstance().serialIO().execute(() -> {
            try {
                DatabaseBackupManager.backupToUri(appCtx, destinationUri);
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) ToastUtil.show(requireContext(), R.string.backup_saved_success);
                });
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) ToastUtil.show(requireContext(), getString(R.string.backup_failed_prefix, e.getMessage()));
                });
            }
        });
    }

    private void confirmRestore(Uri sourceUri) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.restore_database)
                .setMessage(R.string.confirm_restore_msg)
                .setPositiveButton(R.string.restore_action, (d, w) -> runRestore(sourceUri))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void runRestore(Uri sourceUri) {
        Context appCtx = requireContext().getApplicationContext();
        AppExecutors.getInstance().serialIO().execute(() -> {
            try {
                DatabaseBackupManager.restoreFromUri(appCtx, sourceUri);
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) {
                        ToastUtil.show(requireContext(), R.string.restore_success);
                        requireActivity().recreate();
                    }
                });
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded()) ToastUtil.show(requireContext(), getString(R.string.restore_failed_prefix, e.getMessage()));
                });
            }
        });
    }

    private void exportRedactedLogs() {
        Context ctx = requireContext();
        try {
            StringBuilder buffer = new StringBuilder();
            String lastCrash = com.monir.msgflow.util.CrashLogger.readLastCrash(ctx);
            if (!TextUtils.isEmpty(lastCrash)) {
                buffer.append(lastCrash).append("\n\n");
            }
            buffer.append("=== CURRENT SESSION LOGCAT ===\n");
            try {
                int pid = android.os.Process.myPid();
                Process proc = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "--pid=" + pid});
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        buffer.append(com.monir.msgflow.util.CrashLogger.redactSensitive(
                                BD_PHONE_PATTERN.matcher(line).replaceAll("[REDACTED_PHONE]"))).append('\n');
                    }
                }
            } catch (Exception logcatErr) {
                buffer.append("(logcat unavailable: ").append(logcatErr.getClass().getSimpleName()).append(")\n");
            }
            File outFile = new File(ctx.getCacheDir(), "msgflow_debug_log.txt");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(buffer.toString().getBytes(StandardCharsets.UTF_8));
            }
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", outFile);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, getString(R.string.debug_log)));
        } catch (Exception e) {
            Log.e(TAG, "Debug log export failed", e);
            ToastUtil.show(ctx, getString(R.string.export_log_failed_prefix, e.getMessage()));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshUi();
    }

    private void refreshUi() {
        if (!isAdded() || delaySlider == null) return;
        Context ctx = requireContext();
        bindingUi = true;

        float delay = Math.max(Settings.SEND_DELAY_MIN, Math.min(Settings.SEND_DELAY_MAX, SettingManager.getDelay()));
        delaySlider.setValue(delay);
        delayValueText.setText(String.format(Locale.getDefault(), "%.1fs", delay / 1000f));
        randomizeSwitch.setChecked(SettingManager.isRandomizeDelay());
        int batchLimit = SettingManager.getBatchLimit();
        batchLimitSummary.setText(getString(R.string.batch_limit_summary_on, batchLimit));
        smsRateText.setText(SettingManager.formatCurrencyAmount(
                SettingManager.getSmsCurrency(), SettingManager.getSmsRate()));

        int defaultSubId = SettingManager.getDefaultSimSubId();
        if (defaultSubId == Settings.DEFAULT_SIM_SUB_ID_UNSET) {
            defaultSimSummary.setText(R.string.ask_every_campaign);
        } else {
            SimManager.SimOption option = SimManager.findBySubscriptionId(ctx, defaultSubId);
            defaultSimSummary.setText(option != null ? option.label : ("Saved SIM (ID " + defaultSubId + ")"));
        }

        int themeMode = SettingManager.getDarkMode();
        if (themeMode == SettingManager.DARK_MODE_LIGHT) themeSummary.setText(R.string.dark_mode_summary_off);
        else if (themeMode == SettingManager.DARK_MODE_DARK) themeSummary.setText(R.string.dark_mode_summary_on);
        else themeSummary.setText(R.string.dark_mode_summary_system);

        try {
            cacheSummary.setText(getString(R.string.current_cache_size_prefix, DataCleaner.getCacheSize(ctx.getCacheDir())));
        } catch (RuntimeException ignored) {
            cacheSummary.setText(R.string.error_calc_cache_size);
        }

        languageSummary.setText(LocaleUtils.getLanguageDisplayName(ctx, SettingManager.getLanguage()));
        bindingUi = false;
    }
}
