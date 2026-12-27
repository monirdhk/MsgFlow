/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.util.PhoneNumberUtils;

/**
 * Auto-detects spreadsheet columns (English & Bangla aliases) and validates imported rows
 * for both Contact Import and Personalized Campaign Import modes.
 */
public class SpreadsheetImportAnalyzer {
    public static final String MODE_CONTACTS = "CONTACTS";
    public static final String MODE_CAMPAIGN = "CAMPAIGN";

    public static class ColumnMapping {
        public String nameCol = "";
        public String phoneCol = "";
        public String messageCol = "";
        public String emailCol = "";
        public String employeeIdCol = "";
        public String designationCol = "";
        public String departmentCol = "";
        public String organizationCol = "";
        public String notesCol = "";
    }

    public static class ParsedRow {
        public static final String STATUS_VALID = "VALID";
        public static final String STATUS_DUPLICATE_IN_FILE = "DUP_FILE";
        public static final String STATUS_DUPLICATE_IN_DB = "DUP_DB";
        public static final String STATUS_INVALID_PHONE = "INVALID_PHONE";
        public static final String STATUS_EMPTY_MESSAGE = "EMPTY_MSG";

        public int sourceRowNumber;
        public String name = "";
        public String phoneNumber = "";
        public String normalizedPhone = "";
        public String message = "";
        public String email = "";
        public String employeeId = "";
        public String designation = "";
        public String department = "";
        public String organization = "";
        public String notes = "";
        public Map<String, String> rawRow = new HashMap<>();

        public String status = STATUS_VALID;
        public String reason = "";
        public Long existingContactId = null;

        /** Used when user chooses Manual Review per-row resolution. */
        public boolean skip = false;
        public boolean updateExisting = false;

        public boolean isValid() {
            return STATUS_VALID.equals(status);
        }

        public boolean isDuplicate() {
            return STATUS_DUPLICATE_IN_FILE.equals(status) || STATUS_DUPLICATE_IN_DB.equals(status);
        }
    }

    public static class AnalysisReport {
        public final List<ParsedRow> rows = new ArrayList<>();
        public int totalRows;
        public int validCount;
        public int duplicateInFileCount;
        public int duplicateInDbCount;
        public int invalidPhoneCount;
        public int emptyMessageCount;

        public int totalDuplicates() {
            return duplicateInFileCount + duplicateInDbCount;
        }
    }

    public static ColumnMapping autoDetectMapping(String[] titles) {
        ColumnMapping m = new ColumnMapping();
        if (titles == null) return m;
        for (String t : titles) {
            if (t == null) continue;
            String key = t.trim().toLowerCase(Locale.ROOT);
            if (m.phoneCol.isEmpty() && matchesAny(key, "mobile", "phone", "number", "cell", "contact", "tel", "msisdn", "মোবাইল", "ফোন", "নম্বর")) {
                m.phoneCol = t;
            } else if (m.messageCol.isEmpty() && matchesAny(key, "message", "sms", "text", "body", "content", "notice", "মেসেজ", "বার্তা")) {
                m.messageCol = t;
            } else if (m.nameCol.isEmpty() && matchesAny(key, "name", "full name", "recipient", "employee name", "নাম")) {
                m.nameCol = t;
            } else if (m.emailCol.isEmpty() && matchesAny(key, "email", "e-mail", "mail", "ইমেইল")) {
                m.emailCol = t;
            } else if (m.employeeIdCol.isEmpty() && matchesAny(key, "employee id", "emp id", "empid", "id", "staff id", "আইডি")) {
                m.employeeIdCol = t;
            } else if (m.designationCol.isEmpty() && matchesAny(key, "designation", "title", "role", "position", "পদবি")) {
                m.designationCol = t;
            } else if (m.departmentCol.isEmpty() && matchesAny(key, "department", "dept", "division", "unit", "বিভাগ")) {
                m.departmentCol = t;
            } else if (m.organizationCol.isEmpty() && matchesAny(key, "organization", "organisation", "company", "office", "branch", "org", "প্রতিষ্ঠান")) {
                m.organizationCol = t;
            } else if (m.notesCol.isEmpty() && matchesAny(key, "notes", "note", "remarks", "remark", "comment", "মন্তব্য")) {
                m.notesCol = t;
            }
        }
        return m;
    }

    private static boolean matchesAny(String value, String... aliases) {
        for (String a : aliases) {
            if (value.equals(a) || value.contains(a)) return true;
        }
        return false;
    }

    public static AnalysisReport analyze(String mode,
                                         List<HashMap<String, String>> rawRows,
                                         List<Integer> sourceRowNumbers,
                                         ColumnMapping mapping,
                                         Map<String, ContactEntity> existingByNormalizedPhone) {
        AnalysisReport report = new AnalysisReport();
        if (rawRows == null) return report;

        Set<String> seenNormalized = new HashSet<>();
        for (int i = 0; i < rawRows.size(); i++) {
            HashMap<String, String> raw = rawRows.get(i);
            ParsedRow pr = new ParsedRow();
            pr.sourceRowNumber = (sourceRowNumbers != null && i < sourceRowNumbers.size())
                    ? sourceRowNumbers.get(i) : (i + 2);
            pr.rawRow = raw != null ? new HashMap<>(raw) : new HashMap<>();

            pr.name = get(raw, mapping.nameCol);
            String rawPhone = get(raw, mapping.phoneCol);
            pr.phoneNumber = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(rawPhone);
            pr.normalizedPhone = PhoneNumberUtils.normalizeForComparison(pr.phoneNumber);
            pr.message = get(raw, mapping.messageCol);
            pr.email = get(raw, mapping.emailCol);
            pr.employeeId = get(raw, mapping.employeeIdCol);
            pr.designation = get(raw, mapping.designationCol);
            pr.department = get(raw, mapping.departmentCol);
            pr.organization = get(raw, mapping.organizationCol);
            pr.notes = get(raw, mapping.notesCol);

            validateSingleRow(pr, mode, seenNormalized, existingByNormalizedPhone);
            report.rows.add(pr);
            report.totalRows++;
            switch (pr.status) {
                case ParsedRow.STATUS_VALID -> report.validCount++;
                case ParsedRow.STATUS_DUPLICATE_IN_FILE -> report.duplicateInFileCount++;
                case ParsedRow.STATUS_DUPLICATE_IN_DB -> report.duplicateInDbCount++;
                case ParsedRow.STATUS_INVALID_PHONE -> report.invalidPhoneCount++;
                case ParsedRow.STATUS_EMPTY_MESSAGE -> report.emptyMessageCount++;
            }
        }
        return report;
    }

    public static AnalysisReport revalidateEditedRows(String mode,
                                                      List<ParsedRow> rows,
                                                      Map<String, ContactEntity> existingByNormalizedPhone) {
        AnalysisReport report = new AnalysisReport();
        Set<String> seen = new HashSet<>();
        for (ParsedRow pr : rows) {
            pr.phoneNumber = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(pr.phoneNumber);
            pr.normalizedPhone = PhoneNumberUtils.normalizeForComparison(pr.phoneNumber);
            pr.status = ParsedRow.STATUS_VALID;
            pr.reason = "";
            pr.existingContactId = null;
            validateSingleRow(pr, mode, seen, existingByNormalizedPhone);
            report.rows.add(pr);
            report.totalRows++;
            switch (pr.status) {
                case ParsedRow.STATUS_VALID -> report.validCount++;
                case ParsedRow.STATUS_DUPLICATE_IN_FILE -> report.duplicateInFileCount++;
                case ParsedRow.STATUS_DUPLICATE_IN_DB -> report.duplicateInDbCount++;
                case ParsedRow.STATUS_INVALID_PHONE -> report.invalidPhoneCount++;
                case ParsedRow.STATUS_EMPTY_MESSAGE -> report.emptyMessageCount++;
            }
        }
        return report;
    }

    private static void validateSingleRow(ParsedRow pr, String mode,
                                          Set<String> seenNormalized,
                                          Map<String, ContactEntity> existingByNormalizedPhone) {
        if (!PhoneNumberUtils.isValidPhoneNumber(pr.phoneNumber)) {
            pr.status = ParsedRow.STATUS_INVALID_PHONE;
            pr.reason = pr.phoneNumber.isEmpty() ? "Missing mobile number" : "Invalid mobile number";
            pr.skip = true;
            return;
        }
        if (MODE_CAMPAIGN.equals(mode) && (pr.message == null || pr.message.trim().isEmpty())) {
            pr.status = ParsedRow.STATUS_EMPTY_MESSAGE;
            pr.reason = "Message is empty";
            pr.skip = true;
            return;
        }
        if (seenNormalized.contains(pr.normalizedPhone)) {
            pr.status = ParsedRow.STATUS_DUPLICATE_IN_FILE;
            pr.reason = "Duplicate number in file";
            return;
        }
        seenNormalized.add(pr.normalizedPhone);

        if (MODE_CONTACTS.equals(mode) && existingByNormalizedPhone != null) {
            ContactEntity existing = existingByNormalizedPhone.get(pr.normalizedPhone);
            if (existing != null) {
                pr.status = ParsedRow.STATUS_DUPLICATE_IN_DB;
                pr.reason = "Exists in contacts (" + existing.name + ")";
                pr.existingContactId = existing.contactId;
            }
        }
    }

    private static String get(Map<String, String> map, String col) {
        if (map == null || col == null || col.isEmpty()) return "";
        String val = map.get(col);
        return val == null ? "" : val.trim();
    }
}
