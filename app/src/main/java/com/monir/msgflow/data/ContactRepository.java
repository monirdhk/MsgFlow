/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import android.content.Context;

import androidx.lifecycle.LiveData;

import java.util.ArrayList;
import java.util.List;

import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.dao.ContactDao;
import com.monir.msgflow.db.dao.ContactListDao;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.db.entity.ContactListMemberEntity;
import com.monir.msgflow.db.model.ContactListWithCount;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.PhoneNumberUtils;

/**
 * Thread-safe repository for Contacts and Custom Contact Lists.
 * Always keeps phone numbers stored as Strings with leading zeros preserved.
 */
public class ContactRepository {
    public static final int SORT_NAME_ASC = 0;
    public static final int SORT_NAME_DESC = 1;
    public static final int SORT_RECENT = 2;

    private final ContactDao contactDao;
    private final ContactListDao listDao;
    private final AppExecutors executors;

    public interface Callback<T> {
        void onResult(T result);
    }

    public ContactRepository(Context context) {
        AppDatabase db = AppDatabase.getInstance(context);
        this.contactDao = db.contactDao();
        this.listDao = db.contactListDao();
        this.executors = AppExecutors.getInstance();
    }

    public ContactRepository(ContactDao contactDao, ContactListDao listDao) {
        this.contactDao = contactDao;
        this.listDao = listDao;
        this.executors = AppExecutors.getInstance();
    }

    public LiveData<List<ContactEntity>> searchAndSortContacts(String query, int sortMode) {
        return contactDao.searchAndSort(query == null ? "" : query.trim(), sortMode);
    }

    public LiveData<ContactEntity> observeContact(long contactId) {
        return contactDao.observeById(contactId);
    }

    public LiveData<List<ContactListEntity>> observeListsForContact(long contactId) {
        return listDao.observeListsForContact(contactId);
    }

    public LiveData<List<ContactListWithCount>> observeListsWithCount(String query) {
        return listDao.observeListsWithCount(query == null ? "" : query.trim());
    }

    public LiveData<ContactListEntity> observeList(long listId) {
        return listDao.observeListById(listId);
    }

    public LiveData<List<ContactEntity>> observeListMembers(long listId, String query) {
        return listDao.observeMembers(listId, query == null ? "" : query.trim());
    }

    public void findDuplicate(String phoneNumber, long excludeContactId, Callback<ContactEntity> callback) {
        executors.diskIO().execute(() -> {
            String normalized = PhoneNumberUtils.normalizeForComparison(phoneNumber);
            ContactEntity dup = null;
            if (!normalized.isEmpty()) {
                if (excludeContactId > 0) {
                    dup = contactDao.findDuplicateExcluding(normalized, excludeContactId);
                } else {
                    List<ContactEntity> matches = contactDao.findByNormalizedPhone(normalized);
                    if (!matches.isEmpty()) dup = matches.get(0);
                }
            }
            ContactEntity finalDup = dup;
            executors.mainThread().execute(() -> callback.onResult(finalDup));
        });
    }

    public void saveContact(ContactEntity contact, Callback<Long> callback) {
        executors.diskIO().execute(() -> {
            long now = System.currentTimeMillis();
            contact.phoneNumber = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(contact.phoneNumber);
            contact.normalizedPhone = PhoneNumberUtils.normalizeForComparison(contact.phoneNumber);
            contact.updatedAt = now;
            long id;
            if (contact.contactId <= 0) {
                contact.createdAt = now;
                id = contactDao.insert(contact);
                contact.contactId = id;
            } else {
                contactDao.update(contact);
                id = contact.contactId;
            }
            long finalId = id;
            if (callback != null) {
                executors.mainThread().execute(() -> callback.onResult(finalId));
            }
        });
    }

    public void deleteContact(ContactEntity contact, Runnable onDone) {
        executors.diskIO().execute(() -> {
            contactDao.delete(contact);
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void deleteContactsByIds(List<Long> ids, Runnable onDone) {
        executors.diskIO().execute(() -> {
            if (ids != null && !ids.isEmpty()) contactDao.deleteByIds(ids);
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void getAllContactsSync(Callback<List<ContactEntity>> callback) {
        executors.diskIO().execute(() -> {
            List<ContactEntity> list = contactDao.getAllSortedByName();
            executors.mainThread().execute(() -> callback.onResult(list));
        });
    }

    public void getAllListsSync(Callback<List<ContactListEntity>> callback) {
        executors.diskIO().execute(() -> {
            List<ContactListEntity> lists = listDao.getAllListsSync();
            executors.mainThread().execute(() -> callback.onResult(lists));
        });
    }

    public void getListMembersSync(long listId, Callback<List<ContactEntity>> callback) {
        executors.diskIO().execute(() -> {
            List<ContactEntity> members = listDao.getMembersSync(listId);
            executors.mainThread().execute(() -> callback.onResult(members));
        });
    }

    public void createList(String name, String description, Callback<Long> callback) {
        executors.diskIO().execute(() -> {
            long now = System.currentTimeMillis();
            ContactListEntity entity = new ContactListEntity();
            entity.listName = name.trim();
            entity.description = emptyToNull(description);
            entity.createdAt = now;
            entity.updatedAt = now;
            long id = listDao.insertList(entity);
            if (callback != null) executors.mainThread().execute(() -> callback.onResult(id));
        });
    }

    public void updateList(long listId, String name, String description, Runnable onDone) {
        executors.diskIO().execute(() -> {
            ContactListEntity entity = listDao.getListById(listId);
            if (entity != null) {
                entity.listName = name.trim();
                entity.description = emptyToNull(description);
                entity.updatedAt = System.currentTimeMillis();
                listDao.updateList(entity);
            }
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void deleteList(long listId, Runnable onDone) {
        executors.diskIO().execute(() -> {
            listDao.deleteListById(listId);
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void addContactsToLists(List<Long> contactIds, List<Long> listIds, Runnable onDone) {
        executors.diskIO().execute(() -> {
            long now = System.currentTimeMillis();
            List<ContactListMemberEntity> members = new ArrayList<>();
            for (Long listId : listIds) {
                for (Long contactId : contactIds) {
                    members.add(new ContactListMemberEntity(listId, contactId, now));
                }
                ContactListEntity list = listDao.getListById(listId);
                if (list != null) {
                    list.updatedAt = now;
                    listDao.updateList(list);
                }
            }
            if (!members.isEmpty()) listDao.insertMembers(members);
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void removeContactFromList(long listId, long contactId, Runnable onDone) {
        executors.diskIO().execute(() -> {
            listDao.removeMember(listId, contactId);
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void removeContactsFromList(long listId, List<Long> contactIds, Runnable onDone) {
        executors.diskIO().execute(() -> {
            listDao.removeMembers(listId, contactIds);
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void mergeLists(List<Long> sourceListIds, long existingTargetId, String newListName,
                           String description, boolean deleteSourceLists, Callback<Long> callback) {
        executors.diskIO().execute(() -> {
            long targetId = listDao.mergeLists(sourceListIds, existingTargetId,
                    newListName != null ? newListName.trim() : "",
                    emptyToNull(description), deleteSourceLists, System.currentTimeMillis());
            if (callback != null) executors.mainThread().execute(() -> callback.onResult(targetId));
        });
    }

    private static String emptyToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
