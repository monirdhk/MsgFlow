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
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.util.PhoneNumberUtils;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ContactDaoTest {
    private AppDatabase db;
    private ContactDao contactDao;

    @Before
    public void setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        contactDao = db.contactDao();
    }

    @After
    public void teardown() {
        db.close();
    }

    private ContactEntity makeContact(String name, String phone, String dept, String empId) {
        ContactEntity c = new ContactEntity();
        c.name = name;
        c.phoneNumber = PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(phone);
        c.normalizedPhone = PhoneNumberUtils.normalizeForComparison(phone);
        c.department = dept;
        c.employeeId = empId;
        c.createdAt = System.currentTimeMillis();
        c.updatedAt = c.createdAt;
        return c;
    }

    @Test
    public void crud_andLeadingZeroPreservation() {
        long id = contactDao.insert(makeContact("Rahim", "01312345678", "Finance", "1001"));
        assertTrue(id > 0);

        ContactEntity loaded = contactDao.getById(id);
        assertNotNull(loaded);
        assertEquals("01312345678", loaded.phoneNumber);
        assertEquals("Finance", loaded.department);
        assertEquals("1001", loaded.employeeId);

        loaded.department = "Accounts";
        contactDao.update(loaded);
        assertEquals("Accounts", contactDao.getById(id).department);

        assertEquals(1, contactDao.delete(loaded));
        assertNull(contactDao.getById(id));
    }

    @Test
    public void duplicateDetection_matchesNormalizedBdFormats() {
        long id1 = contactDao.insert(makeContact("Rahim", "01712345678", "HR", "101"));
        List<ContactEntity> found = contactDao.findByNormalizedPhone(
                PhoneNumberUtils.normalizeForComparison("+8801712345678"));
        assertEquals(1, found.size());
        assertEquals(id1, found.get(0).contactId);

        assertNull(contactDao.findDuplicateExcluding("01712345678", id1));
    }

    @Test
    public void searchAndBulkDelete() {
        long a = contactDao.insert(makeContact("Karim", "01411111111", "HR", "1002"));
        long b = contactDao.insert(makeContact("Rahim", "01322222222", "Finance", "1001"));
        contactDao.insert(makeContact("রহিম উদ্দিন", "01833333333", "IT", "1003"));

        assertEquals(1, contactDao.searchSync("Finance").size());
        assertEquals(1, contactDao.searchSync("রহিম").size());
        assertEquals(3, contactDao.getTotalCount());

        contactDao.deleteByIds(Arrays.asList(a, b));
        assertEquals(1, contactDao.getTotalCount());
    }
}
