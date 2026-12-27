/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import com.monir.msgflow.db.dao.ContactDao;
import com.monir.msgflow.db.dao.ContactListDao;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.db.entity.ContactListMemberEntity;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ContactListDaoTest {
    private AppDatabase db;
    private ContactDao contactDao;
    private ContactListDao listDao;

    @Before
    public void setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        contactDao = db.contactDao();
        listDao = db.contactListDao();
    }

    @After
    public void teardown() {
        db.close();
    }

    private long addContact(String name, String phone) {
        ContactEntity c = new ContactEntity();
        c.name = name;
        c.phoneNumber = phone;
        c.normalizedPhone = phone;
        c.createdAt = System.currentTimeMillis();
        c.updatedAt = c.createdAt;
        return contactDao.insert(c);
    }

    private long addList(String name) {
        ContactListEntity l = new ContactListEntity();
        l.listName = name;
        l.createdAt = System.currentTimeMillis();
        l.updatedAt = l.createdAt;
        return listDao.insertList(l);
    }

    @Test
    public void multiListMembership_andDuplicatePrevention() {
        long c1 = addContact("Rahim", "01711111111");
        long c2 = addContact("Karim", "01822222222");
        long staff = addList("Office Staff");
        long mgmt = addList("Management");

        long now = System.currentTimeMillis();
        listDao.insertMember(new ContactListMemberEntity(staff, c1, now));
        listDao.insertMember(new ContactListMemberEntity(staff, c1, now)); // duplicate ignored
        listDao.insertMember(new ContactListMemberEntity(staff, c2, now));
        listDao.insertMember(new ContactListMemberEntity(mgmt, c1, now));

        assertEquals(2, listDao.getMemberCount(staff));
        assertEquals(1, listDao.getMemberCount(mgmt));
        assertEquals(2, listDao.getListsForContactSync(c1).size());
    }

    @Test
    public void deleteList_preservesContacts() {
        long c1 = addContact("Alice", "01911111111");
        long listId = addList("Project Team");
        listDao.insertMember(new ContactListMemberEntity(listId, c1, System.currentTimeMillis()));

        listDao.deleteListById(listId);

        assertEquals(0, listDao.getTotalListCount());
        assertNotNull(contactDao.getById(c1)); // Contact preserved!
    }

    @Test
    public void mergeLists_deduplicatesAndOptionallyDeletesSources() {
        long c1 = addContact("Rahim", "01311111111");
        long c2 = addContact("Karim", "01422222222");
        long c3 = addContact("Salma", "01533333333");
        long l1 = addList("List A");
        long l2 = addList("List B");
        long now = System.currentTimeMillis();

        listDao.insertMember(new ContactListMemberEntity(l1, c1, now));
        listDao.insertMember(new ContactListMemberEntity(l1, c2, now));
        listDao.insertMember(new ContactListMemberEntity(l2, c2, now)); // overlap
        listDao.insertMember(new ContactListMemberEntity(l2, c3, now));

        long merged = listDao.mergeLists(Arrays.asList(l1, l2), 0L, "Combined", "All", true, now);
        List<ContactEntity> members = listDao.getMembersSync(merged);

        assertEquals(3, members.size());
        assertEquals("Karim", members.get(0).name); // sorted alphabetically
        assertEquals("Rahim", members.get(1).name);
        assertEquals("Salma", members.get(2).name);
        assertEquals(1, listDao.getTotalListCount()); // source lists deleted
        assertEquals(3, contactDao.getTotalCount()); // contacts preserved
    }
}
