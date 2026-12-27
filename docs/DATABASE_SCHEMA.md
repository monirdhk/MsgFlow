# Database Schema & Persistence — MsgFlow

- **Engine:** AndroidX Room (`2.6.1`) over SQLite (`WRITE_AHEAD_LOGGING`)
- **Database Name:** `msgflow.db` (stored in app-private `databases/` directory, **never** in cache)
- **Schema Version:** `1`
- **Exported Schema JSON:** [`app/schemas/com.monir.msgflow.db.AppDatabase/1.json`](../app/schemas/com.monir.msgflow.db.AppDatabase/1.json)
- **Migration Registry:** [`DatabaseMigrations.java`](../app/src/main/java/com/monir/msgflow/db/DatabaseMigrations.java) (explicit `Migration[]`; no destructive migrations)

---

## Entities & Relationships

### 1. `contacts` (`ContactEntity`)
- **Primary Key:** `contactId` (auto-generated `long`)
- **Required Columns:** `name` (`TEXT`), `phoneNumber` (`TEXT`, preserves leading zeros such as `013XXXXXXXX`), `normalizedPhone` (`TEXT`, indexed for duplicate detection)
- **Optional Columns:** `email`, `employeeId`, `designation`, `department`, `organization`, `notes`
- **Timestamps:** `createdAt`, `updatedAt` (`long` epoch ms)
- **Indexes:** `normalizedPhone`, `name`, `phoneNumber`

### 2. `contact_lists` (`ContactListEntity`)
- **Primary Key:** `listId` (auto-generated `long`)
- **Columns:** `listName`, `description`, `createdAt`, `updatedAt`

### 3. `contact_list_members` (`ContactListMemberEntity`)
- **Composite Primary Key:** `(listId, contactId)` — prevents duplicate membership
- **Foreign Keys:**
  - `listId -> contact_lists.listId` (`ON DELETE CASCADE`) — deleting a list removes memberships **only**, preserving all contacts
  - `contactId -> contacts.contactId` (`ON DELETE CASCADE`)
- **Columns:** `addedAt`

### 4. `campaigns` (`CampaignEntity`)
- **Primary Key:** `campaignId` (auto-generated `long`)
- **Columns:** `campaignName`, `messageMode` (`SAME` / `INDIVIDUAL`), `sourceType` (`ALL_CONTACTS` / `CONTACT_LIST` / `SELECTED_CONTACTS` / `EXCEL_IMPORT`), `sourceLabel`, `templateText`, `recipientCount`, `selectedSimSubscriptionId`, `selectedSimDisplayName`, `campaignStatus` (`DRAFT` / `READY` / `RUNNING` / `PAUSED` / `COMPLETED` / `FAILED` / `CANCELLED`), `delayMs`, `randomizeDelay`, `pauseReason`, `createdAt`, `startedAt`, `completedAt`, `updatedAt`
- **Indexes:** `campaignStatus`, `createdAt`

### 5. `sms_queue` (`SmsQueueEntity`)
- **Primary Key:** `smsId` (auto-generated `long`)
- **Foreign Keys:**
  - `campaignId -> campaigns.campaignId` (`ON DELETE CASCADE`)
  - `contactId -> contacts.contactId` (`ON DELETE SET NULL`)
- **Columns:** `recipientName`, `phoneNumber`, `messageBody`, `status` (`PENDING` / `SENDING` / `SENT` / `FAILED` / `UNKNOWN`), `deliveryStatus` (`NONE` / `DELIVERED` / `DELIVERY_FAILED`), `segmentCount`, `attemptCount`, `sentAt`, `deliveredAt`, `createdAt`, `updatedAt`, `errorCode`, `errorMessage`
- **Indexes:** `(campaignId, status, smsId)`, `contactId`
- **Queue Safety Queries:**
  - `markSending(smsId, now)` only updates rows where `status = 'PENDING'`
  - `resetSelectedFailedToPending(campaignId, smsIds, now)` only updates rows where `status = 'FAILED'` — `SENT` and `UNKNOWN` rows can never be reset automatically

### 6. `sms_history` (`SmsHistoryEntity`)
- **Primary Key:** `historyId` (auto-generated `long`)
- **Columns:** `campaignId`, `smsId`, `campaignName`, `contactId`, `recipientName`, `phoneNumber`, `messageBody`, `status`, `deliveryStatus`, `attemptNumber`, `simSubscriptionId`, `sentAt`, `createdAt`, `errorCode`, `errorMessage`
- **Indexes:** `campaignId`, `status`, `phoneNumber`, `createdAt`
- **Note:** Preserved even if a campaign is cancelled. Live `PENDING`/`SENDING` queue rows are surfaced via `UNION ALL` in `SmsHistoryDao` so SMS History supports all 5 filters (`All`, `Sent`, `Failed`, `Pending`, `Unknown`) without duplicating pending rows.

---

## Backup & Restore Strategy

Implemented in [`DatabaseBackupManager.java`](../app/src/main/java/com/monir/msgflow/db/DatabaseBackupManager.java) via Android Storage Access Framework (SAF):

1. **Backup (`backupToUri`):** Runs `PRAGMA wal_checkpoint(TRUNCATE)` so all WAL data is flushed into `msgflow.db`, then streams the database file to the user-selected SAF URI.
2. **Restore (`restoreFromUri`):** Refuses restore while `CampaignSendingService.isRunning()`. Copies URI to a temporary file, verifies SQLite magic header (`SQLite format 3\0`) and checks all 6 required tables exist in `sqlite_master`, closes `AppDatabase`, deletes stale `-wal`/`-shm` files, atomically replaces `msgflow.db`, deletes the temp file, and reopens Room to verify readability.
