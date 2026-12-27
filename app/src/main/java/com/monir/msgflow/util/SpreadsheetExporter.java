/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.data.SpreadsheetImportAnalyzer;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;

/**
 * Exports Contacts, Campaign Import Rows, SMS History, and Campaign Reports
 * to UTF-8 CSV (with BOM for Excel compatibility) and XLSX (with explicit '@' text format
 * on phone number columns to preserve leading zeros and prevent scientific notation).
 */
public final class SpreadsheetExporter {
    private static final String UTF8_BOM = "\uFEFF";

    private SpreadsheetExporter() {
    }

    public static void exportContactsToCsv(List<ContactEntity> contacts, OutputStream out) throws IOException {
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            w.write(UTF8_BOM);
            writeCsvRow(w, "Name", "Mobile", "Email", "Employee ID", "Designation", "Department", "Organization", "Notes");
            for (ContactEntity c : contacts) {
                writeCsvRow(w, c.name, c.phoneNumber, c.email, c.employeeId, c.designation, c.department, c.organization, c.notes);
            }
            w.flush();
        }
    }

    public static void exportContactsToXlsx(List<ContactEntity> contacts, OutputStream out) throws IOException {
        try (Workbook wb = new XSSFWorkbook()) {
            CellStyle textStyle = createTextStyle(wb);
            Sheet sheet = wb.createSheet("Contacts");
            writeXlsxHeader(sheet, textStyle, "Name", "Mobile", "Email", "Employee ID", "Designation", "Department", "Organization", "Notes");
            int r = 1;
            for (ContactEntity c : contacts) {
                Row row = sheet.createRow(r++);
                setTextCell(row, 0, c.name, textStyle);
                setTextCell(row, 1, c.phoneNumber, textStyle);
                setTextCell(row, 2, c.email, textStyle);
                setTextCell(row, 3, c.employeeId, textStyle);
                setTextCell(row, 4, c.designation, textStyle);
                setTextCell(row, 5, c.department, textStyle);
                setTextCell(row, 6, c.organization, textStyle);
                setTextCell(row, 7, c.notes, textStyle);
            }
            wb.write(out);
            out.flush();
        }
    }

    public static void exportCampaignRowsToCsv(List<SpreadsheetImportAnalyzer.ParsedRow> rows, OutputStream out) throws IOException {
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            w.write(UTF8_BOM);
            writeCsvRow(w, "Name", "Mobile", "Message", "Employee ID", "Department", "Designation", "Status", "Notes");
            for (SpreadsheetImportAnalyzer.ParsedRow row : rows) {
                writeCsvRow(w, row.name, row.phoneNumber, row.message, row.employeeId, row.department, row.designation, row.status, row.reason);
            }
            w.flush();
        }
    }

    public static void exportCampaignRowsToXlsx(List<SpreadsheetImportAnalyzer.ParsedRow> rows, OutputStream out) throws IOException {
        try (Workbook wb = new XSSFWorkbook()) {
            CellStyle textStyle = createTextStyle(wb);
            Sheet sheet = wb.createSheet("CampaignImport");
            writeXlsxHeader(sheet, textStyle, "Name", "Mobile", "Message", "Employee ID", "Department", "Designation", "Status", "Notes");
            int r = 1;
            for (SpreadsheetImportAnalyzer.ParsedRow pr : rows) {
                Row row = sheet.createRow(r++);
                setTextCell(row, 0, pr.name, textStyle);
                setTextCell(row, 1, pr.phoneNumber, textStyle);
                setTextCell(row, 2, pr.message, textStyle);
                setTextCell(row, 3, pr.employeeId, textStyle);
                setTextCell(row, 4, pr.department, textStyle);
                setTextCell(row, 5, pr.designation, textStyle);
                setTextCell(row, 6, pr.status, textStyle);
                setTextCell(row, 7, pr.reason, textStyle);
            }
            wb.write(out);
            out.flush();
        }
    }

    public static void exportHistoryToCsv(List<SmsHistoryEntity> history, OutputStream out) throws IOException {
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm:ss", Locale.US);
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            w.write(UTF8_BOM);
            writeCsvRow(w, "Campaign", "Recipient Name", "Mobile", "Message", "Date", "Time", "Status", "Delivery Status", "Attempt", "Error Code", "Error Details");
            for (SmsHistoryEntity h : history) {
                long ts = h.sentAt != null ? h.sentAt : h.createdAt;
                Date d = new Date(ts);
                writeCsvRow(w, h.campaignName, h.recipientName, h.phoneNumber, h.messageBody,
                        df.format(d), tf.format(d), h.status, h.deliveryStatus,
                        String.valueOf(h.attemptNumber),
                        h.errorCode != null ? String.valueOf(h.errorCode) : "",
                        h.errorMessage);
            }
            w.flush();
        }
    }

    public static void exportHistoryToXlsx(List<SmsHistoryEntity> history, OutputStream out) throws IOException {
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm:ss", Locale.US);
        try (Workbook wb = new XSSFWorkbook()) {
            CellStyle textStyle = createTextStyle(wb);
            Sheet sheet = wb.createSheet("SmsHistory");
            writeXlsxHeader(sheet, textStyle, "Campaign", "Recipient Name", "Mobile", "Message", "Date", "Time", "Status", "Delivery Status", "Attempt", "Error Code", "Error Details");
            int r = 1;
            for (SmsHistoryEntity h : history) {
                long ts = h.sentAt != null ? h.sentAt : h.createdAt;
                Date d = new Date(ts);
                Row row = sheet.createRow(r++);
                setTextCell(row, 0, h.campaignName, textStyle);
                setTextCell(row, 1, h.recipientName, textStyle);
                setTextCell(row, 2, h.phoneNumber, textStyle);
                setTextCell(row, 3, h.messageBody, textStyle);
                setTextCell(row, 4, df.format(d), textStyle);
                setTextCell(row, 5, tf.format(d), textStyle);
                setTextCell(row, 6, h.status, textStyle);
                setTextCell(row, 7, h.deliveryStatus, textStyle);
                setTextCell(row, 8, String.valueOf(h.attemptNumber), textStyle);
                setTextCell(row, 9, h.errorCode != null ? String.valueOf(h.errorCode) : "", textStyle);
                setTextCell(row, 10, h.errorMessage, textStyle);
            }
            wb.write(out);
            out.flush();
        }
    }

    public static void exportCampaignReportToCsv(CampaignEntity campaign,
                                                 CampaignStatusCounts counts,
                                                 List<SmsQueueEntity> items,
                                                 OutputStream out) throws IOException {
        SimpleDateFormat dt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            w.write(UTF8_BOM);
            writeCsvRow(w, "Campaign Report");
            writeCsvRow(w, "Campaign Name", campaign.campaignName);
            writeCsvRow(w, "Status", campaign.campaignStatus);
            writeCsvRow(w, "Mode", campaign.messageMode);
            writeCsvRow(w, "SIM", campaign.selectedSimDisplayName);
            writeCsvRow(w, "Created At", formatTs(dt, campaign.createdAt));
            writeCsvRow(w, "Started At", campaign.startedAt != null ? formatTs(dt, campaign.startedAt) : "");
            writeCsvRow(w, "Completed At", campaign.completedAt != null ? formatTs(dt, campaign.completedAt) : "");
            writeCsvRow(w, "Total Recipients", String.valueOf(counts.total));
            writeCsvRow(w, "Sent (Submitted)", String.valueOf(counts.sent));
            writeCsvRow(w, "Delivery Confirmed", String.valueOf(counts.delivered));
            writeCsvRow(w, "Failed", String.valueOf(counts.failed));
            writeCsvRow(w, "Pending", String.valueOf(counts.pending));
            writeCsvRow(w, "Unknown", String.valueOf(counts.unknown));
            w.newLine();
            writeCsvRow(w, "Recipient Name", "Mobile", "Message", "Status", "Delivery Status", "Attempts", "Sent At", "Error Code", "Error Details");
            for (SmsQueueEntity q : items) {
                writeCsvRow(w, q.recipientName, q.phoneNumber, q.messageBody, q.status, q.deliveryStatus,
                        String.valueOf(q.attemptCount),
                        q.sentAt != null ? formatTs(dt, q.sentAt) : "",
                        q.errorCode != null ? String.valueOf(q.errorCode) : "",
                        q.errorMessage);
            }
            w.flush();
        }
    }

    public static void exportCampaignReportToXlsx(CampaignEntity campaign,
                                                  CampaignStatusCounts counts,
                                                  List<SmsQueueEntity> items,
                                                  OutputStream out) throws IOException {
        SimpleDateFormat dt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        try (Workbook wb = new XSSFWorkbook()) {
            CellStyle textStyle = createTextStyle(wb);
            Sheet summary = wb.createSheet("Summary");
            String[][] kv = {
                    {"Campaign Name", campaign.campaignName},
                    {"Status", campaign.campaignStatus},
                    {"Mode", campaign.messageMode},
                    {"Source", campaign.sourceLabel != null ? campaign.sourceLabel : campaign.sourceType},
                    {"Selected SIM", campaign.selectedSimDisplayName},
                    {"Created At", formatTs(dt, campaign.createdAt)},
                    {"Started At", campaign.startedAt != null ? formatTs(dt, campaign.startedAt) : ""},
                    {"Completed At", campaign.completedAt != null ? formatTs(dt, campaign.completedAt) : ""},
                    {"Total Recipients", String.valueOf(counts.total)},
                    {"Sent (Submitted)", String.valueOf(counts.sent)},
                    {"Delivery Confirmed", String.valueOf(counts.delivered)},
                    {"Failed", String.valueOf(counts.failed)},
                    {"Pending", String.valueOf(counts.pending)},
                    {"Unknown", String.valueOf(counts.unknown)}
            };
            for (int i = 0; i < kv.length; i++) {
                Row row = summary.createRow(i);
                setTextCell(row, 0, kv[i][0], textStyle);
                setTextCell(row, 1, kv[i][1], textStyle);
            }

            Sheet details = wb.createSheet("Recipients");
            writeXlsxHeader(details, textStyle, "Recipient Name", "Mobile", "Message", "Status", "Delivery Status", "Attempts", "Sent At", "Error Code", "Error Details");
            int r = 1;
            for (SmsQueueEntity q : items) {
                Row row = details.createRow(r++);
                setTextCell(row, 0, q.recipientName, textStyle);
                setTextCell(row, 1, q.phoneNumber, textStyle);
                setTextCell(row, 2, q.messageBody, textStyle);
                setTextCell(row, 3, q.status, textStyle);
                setTextCell(row, 4, q.deliveryStatus, textStyle);
                setTextCell(row, 5, String.valueOf(q.attemptCount), textStyle);
                setTextCell(row, 6, q.sentAt != null ? formatTs(dt, q.sentAt) : "", textStyle);
                setTextCell(row, 7, q.errorCode != null ? String.valueOf(q.errorCode) : "", textStyle);
                setTextCell(row, 8, q.errorMessage, textStyle);
            }
            wb.write(out);
            out.flush();
        }
    }

    private static CellStyle createTextStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        DataFormat fmt = wb.createDataFormat();
        style.setDataFormat(fmt.getFormat("@"));
        return style;
    }

    private static void writeXlsxHeader(Sheet sheet, CellStyle style, String... headers) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            setTextCell(row, i, headers[i], style);
        }
    }

    private static void setTextCell(Row row, int col, String value, CellStyle textStyle) {
        Cell cell = row.createCell(col);
        cell.setCellStyle(textStyle);
        cell.setCellValue(value == null ? "" : value);
    }

    private static void writeCsvRow(BufferedWriter w, String... values) throws IOException {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) w.write(',');
            w.write(escapeCsv(values[i]));
        }
        w.newLine();
    }

    private static String escapeCsv(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static String formatTs(SimpleDateFormat dt, long ts) {
        return ts > 0 ? dt.format(new Date(ts)) : "";
    }
}
