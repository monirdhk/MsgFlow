/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.util.SpreadsheetExporter;
import com.monir.msgflow.util.SpreadsheetReader;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SpreadsheetImportExportTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void csvImport_banglaLeadingZerosAndQuotedCommas() throws Exception {
        File csv = tmp.newFile("bangla_contacts.csv");
        try (OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(csv), StandardCharsets.UTF_8)) {
            w.write("\uFEFFName,Mobile,Message,Department\n");
            w.write("রহিম,01312345678,\"আপনার বেতন, অক্টোবর মাস, সম্পন্ন হয়েছে।\",Finance\n");
            w.write("করিম,01412345678,\"আগামীকাল সকাল ১০টায় অফিস মিটিং।\",HR\n");
            w.write("BadRow,abc123,\"Test\",IT\n");
            w.write("EmptyMsg,01712345678,,IT\n");
            w.write("DupRow,+8801312345678,\"Duplicate!\",Finance\n");
        }

        SpreadsheetReader reader = new SpreadsheetReader();
        reader.read(csv.getAbsolutePath());
        List<HashMap<String, String>> rows = reader.readContent();
        assertEquals(5, rows.size());

        SpreadsheetImportAnalyzer.ColumnMapping map = SpreadsheetImportAnalyzer.autoDetectMapping(reader.getTitles());
        assertEquals("Mobile", map.phoneCol);
        assertEquals("Message", map.messageCol);
        assertEquals("Name", map.nameCol);

        SpreadsheetImportAnalyzer.AnalysisReport report = SpreadsheetImportAnalyzer.analyze(
                SpreadsheetImportAnalyzer.MODE_CAMPAIGN, rows, reader.getSourceRowNumbers(), map, null);

        assertEquals(5, report.totalRows);
        assertEquals(2, report.validCount);
        assertEquals(1, report.invalidPhoneCount);
        assertEquals(1, report.emptyMessageCount);
        assertEquals(1, report.duplicateInFileCount);
        assertEquals("01312345678", report.rows.get(0).phoneNumber);
        assertEquals("আপনার বেতন, অক্টোবর মাস, সম্পন্ন হয়েছে।", report.rows.get(0).message);
    }

    @Test
    public void xlsxImport_preventsScientificNotationAndSupports550Rows() throws Exception {
        File xlsx = tmp.newFile("campaign_550.xlsx");
        try (Workbook wb = new XSSFWorkbook(); FileOutputStream fos = new FileOutputStream(xlsx)) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Mobile");
            header.createCell(1).setCellValue("Message");
            header.createCell(2).setCellValue("Name");

            for (int i = 0; i < 550; i++) {
                Row row = sheet.createRow(i + 1);
                if (i == 0) {
                    // Numeric cell simulating Excel stripping leading zero: 1712345678
                    row.createCell(0).setCellValue(1712345678d);
                } else {
                    row.createCell(0).setCellValue(String.format("017%08d", i));
                }
                row.createCell(1).setCellValue("বার্তা #" + (i + 1) + " - অফিস নোটিশ");
                row.createCell(2).setCellValue("User " + (i + 1));
            }
            wb.write(fos);
        }

        SpreadsheetReader reader = new SpreadsheetReader();
        reader.read(xlsx.getAbsolutePath());
        List<HashMap<String, String>> rows = reader.readContent();
        assertEquals(550, rows.size());

        SpreadsheetImportAnalyzer.ColumnMapping map = SpreadsheetImportAnalyzer.autoDetectMapping(reader.getTitles());
        SpreadsheetImportAnalyzer.AnalysisReport report = SpreadsheetImportAnalyzer.analyze(
                SpreadsheetImportAnalyzer.MODE_CAMPAIGN, rows, reader.getSourceRowNumbers(), map, null);

        assertEquals(550, report.totalRows);
        assertEquals(550, report.validCount);
        assertEquals("01712345678", report.rows.get(0).phoneNumber); // leading zero restored!
        assertFalse(report.rows.get(0).phoneNumber.contains("E")); // no scientific notation!
    }

    @Test
    public void xlsImport_andDbDuplicateDetection() throws Exception {
        File xls = tmp.newFile("legacy.xls");
        try (Workbook wb = new HSSFWorkbook(); FileOutputStream fos = new FileOutputStream(xls)) {
            Sheet sheet = wb.createSheet("Contacts");
            Row h = sheet.createRow(0);
            h.createCell(0).setCellValue("Name");
            h.createCell(1).setCellValue("Mobile");
            h.createCell(2).setCellValue("Department");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Rahim");
            r1.createCell(1).setCellValue("01312345678");
            r1.createCell(2).setCellValue("Finance");

            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("Karim");
            r2.createCell(1).setCellValue("01912345678");
            r2.createCell(2).setCellValue("HR");
            wb.write(fos);
        }

        SpreadsheetReader reader = new SpreadsheetReader();
        reader.read(xls.getAbsolutePath());
        Map<String, ContactEntity> existing = new HashMap<>();
        ContactEntity rahim = new ContactEntity();
        rahim.contactId = 42L;
        rahim.name = "Rahim Old";
        rahim.normalizedPhone = "01312345678";
        existing.put("01312345678", rahim);

        SpreadsheetImportAnalyzer.AnalysisReport report = SpreadsheetImportAnalyzer.analyze(
                SpreadsheetImportAnalyzer.MODE_CONTACTS,
                reader.readContent(),
                reader.getSourceRowNumbers(),
                SpreadsheetImportAnalyzer.autoDetectMapping(reader.getTitles()),
                existing);

        assertEquals(1, report.validCount);
        assertEquals(1, report.duplicateInDbCount);
        assertEquals(Long.valueOf(42L), report.rows.get(0).existingContactId);
    }

    @Test
    public void odsImport_preservesBanglaAndLeadingZeros() throws Exception {
        File ods = tmp.newFile("test.ods");
        String contentXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" "
                + "xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\" "
                + "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\">"
                + "<office:body><office:spreadsheet><table:table table:name=\"Sheet1\">"
                + "<table:table-row><table:table-cell><text:p>Name</text:p></table:table-cell><table:table-cell><text:p>Mobile</text:p></table:table-cell></table:table-row>"
                + "<table:table-row><table:table-cell><text:p>সালমা</text:p></table:table-cell><table:table-cell><text:p>01812345678</text:p></table:table-cell></table:table-row>"
                + "</table:table></office:spreadsheet></office:body></office:document-content>";
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(ods))) {
            zos.putNextEntry(new ZipEntry("content.xml"));
            zos.write(contentXml.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        SpreadsheetReader reader = new SpreadsheetReader();
        reader.read(ods.getAbsolutePath());
        List<HashMap<String, String>> rows = reader.readContent();
        assertEquals(1, rows.size());
        assertEquals("সালমা", rows.get(0).get("Name"));
        assertEquals("01812345678", rows.get(0).get("Mobile"));
    }

    @Test
    public void exportContacts_csvAndXlsxRoundTripPreservesLeadingZerosAndBangla() throws Exception {
        List<ContactEntity> contacts = new ArrayList<>();
        ContactEntity c = new ContactEntity();
        c.name = "রহিম আহমেদ";
        c.phoneNumber = "01312345678";
        c.employeeId = "1001";
        c.department = "Finance";
        contacts.add(c);

        File csvOut = tmp.newFile("out.csv");
        try (FileOutputStream fos = new FileOutputStream(csvOut)) {
            SpreadsheetExporter.exportContactsToCsv(contacts, fos);
        }
        SpreadsheetReader csvReader = new SpreadsheetReader();
        csvReader.read(csvOut.getAbsolutePath());
        assertEquals("01312345678", csvReader.readContent().get(0).get("Mobile"));
        assertEquals("রহিম আহমেদ", csvReader.readContent().get(0).get("Name"));

        File xlsxOut = tmp.newFile("out.xlsx");
        try (FileOutputStream fos = new FileOutputStream(xlsxOut)) {
            SpreadsheetExporter.exportContactsToXlsx(contacts, fos);
        }
        SpreadsheetReader xlsxReader = new SpreadsheetReader();
        xlsxReader.read(xlsxOut.getAbsolutePath());
        assertEquals("01312345678", xlsxReader.readContent().get(0).get("Mobile"));
        assertEquals("রহিম আহমেদ", xlsxReader.readContent().get(0).get("Name"));
    }
}
