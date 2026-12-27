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
import android.view.View;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.IntentCompat;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.GravityCompat;
import androidx.core.widget.NestedScrollView;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import io.noties.markwon.Markwon;

import com.monir.msgflow.R;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.fragments.CampaignsFragment;
import com.monir.msgflow.fragments.ContactsFragment;
import com.monir.msgflow.fragments.DashboardFragment;
import com.monir.msgflow.fragments.ExcelImportFragment;
import com.monir.msgflow.fragments.SettingFrag;
import com.monir.msgflow.fragments.SmsHistoryFragment;
import com.monir.msgflow.util.FileUtil;
import com.monir.msgflow.util.LocaleUtils;
import com.monir.msgflow.util.MarkwonFactory;

/**
 * Primary navigation shell hosting MsgFlow's 6 core sections using DrawerLayout,
 * 5-tab BottomNavigationView, and top-toolbar Settings shortcut.
 */
public class MainActivity extends AppCompatActivity {
    public static final String EXTRA_NAV_TARGET = "extra_nav_target";
    private static final String STATE_SECTION = "state_section";

    public static final int SECTION_DASHBOARD = 0;
    public static final int SECTION_CONTACTS = 1;
    public static final int SECTION_CAMPAIGNS = 2;
    public static final int SECTION_IMPORT = 3;
    public static final int SECTION_HISTORY = 4;
    public static final int SECTION_SETTINGS = 5;

    private DrawerLayout drawerLayout;
    private NavigationView drawerNav;
    private BottomNavigationView bottomNav;
    private MaterialToolbar toolbar;
    private LinearProgressIndicator progressBar;
    private int activeSection = SECTION_DASHBOARD;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);

        SettingManager.init(this);
        AppCompatDelegate.setDefaultNightMode(SettingManager.getDarkMode());
        LocaleUtils.applyLocale();

        setContentView(R.layout.activity_main);
        bindViews();

        if (savedInstanceState != null) {
            activeSection = savedInstanceState.getInt(STATE_SECTION, SECTION_DASHBOARD);
        }

        if (!SettingManager.isPrivacyAccepted()) {
            presentLegalDialog(getString(R.string.privacy_policy), R.raw.privacy, () -> {
                SettingManager.setPrivacyAccepted(true);
                checkDisclaimerAndStart(savedInstanceState != null);
            });
        } else {
            checkDisclaimerAndStart(savedInstanceState != null);
        }
    }

    private void checkDisclaimerAndStart(boolean restored) {
        if (!SettingManager.isDisclaimerAccepted()) {
            presentLegalDialog(getString(R.string.disclaimer), R.raw.disclaimer, () -> {
                SettingManager.setDisclaimerAccepted(true);
                launchShell(false);
            });
        } else {
            launchShell(restored);
        }
    }

    private void presentLegalDialog(String title, int rawResId, Runnable onAccept) {
        NestedScrollView scroller = new NestedScrollView(this);
        TextView body = new TextView(this);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        body.setPadding(pad, pad / 2, pad, pad);
        body.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        body.setLineSpacing(0f, 1.25f);
        scroller.addView(body);

        Markwon markwon = MarkwonFactory.create(this);
        markwon.setMarkdown(body, FileUtil.loadFromRaw(this, rawResId));

        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setView(scroller)
                .setCancelable(false)
                .setPositiveButton(R.string.read_and_agree, (d, w) -> onAccept.run())
                .setNegativeButton(R.string.disagree_exit, (d, w) -> finish())
                .show();
    }

    private void bindViews() {
        drawerLayout = findViewById(R.id.drawer_layout);
        drawerNav = findViewById(R.id.navigation_view);
        bottomNav = findViewById(R.id.bottom_navigation);
        toolbar = findViewById(R.id.toolbar);
        progressBar = findViewById(R.id.progress);

        toolbar.setNavigationOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_settings) {
                navigateTo(SECTION_SETTINGS);
                return true;
            }
            return false;
        });

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) navigateTo(SECTION_DASHBOARD);
            else if (id == R.id.nav_contacts) navigateTo(SECTION_CONTACTS);
            else if (id == R.id.nav_campaigns) navigateTo(SECTION_CAMPAIGNS);
            else if (id == R.id.nav_import) navigateTo(SECTION_IMPORT);
            else if (id == R.id.nav_history) navigateTo(SECTION_HISTORY);
            else return false;
            return true;
        });

        drawerNav.setNavigationItemSelectedListener(item -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            int id = item.getItemId();
            if (id == R.id.drawer_settings) {
                navigateTo(SECTION_SETTINGS);
            } else if (id == R.id.drawer_about) {
                startActivity(new Intent(this, AboutActivity.class));
            } else if (id == R.id.drawer_help) {
                MarkdownActivity.open(this, getString(R.string.help_guide), R.raw.help);
            } else if (id == R.id.drawer_privacy) {
                MarkdownActivity.open(this, getString(R.string.privacy_policy), R.raw.privacy);
            } else if (id == R.id.drawer_disclaimer) {
                MarkdownActivity.open(this, getString(R.string.disclaimer), R.raw.disclaimer);
            } else if (id == R.id.drawer_licenses) {
                MarkdownActivity.open(this, getString(R.string.open_source_licenses), R.raw.licenses);
            }
            return true;
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                } else if (activeSection != SECTION_DASHBOARD) {
                    navigateTo(SECTION_DASHBOARD);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void launchShell(boolean restored) {
        if (!restored) {
            int initial = getIntent().getIntExtra(EXTRA_NAV_TARGET, SECTION_DASHBOARD);
            navigateTo(initial);
        } else {
            updateChrome(activeSection);
        }
        processSharedSpreadsheet(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.hasExtra(EXTRA_NAV_TARGET)) {
            navigateTo(intent.getIntExtra(EXTRA_NAV_TARGET, SECTION_DASHBOARD));
        }
        processSharedSpreadsheet(intent);
    }

    private void processSharedSpreadsheet(Intent intent) {
        if (intent == null) return;
        Uri uri = null;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action)) {
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(action)) {
            uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri.class);
        }
        if (uri == null) return;
        intent.setAction(null);
        activeSection = SECTION_IMPORT;
        updateChrome(SECTION_IMPORT);
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, ExcelImportFragment.newInstance(uri), "section_" + SECTION_IMPORT)
                .commit();
    }

    public void navigateTo(int section) {
        activeSection = section;
        updateChrome(section);
        Fragment next = switch (section) {
            case SECTION_CONTACTS -> new ContactsFragment();
            case SECTION_CAMPAIGNS -> new CampaignsFragment();
            case SECTION_IMPORT -> ExcelImportFragment.newInstance(null);
            case SECTION_HISTORY -> new SmsHistoryFragment();
            case SECTION_SETTINGS -> new SettingFrag();
            default -> new DashboardFragment();
        };
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, next, "section_" + section)
                .commit();
    }

    private void updateChrome(int section) {
        bottomNav.setVisibility(View.VISIBLE);
        drawerNav.getMenu().findItem(R.id.drawer_settings).setChecked(section == SECTION_SETTINGS);
        switch (section) {
            case SECTION_CONTACTS -> {
                toolbar.setTitle(R.string.nav_contacts);
                bottomNav.getMenu().findItem(R.id.nav_contacts).setChecked(true);
            }
            case SECTION_CAMPAIGNS -> {
                toolbar.setTitle(R.string.nav_campaigns);
                bottomNav.getMenu().findItem(R.id.nav_campaigns).setChecked(true);
            }
            case SECTION_IMPORT -> {
                toolbar.setTitle(R.string.nav_import_full);
                bottomNav.getMenu().findItem(R.id.nav_import).setChecked(true);
            }
            case SECTION_HISTORY -> {
                toolbar.setTitle(R.string.nav_history_full);
                bottomNav.getMenu().findItem(R.id.nav_history).setChecked(true);
            }
            case SECTION_SETTINGS -> toolbar.setTitle(R.string.nav_settings);
            default -> {
                toolbar.setTitle(R.string.nav_dashboard);
                bottomNav.getMenu().findItem(R.id.nav_dashboard).setChecked(true);
            }
        }
    }

    public void setGlobalProgressVisible(boolean visible) {
        if (progressBar != null) {
            progressBar.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SECTION, activeSection);
    }
}
