/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db;

import androidx.room.migration.Migration;

/**
 * Explicit Room migration registry. Never use destructive migrations for user data.
 * Version 1 is the initial MsgFlow schema; append MIGRATION_1_2, etc., when evolving entities.
 */
public final class DatabaseMigrations {
    private DatabaseMigrations() {
    }

    public static final Migration[] ALL_MIGRATIONS = new Migration[]{
            // Initial release uses schema version 1 (exported to app/schemas/.../1.json).
    };
}
