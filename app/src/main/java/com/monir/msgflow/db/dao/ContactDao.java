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
import androidx.room.Update;

import java.util.List;

import com.monir.msgflow.db.entity.ContactEntity;

@Dao
public interface ContactDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(ContactEntity contact);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    List<Long> insertAll(List<ContactEntity> contacts);

    @Update
    int update(ContactEntity contact);

    @Delete
    int delete(ContactEntity contact);

    @Query("DELETE FROM contacts WHERE contactId IN (:contactIds)")
    int deleteByIds(List<Long> contactIds);

    @Query("SELECT * FROM contacts WHERE contactId = :contactId LIMIT 1")
    ContactEntity getById(long contactId);

    @Query("SELECT * FROM contacts WHERE contactId = :contactId LIMIT 1")
    LiveData<ContactEntity> observeById(long contactId);

    @Query("SELECT * FROM contacts WHERE normalizedPhone = :normalizedPhone ORDER BY contactId ASC")
    List<ContactEntity> findByNormalizedPhone(String normalizedPhone);

    @Query("SELECT * FROM contacts WHERE normalizedPhone = :normalizedPhone AND contactId != :excludeId LIMIT 1")
    ContactEntity findDuplicateExcluding(String normalizedPhone, long excludeId);

    @Query("SELECT * FROM contacts ORDER BY LOWER(name) ASC, contactId ASC")
    List<ContactEntity> getAllSortedByName();

    @Query("SELECT * FROM contacts WHERE contactId IN (:contactIds) ORDER BY LOWER(name) ASC")
    List<ContactEntity> getByIds(List<Long> contactIds);

    @Query("SELECT * FROM contacts " +
            "WHERE (:query = '' OR name LIKE '%' || :query || '%' OR phoneNumber LIKE '%' || :query || '%' " +
            "OR COALESCE(employeeId, '') LIKE '%' || :query || '%' OR COALESCE(department, '') LIKE '%' || :query || '%' " +
            "OR COALESCE(organization, '') LIKE '%' || :query || '%' OR COALESCE(designation, '') LIKE '%' || :query || '%') " +
            "ORDER BY " +
            "CASE WHEN :sortMode = 0 THEN LOWER(name) END ASC, " +
            "CASE WHEN :sortMode = 1 THEN LOWER(name) END DESC, " +
            "CASE WHEN :sortMode = 2 THEN updatedAt END DESC, " +
            "contactId ASC")
    LiveData<List<ContactEntity>> searchAndSort(String query, int sortMode);

    @Query("SELECT * FROM contacts " +
            "WHERE (:query = '' OR name LIKE '%' || :query || '%' OR phoneNumber LIKE '%' || :query || '%' " +
            "OR COALESCE(employeeId, '') LIKE '%' || :query || '%' OR COALESCE(department, '') LIKE '%' || :query || '%') " +
            "ORDER BY LOWER(name) ASC")
    List<ContactEntity> searchSync(String query);

    @Query("SELECT COUNT(*) FROM contacts")
    LiveData<Integer> observeTotalCount();

    @Query("SELECT COUNT(*) FROM contacts")
    int getTotalCount();
}
