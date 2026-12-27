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

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.NumberToTextConverter;

import java.io.FileInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import com.monir.msgflow.R;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.exception.DataLoadFailed;

/**
 * Apache POI parser for legacy .xls and modern .xlsx spreadsheets.
 * Uses NumberToTextConverter to avoid scientific notation on phone numbers.
 */
class PoiSpreadsheetParser implements SpreadsheetParser {
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private String[] titles;
    private ArrayList<HashMap<String, String>> rows;
    private List<Integer> rowNumbers;

    @Override
    public boolean supports(String extension) {
        return ".xls".equals(extension) || ".xlsx".equals(extension);
    }

    @Override
    public void parse(String filePath) throws DataLoadFailed {
        rows = new ArrayList<>();
        rowNumbers = new ArrayList<>();
        DataFormatter formatter = new DataFormatter(Locale.US);

        try (FileInputStream fis = new FileInputStream(filePath);
             Workbook workbook = WorkbookFactory.create(fis)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new DataLoadFailed(R.string.error_no_header);
            }
            Sheet sheet = workbook.getSheetAt(0);
            int firstRowIdx = sheet.getFirstRowNum();
            int lastRowIdx = sheet.getLastRowNum();
            Row headerRow = sheet.getRow(firstRowIdx);
            if (headerRow == null || headerRow.getLastCellNum() <= 0) {
                throw new DataLoadFailed(R.string.error_no_header);
            }

            int colCount = headerRow.getLastCellNum();
            List<String> headerList = new ArrayList<>(colCount);
            boolean hasAnyHeader = false;
            for (int c = 0; c < colCount; c++) {
                String value = readCellAsText(headerRow.getCell(c), formatter).trim();
                if (!value.isEmpty()) hasAnyHeader = true;
                headerList.add(value.isEmpty() ? ("Column " + (c + 1)) : value);
            }
            if (!hasAnyHeader) {
                throw new DataLoadFailed(R.string.error_no_header);
            }
            titles = headerList.toArray(new String[0]);

            for (int r = firstRowIdx + 1; r <= lastRowIdx; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                HashMap<String, String> map = new HashMap<>(titles.length);
                boolean nonEmpty = false;
                for (int c = 0; c < titles.length; c++) {
                    String val = readCellAsText(row.getCell(c), formatter).trim();
                    if (!val.isEmpty()) nonEmpty = true;
                    map.put(titles[c], val);
                }
                if (!nonEmpty) continue;
                if (rows.size() >= Settings.EXCEL_ROW_COUNT_MAX) {
                    throw new DataLoadFailed(R.string.file_too_much_row);
                }
                rows.add(map);
                rowNumbers.add(r + 1);
            }
            if (rows.isEmpty()) {
                throw new DataLoadFailed(R.string.error_empty_content);
            }
        } catch (DataLoadFailed e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new DataLoadFailed(e);
        }
    }

    private String readCellAsText(Cell cell, DataFormatter formatter) {
        if (cell == null) return "";
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }
        return switch (type) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    yield DATE_FMT.format(cell.getDateCellValue());
                }
                yield NumberToTextConverter.toText(cell.getNumericCellValue());
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case BLANK, ERROR -> "";
            default -> formatter.formatCellValue(cell);
        };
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
