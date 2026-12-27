/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;
import com.monir.msgflow.util.SpreadsheetExporter;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class HistoryAndReportTest {
    private AppDatabase db;
    private CampaignRepository repo;

    @Before
    public void setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repo = new CampaignRepository(db);
    }

    @After
    public void teardown() {
        db.close();
    }

    @Test
    public void historyFiltersAndSearch_coverAllSentFailedPendingUnknown() {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = "Salary Notice";
        c.messageMode = CampaignEntity.MODE_INDIVIDUAL;
        c.sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
        c.selectedSimSubscriptionId = 1;
        c.selectedSimDisplayName = "SIM 1 · GP";
        c.campaignStatus = CampaignEntity.STATUS_PAUSED;

        List<SmsQueueEntity> items = new ArrayList<>();
        String[] names = {"Rahim", "Karim", "Salma", "Nadia"};
        String[] phones = {"01711111111", "01822222222", "01933333333", "01644444444"};
        for (int i = 0; i < 4; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = names[i];
            q.phoneNumber = phones[i];
            q.messageBody = "বেতন বার্তা " + names[i];
            items.add(q);
        }
        long cid = repo.createCampaignWithQueueSync(c, items);
        List<SmsQueueEntity> q = db.smsQueueDao().getByCampaignSync(cid);
        long now = System.currentTimeMillis();

        // 0: SENT + DELIVERED
        db.smsQueueDao().markSending(q.get(0).smsId, now);
        db.smsQueueDao().markSent(q.get(0).smsId, now);
        db.smsQueueDao().markDelivered(q.get(0).smsId, now + 500);
        q.get(0).status = SmsQueueEntity.STATUS_SENT;
        q.get(0).deliveryStatus = SmsQueueEntity.DELIVERY_DELIVERED;
        repo.recordHistoryEntrySync(c, q.get(0), SmsQueueEntity.STATUS_SENT, null, null, now);

        // 1: FAILED
        db.smsQueueDao().markSending(q.get(1).smsId, now);
        db.smsQueueDao().markFailed(q.get(1).smsId, 1, "Balance low", now);
        q.get(1).status = SmsQueueEntity.STATUS_FAILED;
        repo.recordHistoryEntrySync(c, q.get(1), SmsQueueEntity.STATUS_FAILED, 1, "Balance low", null);

        // 2: UNKNOWN
        db.smsQueueDao().markSending(q.get(2).smsId, now);
        db.smsQueueDao().markUnknown(q.get(2).smsId, "Timeout", now);
        q.get(2).status = SmsQueueEntity.STATUS_UNKNOWN;
        repo.recordHistoryEntrySync(c, q.get(2), SmsQueueEntity.STATUS_UNKNOWN, null, "Timeout", null);

        // 3: remains PENDING

        assertEquals(4, db.smsHistoryDao().getAllCombinedSync("").size());
        assertEquals(1, db.smsHistoryDao().getFilteredSync("SENT", "").size());
        assertEquals(1, db.smsHistoryDao().getFilteredSync("FAILED", "").size());
        assertEquals(1, db.smsHistoryDao().getFilteredSync("UNKNOWN", "").size());
        assertEquals(1, db.smsHistoryDao().getPendingQueueAsHistorySync("").size());

        // Search by name, phone, and campaign name
        assertEquals(1, db.smsHistoryDao().getAllCombinedSync("Rahim").size());
        assertEquals(1, db.smsHistoryDao().getAllCombinedSync("01822222222").size());
        assertEquals(1, db.smsHistoryDao().getPendingQueueAsHistorySync("Nadia").size());
        assertEquals(4, db.smsHistoryDao().getAllCombinedSync("Salary Notice").size());
    }

    @Test
    public void exportHistoryAndReport_csvAndXlsxPreserveBanglaLeadingZerosAndCounts() throws Exception {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = "December Notice";
        c.messageMode = CampaignEntity.MODE_INDIVIDUAL;
        c.sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
        c.selectedSimSubscriptionId = 2;
        c.selectedSimDisplayName = "SIM 2 · Robi";
        c.campaignStatus = CampaignEntity.STATUS_COMPLETED;

        List<SmsQueueEntity> items = new ArrayList<>();
        SmsQueueEntity q1 = new SmsQueueEntity();
        q1.recipientName = "রহিম";
        q1.phoneNumber = "01312345678";
        q1.messageBody = "জরুরি বিজ্ঞপ্তি";
        items.add(q1);
        SmsQueueEntity q2 = new SmsQueueEntity();
        q2.recipientName = "করিম";
        q2.phoneNumber = "01798765432";
        q2.messageBody = "সভা আগামীকাল";
        items.add(q2);

        long cid = repo.createCampaignWithQueueSync(c, items);
        List<SmsQueueEntity> queued = db.smsQueueDao().getByCampaignSync(cid);
        long now = System.currentTimeMillis();
        db.smsQueueDao().markSending(queued.get(0).smsId, now);
        db.smsQueueDao().markSent(queued.get(0).smsId, now);
        db.smsQueueDao().markDelivered(queued.get(0).smsId, now + 100);
        repo.recordHistoryEntrySync(c, db.smsQueueDao().getById(queued.get(0).smsId),
                SmsQueueEntity.STATUS_SENT, null, null, now);

        db.smsQueueDao().markSending(queued.get(1).smsId, now);
        db.smsQueueDao().markFailed(queued.get(1).smsId, 1, "No balance", now);
        repo.recordHistoryEntrySync(c, db.smsQueueDao().getById(queued.get(1).smsId),
                SmsQueueEntity.STATUS_FAILED, 1, "No balance", null);

        List<SmsHistoryEntity> hist = db.smsHistoryDao().getAllCombinedSync("");
        CampaignStatusCounts counts = db.smsQueueDao().getCampaignCountsSync(cid);
        List<SmsQueueEntity> reportRows = db.smsQueueDao().getByCampaignSync(cid);

        // History CSV
        ByteArrayOutputStream hCsv = new ByteArrayOutputStream();
        SpreadsheetExporter.exportHistoryToCsv(hist, hCsv);
        String hCsvText = hCsv.toString(StandardCharsets.UTF_8);
        assertTrue(hCsvText.contains("01312345678"));
        assertTrue(hCsvText.contains("জরুরি বিজ্ঞপ্তি"));
        assertTrue(hCsvText.contains("DELIVERED"));

        // History XLSX
        ByteArrayOutputStream hXlsx = new ByteArrayOutputStream();
        SpreadsheetExporter.exportHistoryToXlsx(hist, hXlsx);
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(hXlsx.toByteArray()))) {
            assertEquals("SmsHistory", wb.getSheetAt(0).getSheetName());
            assertEquals(2, wb.getSheetAt(0).getLastRowNum());
        }

        // Report CSV
        ByteArrayOutputStream rCsv = new ByteArrayOutputStream();
        SpreadsheetExporter.exportCampaignReportToCsv(c, counts, reportRows, rCsv);
        String rCsvText = rCsv.toString(StandardCharsets.UTF_8);
        assertTrue(rCsvText.contains("Delivery Confirmed,1"));
        assertTrue(rCsvText.contains("Failed,1"));
        assertTrue(rCsvText.contains("01312345678"));

        // Report XLSX (Summary + Recipients sheets)
        ByteArrayOutputStream rXlsx = new ByteArrayOutputStream();
        SpreadsheetExporter.exportCampaignReportToXlsx(c, counts, reportRows, rXlsx);
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(rXlsx.toByteArray()))) {
            assertEquals(2, wb.getNumberOfSheets());
            assertEquals("Summary", wb.getSheetAt(0).getSheetName());
            assertEquals("Recipients", wb.getSheetAt(1).getSheetName());
            assertEquals("01312345678", wb.getSheetAt(1).getRow(1).getCell(1).getStringCellValue());
            assertEquals("@", wb.getSheetAt(1).getRow(1).getCell(1).getCellStyle().getDataFormatString());
        }
    }
}
