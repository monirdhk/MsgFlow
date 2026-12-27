/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.monir.msgflow.R;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.exception.DataLoadFailed;

/**
 * RFC 4180 CSV parser supporting UTF-8 BOM, quoted fields, embedded commas/newlines,
 * and Bangla Unicode text. Keeps every cell value strictly as a String.
 */
class CsvSpreadsheetParser implements SpreadsheetParser {
    private String[] titles;
    private ArrayList<HashMap<String, String>> content;
    private List<Integer> sourceRowNumbers;

    @Override
    public boolean supports(String extension) {
        return ".csv".equals(extension);
    }

    @Override
    public void parse(String path) throws DataLoadFailed {
        content = new ArrayList<>();
        sourceRowNumbers = new ArrayList<>();

        List<List<String>> allRows = new ArrayList<>();
        List<Integer> rowNums = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
            StringBuilder record = new StringBuilder();
            boolean inQuotes = false;
            int lineNum = 0;
            int recordStartLine = 1;
            String line;
            while ((line = reader.readLine()) != null) {
                lineNum++;
                if (lineNum == 1 && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1); // Strip UTF-8 BOM
                }
                if (!inQuotes) {
                    recordStartLine = lineNum;
                    record.setLength(0);
                    record.append(line);
                } else {
                    record.append('\n').append(line);
                }

                // Track quote state across physical lines
                for (int i = 0; i < line.length(); i++) {
                    if (line.charAt(i) == '"') {
                        inQuotes = !inQuotes;
                    }
                }

                if (!inQuotes) {
                    List<String> fields = parseCsvLine(record.toString());
                    if (!isRowEmpty(fields)) {
                        allRows.add(fields);
                        rowNums.add(recordStartLine);
                        if (allRows.size() - 1 > Settings.EXCEL_ROW_COUNT_MAX) {
                            throw new DataLoadFailed(R.string.file_too_much_row);
                        }
                    }
                }
            }
            if (inQuotes && record.length() > 0) {
                List<String> fields = parseCsvLine(record.toString());
                if (!isRowEmpty(fields)) {
                    allRows.add(fields);
                    rowNums.add(recordStartLine);
                }
            }
        } catch (IOException e) {
            throw new DataLoadFailed(e);
        }

        if (allRows.isEmpty()) {
            throw new DataLoadFailed(R.string.error_no_header);
        }

        List<String> header = allRows.get(0);
        List<Integer> validIndices = new ArrayList<>();
        List<String> headerTitles = new ArrayList<>();
        for (int i = 0; i < header.size(); i++) {
            String h = header.get(i).trim();
            if (!h.isEmpty()) {
                headerTitles.add(h);
                validIndices.add(i);
            }
        }
        if (headerTitles.isEmpty()) {
            throw new DataLoadFailed(R.string.error_empty_title_column);
        }
        titles = headerTitles.toArray(new String[0]);

        if (allRows.size() <= 1) {
            throw new DataLoadFailed(R.string.error_empty_content);
        }

        for (int r = 1; r < allRows.size(); r++) {
            List<String> row = allRows.get(r);
            HashMap<String, String> map = new HashMap<>();
            boolean hasAny = false;
            for (int c = 0; c < validIndices.size(); c++) {
                int idx = validIndices.get(c);
                String val = idx < row.size() ? row.get(idx).trim() : "";
                if (!val.isEmpty()) hasAny = true;
                map.put(titles[c], val);
            }
            if (hasAny) {
                content.add(map);
                sourceRowNumbers.add(rowNums.get(r));
            }
        }
        if (content.isEmpty()) {
            throw new DataLoadFailed(R.string.error_empty_content);
        }
    }

    private List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        int len = line.length();
        for (int i = 0; i < len; i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    fields.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(ch);
                }
            }
        }
        fields.add(cur.toString());
        return fields;
    }

    private boolean isRowEmpty(List<String> fields) {
        for (String f : fields) {
            if (f != null && !f.trim().isEmpty()) return false;
        }
        return true;
    }

    @Override
    public String[] getTitles() {
        return titles;
    }

    @Override
    public ArrayList<HashMap<String, String>> getContent() {
        return content;
    }

    @Override
    public List<Integer> getSourceRowNumbers() {
        return sourceRowNumbers;
    }
}
