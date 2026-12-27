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

package com.monir.msgflow.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.monir.msgflow.BuildConfig;
import com.monir.msgflow.R;
import com.monir.msgflow.util.ToastUtil;

/**
 * Displays MsgFlow version details, source repository, privacy policy, disclaimer, and licenses.
 */
public class AboutActivity extends AppCompatActivity {
    private static final String REPO_URL = "https://github.com/monirdhk/MsgFlow";
    private static final String ISSUES_URL = "https://github.com/monirdhk/MsgFlow/issues";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.layout_about);

        MaterialToolbar toolbar = findViewById(R.id.top_app_bar);
        toolbar.setNavigationOnClickListener(v -> finish());

        TextView versionLabel = findViewById(R.id.tv_version);
        versionLabel.setText(getString(R.string.version_format, BuildConfig.VERSION_NAME));

        findViewById(R.id.row_source_code).setOnClickListener(v ->
                openExternalWithConfirm(getString(R.string.visit_source_code), REPO_URL));
        findViewById(R.id.row_feedback).setOnClickListener(v ->
                openExternalWithConfirm(getString(R.string.feedback), ISSUES_URL));
        findViewById(R.id.row_privacy_policy).setOnClickListener(v ->
                MarkdownActivity.open(this, getString(R.string.privacy_policy), R.raw.privacy));
        findViewById(R.id.row_disclaimer).setOnClickListener(v ->
                MarkdownActivity.open(this, getString(R.string.disclaimer), R.raw.disclaimer));
        findViewById(R.id.row_licenses).setOnClickListener(v ->
                MarkdownActivity.open(this, getString(R.string.open_source_licenses), R.raw.licenses));
    }

    private void openExternalWithConfirm(String title, String url) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(getString(R.string.going_to_url, url))
                .setPositiveButton(R.string.visit, (dialog, which) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (RuntimeException e) {
                        ToastUtil.show(this, getString(R.string.cannot_open_link, e.getMessage()));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
