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

package com.monir.msgflow.util;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.monir.msgflow.R;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.exception.DataLoadFailed;

/**
 * Streaming OpenDocument Spreadsheet (.ods) parser reading content.xml via Android XmlPullParser.
 * Handles UTF-8/Bangla text, repeated rows/cells, and keeps phone numbers as exact strings.
 */
class OdsSpreadsheetParser implements SpreadsheetParser {
    private static final String TABLE_NS = "urn:oasis:names:tc:opendocument:xmlns:table:1.0";
    private static final String TEXT_NS = "urn:oasis:names:tc:opendocument:xmlns:text:1.0";
    private static final int MAX_REPEAT_EXPANSION = 1024;

    private String[] titles;
    private ArrayList<HashMap<String, String>> rows;
    private List<Integer> rowNumbers;

    @Override
    public boolean supports(String extension) {
        return ".ods".equals(extension);
    }

    @Override
    public void parse(String filePath) throws DataLoadFailed {
        rows = new ArrayList<>();
        rowNumbers = new ArrayList<>();

        List<List<String>> rawRows = new ArrayList<>();
        List<Integer> rawNumbers = new ArrayList<>();

        try (ZipFile zip = new ZipFile(filePath)) {
            ZipEntry entry = zip.getEntry("content.xml");
            if (entry == null) {
                throw new DataLoadFailed(R.string.error_no_header);
            }
            try (InputStream is = zip.getInputStream(entry)) {
                XmlPullParser parser = Xml.newPullParser();
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
                parser.setInput(is, "UTF-8");
                readFirstTable(parser, rawRows, rawNumbers);
            }
        } catch (DataLoadFailed e) {
            throw e;
        } catch (IOException | XmlPullParserException e) {
            throw new DataLoadFailed(e);
        }

        if (rawRows.isEmpty()) {
            throw new DataLoadFailed(R.string.error_no_header);
        }

        List<String> header = rawRows.get(0);
        int colCount = header.size();
        while (colCount > 0 && header.get(colCount - 1).trim().isEmpty()) {
            colCount--;
        }
        if (colCount == 0) {
            throw new DataLoadFailed(R.string.error_no_header);
        }

        titles = new String[colCount];
        for (int i = 0; i < colCount; i++) {
            String h = header.get(i).trim();
            titles[i] = h.isEmpty() ? ("Column " + (i + 1)) : h;
        }

        for (int i = 1; i < rawRows.size(); i++) {
            List<String> dataRow = rawRows.get(i);
            HashMap<String, String> map = new HashMap<>(colCount);
            boolean nonEmpty = false;
            for (int c = 0; c < colCount; c++) {
                String val = c < dataRow.size() ? dataRow.get(c).trim() : "";
                if (!val.isEmpty()) nonEmpty = true;
                map.put(titles[c], val);
            }
            if (!nonEmpty) continue;
            if (rows.size() >= Settings.EXCEL_ROW_COUNT_MAX) {
                throw new DataLoadFailed(R.string.file_too_much_row);
            }
            rows.add(map);
            rowNumbers.add(rawNumbers.get(i));
        }

        if (rows.isEmpty()) {
            throw new DataLoadFailed(R.string.error_empty_content);
        }
    }

    private void readFirstTable(XmlPullParser parser,
                                List<List<String>> outRows,
                                List<Integer> outRowNumbers)
            throws IOException, XmlPullParserException, DataLoadFailed {
        boolean insideFirstTable = false;
        boolean finishedFirstTable = false;
        boolean insideRow = false;
        boolean insideCell = false;
        boolean insideParagraph = false;

        int rowRepeat = 1;
        int cellRepeat = 1;
        int sheetRowIndex = 0;
        List<String> currentRow = null;
        StringBuilder cellText = new StringBuilder();
        boolean hasParagraphInCell = false;

        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT && !finishedFirstTable) {
            String ns = parser.getNamespace();
            String name = parser.getName();

            if (event == XmlPullParser.START_TAG) {
                if (TABLE_NS.equals(ns) && "table".equals(name)) {
                    if (!insideFirstTable) {
                        insideFirstTable = true;
                    }
                } else if (insideFirstTable && TABLE_NS.equals(ns) && "table-row".equals(name)) {
                    insideRow = true;
                    rowRepeat = parsePositiveInt(parser.getAttributeValue(TABLE_NS, "number-rows-repeated"), 1);
                    currentRow = new ArrayList<>();
                } else if (insideRow && TABLE_NS.equals(ns)
                        && ("table-cell".equals(name) || "covered-table-cell".equals(name))) {
                    insideCell = true;
                    cellRepeat = parsePositiveInt(parser.getAttributeValue(TABLE_NS, "number-columns-repeated"), 1);
                    cellText.setLength(0);
                    hasParagraphInCell = false;
                } else if (insideCell && TEXT_NS.equals(ns) && "p".equals(name)) {
                    insideParagraph = true;
                    if (hasParagraphInCell) {
                        cellText.append('\n');
                    }
                    hasParagraphInCell = true;
                } else if (insideParagraph && TEXT_NS.equals(ns) && "s".equals(name)) {
                    int spaces = parsePositiveInt(parser.getAttributeValue(TEXT_NS, "c"), 1);
                    for (int s = 0; s < Math.min(spaces, 64); s++) {
                        cellText.append(' ');
                    }
                }
            } else if (event == XmlPullParser.TEXT && insideParagraph) {
                cellText.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                if (TEXT_NS.equals(ns) && "p".equals(name)) {
                    insideParagraph = false;
                } else if (TABLE_NS.equals(ns)
                        && ("table-cell".equals(name) || "covered-table-cell".equals(name))) {
                    String val = cellText.toString();
                    int limit = val.isEmpty() ? Math.min(cellRepeat, MAX_REPEAT_EXPANSION) : Math.min(cellRepeat, 128);
                    for (int c = 0; c < limit; c++) {
                        currentRow.add(val);
                    }
                    insideCell = false;
                } else if (TABLE_NS.equals(ns) && "table-row".equals(name)) {
                    boolean empty = isAllEmpty(currentRow);
                    if (!empty) {
                        int repeat = Math.min(rowRepeat, Settings.EXCEL_ROW_COUNT_MAX + 2);
                        for (int r = 0; r < repeat; r++) {
                            sheetRowIndex++;
                            outRows.add(new ArrayList<>(currentRow));
                            outRowNumbers.add(sheetRowIndex);
                            if (outRows.size() > Settings.EXCEL_ROW_COUNT_MAX + 1) {
                                throw new DataLoadFailed(R.string.file_too_much_row);
                            }
                        }
                    } else {
                        sheetRowIndex += Math.min(rowRepeat, 1_000_000);
                    }
                    insideRow = false;
                    currentRow = null;
                } else if (insideFirstTable && TABLE_NS.equals(ns) && "table".equals(name)) {
                    finishedFirstTable = true;
                }
            }
            event = parser.next();
        }
    }

    private boolean isAllEmpty(List<String> list) {
        if (list == null) return true;
        for (String s : list) {
            if (s != null && !s.trim().isEmpty()) return false;
        }
        return true;
    }

    private int parsePositiveInt(String raw, int fallback) {
        if (raw == null) return fallback;
        try {
            int val = Integer.parseInt(raw);
            return val > 0 ? val : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Override
    public String[] getTitles() {
        return titles;
    }

    @Override
    public ArrayList<HashMap<String, String>> getContent() {
        return rows;
    }

    @Override
    public List<Integer> getSourceRowNumbers() {
        return rowNumbers;
    }
}
