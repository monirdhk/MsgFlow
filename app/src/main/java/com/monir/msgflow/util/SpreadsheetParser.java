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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.monir.msgflow.exception.DataLoadFailed;

/**
 * Common parser contract for spreadsheet formats (.xls, .xlsx, .ods, .csv).
 */
public interface SpreadsheetParser {
    boolean supports(String extension);

    void parse(String filePath) throws DataLoadFailed;

    String[] getTitles();

    ArrayList<HashMap<String, String>> getContent();

    List<Integer> getSourceRowNumbers();
}
