/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.monir.msgflow.db.dao.CampaignDao;
import com.monir.msgflow.db.dao.ContactDao;
import com.monir.msgflow.db.dao.ContactListDao;
import com.monir.msgflow.db.dao.SmsHistoryDao;
import com.monir.msgflow.db.dao.SmsQueueDao;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.db.entity.ContactListMemberEntity;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;

@Database(
        entities = {
                ContactEntity.class,
                ContactListEntity.class,
                ContactListMemberEntity.class,
                CampaignEntity.class,
                SmsQueueEntity.class,
                SmsHistoryEntity.class
        },
        version = 1,
        exportSchema = true
)
public abstract class AppDatabase extends RoomDatabase {
    public static final String DB_NAME = "msgflow.db";

    private static volatile AppDatabase instance;

    public abstract ContactDao contactDao();
    public abstract ContactListDao contactListDao();
    public abstract CampaignDao campaignDao();
    public abstract SmsQueueDao smsQueueDao();
    public abstract SmsHistoryDao smsHistoryDao();

    public static AppDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    DB_NAME
                            )
                            .addMigrations(DatabaseMigrations.ALL_MIGRATIONS)
                            .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                            .build();
                }
            }
        }
        return instance;
    }

    /**
     * Closes and clears the singleton so a restored database file can be safely reopened.
     */
    public static synchronized void resetInstance() {
        if (instance != null) {
            instance.close();
            instance = null;
        }
    }
}
