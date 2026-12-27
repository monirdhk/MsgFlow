/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "contact_lists",
        indices = {@Index(value = "listName")}
)
public class ContactListEntity {
    @PrimaryKey(autoGenerate = true)
    public long listId;

    @NonNull
    public String listName = "";

    public String description;
    public long createdAt;
    public long updatedAt;

    public ContactListEntity() {
    }
}
