/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.io.Serializable;

@Entity(
        tableName = "contacts",
        indices = {
                @Index(value = "normalizedPhone"),
                @Index(value = "name"),
                @Index(value = "phoneNumber")
        }
)
public class ContactEntity implements Serializable {
    @PrimaryKey(autoGenerate = true)
    public long contactId;

    @NonNull
    public String name = "";

    @NonNull
    public String phoneNumber = "";

    @NonNull
    public String normalizedPhone = "";

    public String email;
    public String employeeId;
    public String designation;
    public String department;
    public String organization;
    public String notes;
    public long createdAt;
    public long updatedAt;

    public ContactEntity() {
    }
}
