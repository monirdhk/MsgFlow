/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * In-memory handoff for large (500–5000 row) imported spreadsheets and campaign drafts,
 * avoiding Android Binder transaction size limits.
 */
public final class ImportSessionHolder {
    private static String sourceFileName = "";
    private static String[] titles = new String[0];
    private static List<HashMap<String, String>> rawRows = new ArrayList<>();
    private static List<Integer> sourceRowNumbers = new ArrayList<>();
    private static List<SpreadsheetImportAnalyzer.ParsedRow> campaignDraftRows = new ArrayList<>();

    private ImportSessionHolder() {
    }

    public static void setRawSpreadsheet(String fileName, String[] headers,
                                         List<HashMap<String, String>> rows,
                                         List<Integer> rowNums) {
        sourceFileName = fileName != null ? fileName : "";
        titles = headers != null ? headers : new String[0];
        rawRows = rows != null ? new ArrayList<>(rows) : new ArrayList<>();
        sourceRowNumbers = rowNums != null ? new ArrayList<>(rowNums) : new ArrayList<>();
    }

    public static String getSourceFileName() {
        return sourceFileName;
    }

    public static String[] getTitles() {
        return titles;
    }

    public static List<HashMap<String, String>> getRawRows() {
        return rawRows;
    }

    public static List<Integer> getSourceRowNumbers() {
        return sourceRowNumbers;
    }

    public static void setCampaignDraftRows(String fileName, List<SpreadsheetImportAnalyzer.ParsedRow> rows) {
        sourceFileName = fileName != null ? fileName : "Excel Import";
        campaignDraftRows = rows != null ? new ArrayList<>(rows) : new ArrayList<>();
    }

    public static List<SpreadsheetImportAnalyzer.ParsedRow> getCampaignDraftRows() {
        return campaignDraftRows;
    }

    public static void clearCampaignDraft() {
        campaignDraftRows.clear();
    }
}
