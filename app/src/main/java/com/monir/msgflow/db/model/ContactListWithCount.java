/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.model;

public class ContactListWithCount {
    public long listId;
    public String listName;
    public String description;
    public long createdAt;
    public long updatedAt;
    public int memberCount;
}
