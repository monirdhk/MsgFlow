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

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

import io.noties.markwon.Markwon;

import com.monir.msgflow.R;
import com.monir.msgflow.util.FileUtil;
import com.monir.msgflow.util.MarkwonFactory;

/**
 * Renders bundled raw Markdown documents (Privacy Policy, Disclaimer, Help, Open Source Licenses).
 */
public class MarkdownActivity extends AppCompatActivity {
    private static final String EXTRA_TITLE = "extra_title";
    private static final String EXTRA_RAW_RES_ID = "extra_raw_res_id";

    public static void open(Context context, String title, int rawResId) {
        Intent intent = new Intent(context, MarkdownActivity.class);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_RAW_RES_ID, rawResId);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_markdown);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (!TextUtils.isEmpty(title)) {
            toolbar.setTitle(title);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        int rawResId = getIntent().getIntExtra(EXTRA_RAW_RES_ID, -1);
        TextView contentView = findViewById(R.id.tv_markdown_content);
        if (rawResId != -1) {
            Markwon markwon = MarkwonFactory.create(this);
            markwon.setMarkdown(contentView, FileUtil.loadFromRaw(this, rawResId));
        } else {
            contentView.setText(R.string.error_loading_document);
        }
    }
}
