/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.entity;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

@Entity(
        tableName = "contact_list_members",
        primaryKeys = {"listId", "contactId"},
        foreignKeys = {
                @ForeignKey(
                        entity = ContactListEntity.class,
                        parentColumns = "listId",
                        childColumns = "listId",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = ContactEntity.class,
                        parentColumns = "contactId",
                        childColumns = "contactId",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {@Index("listId"), @Index("contactId")}
)
public class ContactListMemberEntity {
    public long listId;
    public long contactId;
    public long addedAt;

    public ContactListMemberEntity(long listId, long contactId, long addedAt) {
        this.listId = listId;
        this.contactId = contactId;
        this.addedAt = addedAt;
    }
}
