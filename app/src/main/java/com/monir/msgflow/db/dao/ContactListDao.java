/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import java.util.ArrayList;
import java.util.List;

import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.db.entity.ContactListMemberEntity;
import com.monir.msgflow.db.model.ContactListWithCount;

@Dao
public abstract class ContactListDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract long insertList(ContactListEntity list);

    @Update
    public abstract int updateList(ContactListEntity list);

    @Delete
    public abstract int deleteList(ContactListEntity list);

    @Query("DELETE FROM contact_lists WHERE listId = :listId")
    public abstract int deleteListById(long listId);

    @Query("SELECT * FROM contact_lists WHERE listId = :listId LIMIT 1")
    public abstract ContactListEntity getListById(long listId);

    @Query("SELECT * FROM contact_lists WHERE listId = :listId LIMIT 1")
    public abstract LiveData<ContactListEntity> observeListById(long listId);

    @Query("SELECT * FROM contact_lists ORDER BY LOWER(listName) ASC")
    public abstract List<ContactListEntity> getAllListsSync();

    @Query("SELECT cl.listId, cl.listName, cl.description, cl.createdAt, cl.updatedAt, " +
            "COUNT(clm.contactId) AS memberCount " +
            "FROM contact_lists cl " +
            "LEFT JOIN contact_list_members clm ON cl.listId = clm.listId " +
            "WHERE (:query = '' OR cl.listName LIKE '%' || :query || '%' OR COALESCE(cl.description, '') LIKE '%' || :query || '%') " +
            "GROUP BY cl.listId " +
            "ORDER BY LOWER(cl.listName) ASC")
    public abstract LiveData<List<ContactListWithCount>> observeListsWithCount(String query);

    @Query("SELECT cl.listId, cl.listName, cl.description, cl.createdAt, cl.updatedAt, " +
            "COUNT(clm.contactId) AS memberCount " +
            "FROM contact_lists cl " +
            "LEFT JOIN contact_list_members clm ON cl.listId = clm.listId " +
            "GROUP BY cl.listId " +
            "ORDER BY cl.updatedAt DESC LIMIT 1")
    public abstract LiveData<ContactListWithCount> observeLatestList();

    @Query("SELECT COUNT(*) FROM contact_lists")
    public abstract LiveData<Integer> observeTotalListCount();

    @Query("SELECT COUNT(*) FROM contact_lists")
    public abstract int getTotalListCount();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract long insertMember(ContactListMemberEntity member);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract List<Long> insertMembers(List<ContactListMemberEntity> members);

    @Query("DELETE FROM contact_list_members WHERE listId = :listId AND contactId = :contactId")
    public abstract int removeMember(long listId, long contactId);

    @Query("DELETE FROM contact_list_members WHERE listId = :listId AND contactId IN (:contactIds)")
    public abstract int removeMembers(long listId, List<Long> contactIds);

    @Query("SELECT c.* FROM contacts c " +
            "INNER JOIN contact_list_members clm ON c.contactId = clm.contactId " +
            "WHERE clm.listId = :listId " +
            "AND (:query = '' OR c.name LIKE '%' || :query || '%' OR c.phoneNumber LIKE '%' || :query || '%' " +
            "OR COALESCE(c.employeeId, '') LIKE '%' || :query || '%' OR COALESCE(c.department, '') LIKE '%' || :query || '%') " +
            "ORDER BY LOWER(c.name) ASC, c.contactId ASC")
    public abstract LiveData<List<ContactEntity>> observeMembers(long listId, String query);

    @Query("SELECT c.* FROM contacts c " +
            "INNER JOIN contact_list_members clm ON c.contactId = clm.contactId " +
            "WHERE clm.listId = :listId " +
            "ORDER BY LOWER(c.name) ASC, c.contactId ASC")
    public abstract List<ContactEntity> getMembersSync(long listId);

    @Query("SELECT cl.* FROM contact_lists cl " +
            "INNER JOIN contact_list_members clm ON cl.listId = clm.listId " +
            "WHERE clm.contactId = :contactId " +
            "ORDER BY LOWER(cl.listName) ASC")
    public abstract LiveData<List<ContactListEntity>> observeListsForContact(long contactId);

    @Query("SELECT cl.* FROM contact_lists cl " +
            "INNER JOIN contact_list_members clm ON cl.listId = clm.listId " +
            "WHERE clm.contactId = :contactId " +
            "ORDER BY LOWER(cl.listName) ASC")
    public abstract List<ContactListEntity> getListsForContactSync(long contactId);

    @Query("SELECT DISTINCT contactId FROM contact_list_members WHERE listId IN (:listIds)")
    public abstract List<Long> getDistinctMemberIds(List<Long> listIds);

    @Query("SELECT COUNT(*) FROM contact_list_members WHERE listId = :listId")
    public abstract int getMemberCount(long listId);

    /**
     * Merges multiple lists into a new list (or existing target list) without duplicates.
     * Contacts themselves are always preserved even when deleteSourceLists is true.
     */
    @Transaction
    public long mergeLists(List<Long> sourceListIds, long existingTargetId, String newListName,
                           String description, boolean deleteSourceLists, long now) {
        long targetId = existingTargetId;
        if (targetId <= 0) {
            ContactListEntity target = new ContactListEntity();
            target.listName = newListName;
            target.description = description;
            target.createdAt = now;
            target.updatedAt = now;
            targetId = insertList(target);
        } else {
            ContactListEntity existing = getListById(targetId);
            if (existing != null) {
                existing.updatedAt = now;
                updateList(existing);
            }
        }

        List<Long> memberIds = getDistinctMemberIds(sourceListIds);
        if (!memberIds.isEmpty()) {
            List<ContactListMemberEntity> rows = new ArrayList<>(memberIds.size());
            for (Long contactId : memberIds) {
                rows.add(new ContactListMemberEntity(targetId, contactId, now));
            }
            insertMembers(rows);
        }

        if (deleteSourceLists) {
            for (Long srcId : sourceListIds) {
                if (srcId != targetId) {
                    deleteListById(srcId);
                }
            }
        }
        return targetId;
    }
}
