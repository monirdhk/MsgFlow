## MsgFlow Quick Guide

**Tagline:** Import. Organize. Send.

### 1. Manage Contacts & Custom Lists
- Open **Contacts** to add, edit, search, sort, or delete contacts.
- All phone numbers are stored as text strings so leading zeros (e.g., `013XXXXXXXX`, `017XXXXXXXX`) are preserved.
- Use **Lists** to group contacts into custom lists (Office Staff, Management, Regional Offices, etc.). One contact can belong to multiple lists, and deleting a list preserves the contacts inside it.
- Use **Merge Lists** to combine two or more lists without duplicates.

### 2. Import & Export Spreadsheets
Supported formats: **.xls, .xlsx, .ods, .csv** (up to 5,000 rows per import).
- **Contact Import**: Map `Name`, `Mobile`, `Employee ID`, `Designation`, `Department`, `Organization`, `Email`, and `Notes`. Preview duplicates and invalid numbers before importing.
- **Campaign Import**: Map `Mobile` and `Message` (plus optional metadata) to send individual personalized messages per recipient. Edit any row inline before creating a campaign draft.
- Phone numbers exported to `.xlsx` are explicitly stored as text to prevent scientific notation and preserve leading zeros.

### 3. Create & Send Campaigns
- Sources: **All Contacts**, **Contact List**, **Selected Contacts**, or **Excel Import**.
- **Same Message Mode**: Write one message with validated template variables such as `{name}`, `{department}`, `{designation}`, or `${name}`.
- **Individual Message Mode**: Send a unique message to each recipient (ideal for Bangla/Unicode notifications imported from Excel).
- Always review **Campaign Preview** before starting. MsgFlow **never** auto-sends immediately after importing a spreadsheet.

### 4. Single-SIM Sequential Queue
- Each campaign locks to **one selected SIM**. If that SIM becomes unavailable, sending pauses automatically—MsgFlow never silently switches SIMs.
- Messages are sent **one at a time**, waiting for Android's `SMS_SENT` callback before moving to the next recipient, separated by your configured delay.
- **Pause / Resume / Cancel / Retry Failed** controls keep full queue integrity and history.