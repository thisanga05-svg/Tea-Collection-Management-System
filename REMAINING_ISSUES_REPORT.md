# Tea Collection Management System — Remaining Errors & Fix Status Report

Audited against `ERRORS_AND_ISSUES_REPORT.md` and `CHANGES_v12.md`, then updated after fixing all remaining code-level issues in `TeaCollectionManagementSystem`.

> **Verification status:**
> - `mvn -B package` succeeds (36 main source files + 2 test files compiled cleanly for target 17) and builds the standalone shaded JAR `target/TeaCollectionManagementSystem-1.0-SNAPSHOT.jar`.
> - Runtime checks via `jshell` against the packaged JAR passed for `TeaCalc` (single- and multi-bag calculations), `CollectionRecord.bagWeight`, `PasswordUtil` (PBKDF2 hash/verify), and `Validator`.
> - **Not run end-to-end:** Live MySQL DAO operations and Swing UI interactions (`DBConnectionTest` reached local MySQL but failed with `Access denied for user 'tea_user'@'localhost'` because `database/tea_project.sql` has not been imported into the local MySQL server yet).

---

## 1. High-Impact Business Logic & Data-Integrity Errors — **FIXED**

### 1.1 Weather log updates silently altering `"Received"` collection records — **FIXED**
- **Files:** `src/main/java/com/tea/dao/WeatherLogDAO.java`, `src/main/java/com/tea/ui/WeatherLogFrame.java`
- **Fix:** `WeatherLogDAO.update(...)` now inspects the existing `moist_percent` first. When humidity/moisture % changes, it checks for any linked `collection_record` whose `payment` has status `'Received'`; if found, the update is rolled back and blocked with an explicit error message (`getLastError()`), which `WeatherLogFrame` displays. Non-moisture edits (e.g., temperature/date) skip unnecessary recalculation.

### 1.2 Dashboard tabs never refreshing (`Refreshable` unused) — **FIXED**
- **Files:** `src/main/java/com/tea/ui/MainFrame.java`, `src/main/java/com/tea/ui/BasePanel.java`
- **Fix:** `MainFrame.openDashboard(...)` now attaches a `ChangeListener` to `JTabbedPane` so switching tabs calls `Refreshable.refreshData()`. `MainFrame` also refreshes the currently selected `Refreshable` tab on `windowActivated` (ignoring `JDialog` popups to avoid modal dialog re-entry loops), so returning from child windows (`CollectionRecordFrame`, `BatchDetailsFrame`, etc.) updates `Manage Batches`, `Manage Suppliers`, `Manage Collectors`, and `Manage Admins`.

### 1.3 Missing Edit/Delete paths for key entities — **FIXED**
- **Factory Batches (`FactoryBatchDAO.java`, `BatchDetailsFrame.java`):** Added `getById(int)`, `update(FactoryBatch)` (keeping `total_weight` synced with the selected `tea_batch`), and `delete(int)`, plus `Factory batch ID`, `Update Factory Batch`, and `Delete Factory Batch` controls (with date-consistency validation and delete confirmation) in `BatchDetailsFrame`.
- **Collection Records (`CollectionRecordDAO.java`, `CollectionRecordFrame.java`):** Added `delete(String code)` (transactional, blocked if linked to a `'Received'` payment, recalculates `tea_batch` and `factory_batch` totals) and a `Delete Record` button with confirmation.
- **Payments (`PaymentDAO.java`, `PaymentFrame.java`):** Added `delete(String code)` (blocked if `'Received'` or referenced by any `collection_record`), editable `Date (yyyy-MM-dd)` (`payment_date` now persisted on both add and update), and `Delete Payment` button with confirmation.
- **Weather Logs (`WeatherLogDAO.java`, `WeatherLogFrame.java`):** Added `delete(String code)` (blocked if referenced by any `collection_record`) and `Delete Log` button with confirmation.
- **Admins & Collectors (`AdminDAO.java`, `CollectorDAO.java`, `AdminPanel.java`, `CollectorPanel.java`):** Added `update(..., newPassword)` (updating `name`, `contact_no`, `username` with uniqueness check, and optional password change), row-selection loading, `Update Selected`, and `Clear` buttons.

---

## 2. Error-Handling & UI State Bugs — **FIXED**

### 2.1 DB outage masking in panels and Supplier signup — **FIXED**
- **Files:** `BasePanel.java`, `AdminPanel.java`, `CollectorPanel.java`, `SupplierPanel.java`, `BatchPanel.java`, `MainFrame.java`
- **Fix:** Added `BasePanel.checkDbDown()` (with a `showingDbError` re-entry guard) and called it in `refreshData()` across all four panels when queries return empty. Updated `MainFrame` signup panels to show `"?"` instead of `"1"` when `getNextId()` fails due to DB error, and updated `createSupplierSignupPanel()` to report `"Cannot reach the database: ..."` instead of `"No collector exists yet..."` when `collectorDAO.getAll()` fails.

### 2.2 `SupplierPanel` silently assigning a wrong collector & ignoring username edits — **FIXED**
- **Files:** `SupplierPanel.java`, `SupplierDAO.java`
- **Fix:** Clicking a supplier with `collector_id <= 0` now clears `cmbCollector` (`setSelectedIndex(-1)`) instead of keeping the previous selection, forcing an explicit choice before saving. `SupplierDAO.update(...)` now validates and persists `username` edits (checking uniqueness with `supplier_id <> ?`), and `SupplierPanel` includes a `Clear` button.

### 2.3 `CollectionRecordFrame` focus & deleted-collector bugs — **FIXED**
- **Files:** `CollectionRecordFrame.java`, `CollectionRecordDAO.java`
- **Fix:**
  - Added `loadingChoices` and `keepPaymentUnselected` flags so `onActivated()` preserves `-1` (`cmbPayment`) after `loadByCode()` opens a record with `payment_id = NULL`.
  - Separated collector resolution (`resolveCollectorId`) from `calculate()`: updating an existing record that already has a valid `collector_id` works even if its supplier currently has no collector; updating an unlinked record (`collector_id = NULL`) attaches it to the supplier's newly assigned collector (or logged-in Collector) and its `tea_batch`.
  - Added DAO-level `'Received'` payment guard inside `CollectionRecordDAO.update(...)` and `delete(...)`, and recalculated both old and new batch totals if `collection_date` changes.

### 2.4 Blank `"Database error: "` on 0-row updates/deletes — **FIXED**
- **Files:** `AdminDAO.java`, `CollectorDAO.java`, `SupplierDAO.java`, `FactoryBatchDAO.java`, `PaymentDAO.java`, `WeatherLogDAO.java`, `CollectionRecordDAO.java`, and their UI callers
- **Fix:** Every DAO `add`, `update`, and `delete` method now sets `lastError` and `DBConnection.lastError` with a descriptive message whenever `executeUpdate() == 0` or a rule blocks the operation, and UI frames display `dao.getLastError()`.

---

## 3. Previously Carried-Over Domain Limitations — **FIXED**

1. **Editable multi-bag tare weight & `bag_weight` DB sync (`TeaCalc.java`, `CollectionRecord.java`, `CollectionRecordDAO.java`, `CollectionRecordFrame.java`):**
   - Added `bagWeight` field to `CollectionRecord`, read `bag_weight` in `CollectionRecordDAO.map(...)`, added `TeaCalc.leafWeight(gross, bagWeight)`, and exposed an editable `Bag weight (kg)` input (defaulting to `2.0`, validated `>= 0` and `< gross`) plus a `Bag` column in `View All`.
2. **Editable collection date & weather-date mismatch warning (`CollectionRecordFrame.java`, `CollectionRecordDAO.java`):**
   - Added editable `Collection date (yyyy-MM-dd)` (defaulting to today on clear/add, loaded and updatable on existing records with automatic batch re-linking). Selecting a `WeatherLog` whose `log_date` differs from `collection_date` prompts a confirmation warning before saving.
3. **Editable payment date (`PaymentFrame.java`, `PaymentDAO.java`):**
   - Added editable `Date (yyyy-MM-dd)` (defaulting to today on clear/add, loaded and updatable on existing records).

---

## 4. Remaining Machine / Environment Setup (Not Code Bugs)

- **MySQL import:** Import `database/tea_project.sql` as a MySQL admin (`mysql -u root -p < database/tea_project.sql`) so `tea_management`, `tea_user`, and sample rows exist before running the app.
- **Git & PATH:** `.git` is not initialized in this folder, and `git`, `java`, and `mvn` are not on the default Windows `PATH` (`java` and `mvn` are bundled under `C:\Program Files\Apache NetBeans\...`). Run the packaged app directly with NetBeans' JDK or `java -jar target/TeaCollectionManagementSystem-1.0-SNAPSHOT.jar`.
