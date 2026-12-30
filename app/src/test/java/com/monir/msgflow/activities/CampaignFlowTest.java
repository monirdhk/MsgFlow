/*
 * Copyright (C) 2026 Monir Hossain / MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.activities;

import android.Manifest;
import android.app.Application;
import android.content.Intent;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSubscriptionManager;

import java.util.Arrays;
import java.util.Collections;

import com.monir.msgflow.R;
import com.monir.msgflow.data.CampaignDraftHolder;
import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.services.CampaignSendingService;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CampaignFlowTest {

    private Application app;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        SettingManager.init(app);
        SettingManager.setDefaultSimSubId(Settings.DEFAULT_SIM_SUB_ID_UNSET);
        SettingManager.setSmsCurrency(Settings.SMS_CURRENCY_DEFAULT);
        SettingManager.setSmsRate(0f);
        SettingManager.setBatchLimit(Settings.BATCH_LIMIT_DEFAULT);
        CampaignDraftHolder.clear();
    }

    @After
    public void tearDown() {
        CampaignDraftHolder.clear();
        AppDatabase.resetInstance();
    }

    private void setActiveSims(SubscriptionInfo... infos) {
        SubscriptionManager sm = app.getSystemService(SubscriptionManager.class);
        ShadowSubscriptionManager shadowSm = Shadows.shadowOf(sm);
        shadowSm.setActiveSubscriptionInfoList(Arrays.asList(infos));
    }

    private SubscriptionInfo makeSim(int subId, int slotIndex, String name, String carrier) {
        return ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
                .setId(subId)
                .setSimSlotIndex(slotIndex)
                .setDisplayName(name)
                .setCarrierName(carrier)
                .buildSubscriptionInfo();
    }

    private void grantPermissions() {
        ShadowApplication shadowApp = Shadows.shadowOf(app);
        shadowApp.grantPermissions(
                Manifest.permission.SEND_SMS,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.POST_NOTIFICATIONS
        );
    }

    private void flushAsyncAndMainLooper() throws Exception {
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        com.monir.msgflow.util.AppExecutors.getInstance().serialIO().submit(() -> {
        }).get();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }

    @Test
    @Config(qualifiers = "bn")
    public void pasteNumber_preview_detail_and_service_inBengaliLocale() throws Exception {
        grantPermissions();
        setActiveSims(makeSim(1, 0, "Grameenphone", "GP"));

        ActivityController<CampaignCreateActivity> createCtrl =
                Robolectric.buildActivity(CampaignCreateActivity.class).setup();
        CampaignCreateActivity createAct = createCtrl.get();

        ((Chip) createAct.findViewById(R.id.chip_source_paste)).performClick();
        ((TextInputEditText) createAct.findViewById(R.id.et_pasted_numbers)).setText("01712345678");
        ((TextInputEditText) createAct.findViewById(R.id.et_message)).setText("হ্যালো টেস্ট মেসেজ");
        createAct.findViewById(R.id.btn_preview).performClick();

        Intent previewIntent = Shadows.shadowOf(createAct).getNextStartedActivity();
        assertNotNull(previewIntent);
        assertEquals(CampaignPreviewActivity.class.getName(), previewIntent.getComponent().getClassName());

        ActivityController<CampaignPreviewActivity> previewCtrl =
                Robolectric.buildActivity(CampaignPreviewActivity.class, previewIntent).setup();
        CampaignPreviewActivity previewAct = previewCtrl.get();

        previewAct.findViewById(R.id.btn_confirm_start).performClick();
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        flushAsyncAndMainLooper();

        Intent detailIntent = Shadows.shadowOf(previewAct).getNextStartedActivity();
        assertNotNull(detailIntent);
        assertEquals(CampaignDetailActivity.class.getName(), detailIntent.getComponent().getClassName());

        ActivityController<CampaignDetailActivity> detailCtrl =
                Robolectric.buildActivity(CampaignDetailActivity.class, detailIntent).setup();
        Thread.sleep(200);
        flushAsyncAndMainLooper();

        CampaignDetailActivity detailAct = detailCtrl.get();
        assertFalse(detailAct.isFinishing());

        Intent serviceIntent = Shadows.shadowOf(app).getNextStartedService();
        assertNotNull("Expected CampaignSendingService to be started", serviceIntent);
        assertEquals(CampaignSendingService.class.getName(), serviceIntent.getComponent().getClassName());
        assertEquals(CampaignSendingService.ACTION_START, serviceIntent.getAction());

        ServiceController<CampaignSendingService> svcCtrl =
                Robolectric.buildService(CampaignSendingService.class, serviceIntent).create();
        svcCtrl.startCommand(0, 1);
        Thread.sleep(200);
        flushAsyncAndMainLooper();
        svcCtrl.destroy();
    }

    @Test
    public void pasteNumber_withoutInitialPermission_singleSimResolvedInPreviewAndStartsService() throws Exception {
        // Permissions NOT granted when opening CampaignCreateActivity
        setActiveSims(makeSim(3, 0, "Robi", "Robi"));

        ActivityController<CampaignCreateActivity> createCtrl =
                Robolectric.buildActivity(CampaignCreateActivity.class).setup();
        CampaignCreateActivity createAct = createCtrl.get();

        ((Chip) createAct.findViewById(R.id.chip_source_paste)).performClick();
        ((TextInputEditText) createAct.findViewById(R.id.et_pasted_numbers)).setText("01812345678");
        ((TextInputEditText) createAct.findViewById(R.id.et_message)).setText("Hello without initial perm");
        createAct.findViewById(R.id.btn_preview).performClick();

        Intent previewIntent = Shadows.shadowOf(createAct).getNextStartedActivity();
        assertNotNull(previewIntent);
        assertEquals(-1, CampaignDraftHolder.getDraft().selectedSimSubId);

        // User grants permissions before/during Preview, then taps Start Campaign
        grantPermissions();
        ActivityController<CampaignPreviewActivity> previewCtrl =
                Robolectric.buildActivity(CampaignPreviewActivity.class, previewIntent).setup();
        CampaignPreviewActivity previewAct = previewCtrl.get();

        // Single active SIM should be resolved cleanly
        assertEquals(3, CampaignDraftHolder.getDraft().selectedSimSubId);

        previewAct.findViewById(R.id.btn_confirm_start).performClick();
        AlertDialog confirmDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("Expected confirmation dialog", confirmDialog);
        confirmDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        flushAsyncAndMainLooper();

        Intent detailIntent = Shadows.shadowOf(previewAct).getNextStartedActivity();
        assertNotNull(detailIntent);
        long campaignId = detailIntent.getLongExtra(CampaignDetailActivity.EXTRA_CAMPAIGN_ID, -1L);
        assertTrue(campaignId > 0);

        CampaignEntity saved = com.monir.msgflow.util.AppExecutors.getInstance().serialIO()
                .submit(() -> AppDatabase.getInstance(app).campaignDao().getById(campaignId)).get();
        assertNotNull(saved);
        assertEquals(3, saved.selectedSimSubscriptionId);

        ActivityController<CampaignDetailActivity> detailCtrl =
                Robolectric.buildActivity(CampaignDetailActivity.class, detailIntent).setup();
        Thread.sleep(200);
        flushAsyncAndMainLooper();

        Intent serviceIntent = Shadows.shadowOf(app).getNextStartedService();
        assertNotNull("Expected CampaignSendingService to start after SIM resolution", serviceIntent);
        assertEquals(CampaignSendingService.ACTION_START, serviceIntent.getAction());
    }

    @Test
    public void pasteNumber_withoutInitialPermission_dualSimShowsPickerAndLocksChosenSim() throws Exception {
        setActiveSims(
                makeSim(1, 0, "GP", "GP"),
                makeSim(2, 1, "Banglalink", "BL")
        );

        ActivityController<CampaignCreateActivity> createCtrl =
                Robolectric.buildActivity(CampaignCreateActivity.class).setup();
        CampaignCreateActivity createAct = createCtrl.get();

        ((Chip) createAct.findViewById(R.id.chip_source_paste)).performClick();
        ((TextInputEditText) createAct.findViewById(R.id.et_pasted_numbers)).setText("01912345678");
        ((TextInputEditText) createAct.findViewById(R.id.et_message)).setText("Dual SIM test");
        createAct.findViewById(R.id.btn_preview).performClick();

        Intent previewIntent = Shadows.shadowOf(createAct).getNextStartedActivity();
        assertNotNull(previewIntent);

        // Permissions granted, but with 2 SIMs and no default SIM, draft SIM stays unset until picked
        grantPermissions();
        ActivityController<CampaignPreviewActivity> previewCtrl =
                Robolectric.buildActivity(CampaignPreviewActivity.class, previewIntent).setup();
        CampaignPreviewActivity previewAct = previewCtrl.get();

        previewAct.findViewById(R.id.btn_confirm_start).performClick();
        AlertDialog simPicker = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("Expected dual-SIM picker dialog", simPicker);
        // Pick SIM 2 (index 1 -> subId 2)
        simPicker.getListView().performItemClick(null, 1, 1);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        assertEquals(2, CampaignDraftHolder.getDraft().selectedSimSubId);

        AlertDialog confirmDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("Expected confirm dialog after picking SIM", confirmDialog);
        assertNotSame(simPicker, confirmDialog);
        confirmDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        flushAsyncAndMainLooper();

        Intent detailIntent = Shadows.shadowOf(previewAct).getNextStartedActivity();
        assertNotNull(detailIntent);
        long campaignId = detailIntent.getLongExtra(CampaignDetailActivity.EXTRA_CAMPAIGN_ID, -1L);

        CampaignEntity saved = com.monir.msgflow.util.AppExecutors.getInstance().serialIO()
                .submit(() -> AppDatabase.getInstance(app).campaignDao().getById(campaignId)).get();
        assertNotNull(saved);
        assertEquals(2, saved.selectedSimSubscriptionId);
    }

    @Test
    public void assignSimIfUnassigned_locksDraftSimOnceAndNeverOverwritesExistingLock() throws Exception {
        com.monir.msgflow.util.AppExecutors.getInstance().serialIO().submit(() -> {
            CampaignRepository repo = new CampaignRepository(app);
            CampaignEntity c = new CampaignEntity();
            c.campaignName = "Unassigned Draft";
            c.messageMode = CampaignEntity.MODE_SAME;
            c.sourceType = CampaignEntity.SOURCE_PASTE_NUMBERS;
            c.selectedSimSubscriptionId = -1;
            c.selectedSimDisplayName = "";
            c.campaignStatus = CampaignEntity.STATUS_DRAFT;

            SmsQueueEntity q = new SmsQueueEntity();
            q.phoneNumber = "01712345678";
            q.messageBody = "Draft msg";
            long cid = repo.createCampaignWithQueueSync(c, Collections.singletonList(q));

            AppDatabase db = AppDatabase.getInstance(app);
            int first = db.campaignDao().assignSimIfUnassigned(cid, 5, "SIM 1 · GP", System.currentTimeMillis());
            assertEquals(1, first);
            assertEquals(5, db.campaignDao().getById(cid).selectedSimSubscriptionId);

            // Attempting to assign another SIM once locked must be a no-op
            int second = db.campaignDao().assignSimIfUnassigned(cid, 9, "SIM 2 · Robi", System.currentTimeMillis());
            assertEquals(0, second);
            assertEquals(5, db.campaignDao().getById(cid).selectedSimSubscriptionId);
            return null;
        }).get();
    }

    @Test
    @Config(qualifiers = "bn-night")
    public void templatesDialog_selectSaveDeleteAndPreview_inBengaliDarkMode() {
        grantPermissions();
        setActiveSims(makeSim(1, 0, "GP", "GP"));
        app.getSharedPreferences("msgflow_templates", android.content.Context.MODE_PRIVATE)
                .edit().clear().commit();

        ActivityController<CampaignCreateActivity> createCtrl =
                Robolectric.buildActivity(CampaignCreateActivity.class).setup();
        CampaignCreateActivity createAct = createCtrl.get();

        // Tap Templates button and pick first starter template
        createAct.findViewById(R.id.btn_templates).performClick();
        AlertDialog templatesDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("Expected templates dialog to open", templatesDialog);
        assertEquals(3, templatesDialog.getListView().getCount());

        templatesDialog.getListView().performItemClick(null, 0, 0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        TextInputEditText etMsg = createAct.findViewById(R.id.et_message);
        String applied = etMsg.getText() != null ? etMsg.getText().toString() : "";
        assertTrue(applied.contains("{name}"));
        assertEquals(android.view.View.VISIBLE, createAct.findViewById(R.id.card_live_preview).getVisibility());

        // Save a custom template with Bengali text + emoji
        etMsg.setText("ঈদ মোবারক {name} 🎉 শুভেচ্ছা রইলো!");
        createAct.findViewById(R.id.btn_save_template).performClick();
        AlertDialog saveDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("Expected save template dialog", saveDialog);
        saveDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        // Reopen Templates dialog: should now contain 4 templates
        createAct.findViewById(R.id.btn_templates).performClick();
        AlertDialog updatedDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull(updatedDialog);
        assertEquals(4, updatedDialog.getListView().getCount());

        // Tap Delete button -> delete the newly added template
        updatedDialog.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        AlertDialog deleteDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("Expected delete template dialog", deleteDialog);
        deleteDialog.getListView().performItemClick(null, 0, 0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(3, com.monir.msgflow.data.TemplateManager.getTemplates(app).size());

        // Paste a number and verify Preview opens cleanly with template text
        ((Chip) createAct.findViewById(R.id.chip_source_paste)).performClick();
        ((TextInputEditText) createAct.findViewById(R.id.et_pasted_numbers)).setText("01712345678");
        createAct.findViewById(R.id.btn_preview).performClick();
        Intent previewIntent = Shadows.shadowOf(createAct).getNextStartedActivity();
        assertNotNull(previewIntent);
        assertEquals(CampaignPreviewActivity.class.getName(), previewIntent.getComponent().getClassName());
    }

    @Test
    public void templatesDialog_recoversGracefullyFromCorruptSharedPreferences() {
        app.getSharedPreferences("msgflow_templates", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("seeded_defaults_v1", "not_a_boolean")
                .commit();

        ActivityController<CampaignCreateActivity> createCtrl =
                Robolectric.buildActivity(CampaignCreateActivity.class).setup();
        CampaignCreateActivity createAct = createCtrl.get();

        createAct.findViewById(R.id.btn_templates).performClick();
        AlertDialog templatesDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("Expected fallback starter templates dialog despite corrupt prefs", templatesDialog);
        assertEquals(3, templatesDialog.getListView().getCount());
    }

    @Test
    public void preview_displaysSelectedCurrencyAndRate() {
        SettingManager.setSmsCurrency("$");
        SettingManager.setSmsRate(0.05f);

        CampaignDraftHolder.Draft draft = new CampaignDraftHolder.Draft();
        draft.campaignName = "Currency Preview Test";
        draft.messageMode = CampaignEntity.MODE_SAME;
        draft.sourceType = CampaignEntity.SOURCE_PASTE_NUMBERS;
        draft.sourceLabel = "Pasted";
        draft.templateText = "Hello";
        draft.delayMs = 3000;
        CampaignDraftHolder.DraftRecipient r = new CampaignDraftHolder.DraftRecipient();
        r.phoneNumber = "01712345678";
        r.normalizedPhone = "01712345678";
        r.message = "Hello";
        r.segments = 1;
        r.valid = true;
        draft.recipients.add(r);
        CampaignDraftHolder.setDraft(draft);

        ActivityController<CampaignPreviewActivity> previewCtrl =
                Robolectric.buildActivity(CampaignPreviewActivity.class).setup();
        android.widget.TextView metaExtra = previewCtrl.get().findViewById(R.id.tv_meta_extra);
        String usdText = metaExtra.getText().toString();
        assertTrue("Expected USD cost in preview, got: " + usdText, usdText.contains("$0.05"));
        assertFalse("Did not expect BDT symbol when USD selected, got: " + usdText, usdText.contains("৳"));

        SettingManager.setSmsCurrency("SAR");
        SettingManager.setSmsRate(0.20f);
        previewCtrl.pause().resume();
        String sarText = metaExtra.getText().toString();
        assertTrue("Expected SAR cost in preview after resume, got: " + sarText, sarText.contains("SAR 0.20"));
    }
}
