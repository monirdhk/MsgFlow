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

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.exception.DataLoadFailed;

/**
 * Validates file size and dispatches spreadsheet parsing to the matching format reader.
 */
public class SpreadsheetReader {
    private SpreadsheetParser activeParser;

    public void read(String filePath) throws DataLoadFailed {
        if (filePath == null || filePath.trim().isEmpty()) {
            throw new DataLoadFailed(R.string.error_unsupported_format);
        }
        File file = new File(filePath);
        if (!file.exists() || !file.isFile()) {
            throw new DataLoadFailed(R.string.error_unsupported_format);
        }
        if (file.length() > Settings.EXCEL_FILE_SIZE_MAX) {
            throw new DataLoadFailed(R.string.file_too_large);
        }

        String ext = extractExtension(file.getName());
        SpreadsheetParser parser = createParserFor(ext);
        if (parser == null) {
            throw new DataLoadFailed(R.string.error_unsupported_format);
        }
        parser.parse(filePath);
        activeParser = parser;
    }

    private SpreadsheetParser createParserFor(String ext) {
        SpreadsheetParser[] candidates = {
                new PoiSpreadsheetParser(),
                new OdsSpreadsheetParser(),
                new CsvSpreadsheetParser()
        };
        for (SpreadsheetParser candidate : candidates) {
            if (candidate.supports(ext)) {
                return candidate;
            }
        }
        return null;
    }

    private String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot).toLowerCase(Locale.ROOT);
    }

    public String[] getTitles() {
        return activeParser != null ? activeParser.getTitles() : new String[0];
    }

    public ArrayList<HashMap<String, String>> readContent() {
        return activeParser != null ? activeParser.getContent() : new ArrayList<>();
    }

    public List<Integer> getSourceRowNumbers() {
        return activeParser != null ? activeParser.getSourceRowNumbers() : new ArrayList<>();
    }
}
