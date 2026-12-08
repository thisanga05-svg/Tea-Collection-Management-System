# Tea Collection Management System — Architecture, Data Flow, Exception Audit & Fix Log

> **Build & Verification Status:**
> - `mvn -B clean test-compile package` succeeded (36 main source files + 2 test files compiled for Java 17 and packaged into the shaded JAR `target/TeaCollectionManagementSystem-1.0-SNAPSHOT.jar`).
> - Runtime checks via `jshell` against the packaged JAR passed for `TeaCalc` (`NaN`/`Infinity` guards), `PasswordUtil` (`null` guard, iteration bounds, PBKDF2 hash/verify), `CodeGenerator` (`null`/empty validation), `DBConnection.hasDuplicateError()` (`null`-safe check), and `null`/unknown-role guards across all 8 DAOs.
> - Headless launch check (`java -Djava.awt.headless=true -jar target/TeaCollectionManagementSystem-1.0-SNAPSHOT.jar`) exited cleanly (`exit code 0`) with a friendly message instead of throwing `HeadlessException`.
> - **Not run end-to-end:** Live MySQL CRUD and interactive Swing UI flows (`DBConnectionTest` reached local MySQL on `localhost:3306` and failed with `Access denied for user 'tea_user'@'localhost'` because `database/tea_project.sql` has not been imported into the local MySQL instance).

---

## 1. Project & Framework Identification

- **Project:** `TeaCollectionManagementSystem` (`com.tea:TeaCollectionManagementSystem:1.0-SNAPSHOT`), a desktop management system for tea leaf collection, moisture-adjusted pricing, supplier payouts, weather logging, and tea/factory batch tracking.
- **Language & Runtime:** Java 17 (`maven.compiler.source=17`, `maven.compiler.target=17`).
- **UI Framework:** Java Swing (`javax.swing.*`) and AWT (`java.awt.*`), using `CardLayout` (`MainFrame`), `JTabbedPane` (`BatchPanel`, `SupplierPanel`, `CollectorPanel`, `AdminPanel` extending `BasePanel`), and `GridBagLayout` / `BoxLayout` child windows (`CollectionRecordFrame`, `PaymentFrame`, `WeatherLogFrame`, `BatchDetailsFrame` extending `FormFrame`).
- **Build & Packaging:** Apache Maven (`pom.xml`) with `maven-shade-plugin:3.5.1` (bundles `mysql-connector-j:8.3.0` and `protobuf-java` into a single executable fat JAR with `Main-Class: com.tea.Main`) and `exec-maven-plugin:3.1.0`.
- **Database & Persistence:** MySQL 8 (`tea_management` schema in `database/tea_project.sql`, 8 relational tables) accessed via raw JDBC (`java.sql.*`, `DriverManager`) and the **DAO (Data Access Object)** pattern (`com.tea.dao.*`).
- **Security & Validation:** PBKDF2-HMAC-SHA256 salted password hashing (`PasswordUtil`, 65,536 iterations, automatic upgrade of legacy plain-text sample passwords on first login) and centralized input validation (`Validator`).

---

## 2. Data Flow, Inputs & Outputs

### Architecture Layers
1. **Presentation Layer (`com.tea.ui`):** Captures user actions and form inputs, parses/validates UI inputs (`FormFrame`, `Validator`), enforces role-based UI visibility (`Admin`, `Collector`, `Supplier`), and renders tables/monospaced reports.
2. **Domain / Business Logic (`com.tea.model`, `com.tea.util`):** Models (`Admin`, `Collector`, `Supplier`, `CollectionRecord`, `Payment`, `TeaBatch`, `FactoryBatch`, `WeatherLog` + `Person`) and stateless calculation/formatting helpers (`TeaCalc`, `Codes`, `CodeGenerator`, `PasswordUtil`, `Validator`).
3. **Data Access Layer (`com.tea.dao`, `com.tea.db`):** `DBConnection` loads `/com/tea/db/db.properties` and opens JDBC connections. Each DAO executes parameterized `PreparedStatement` queries, manages multi-table ACID transactions (`con.setAutoCommit(false)`), and records user-friendly errors in `lastError` / `DBConnection.lastError`.
4. **Database (`tea_management`):** Stores `admin`, `collector`, `supplier`, `weather_log`, `payment`, `tea_batch`, `factory_batch`, and `collection_record` with foreign keys and unique constraints.

### Inputs & Outputs by Workflow

| Workflow / Screen | Inputs | Processing / Rules | Outputs |
|---|---|---|---|
| **Startup & Config** (`Main`, `DBConnection`) | `db.properties` (`db.url`, `db.user`, `db.password`), OS display environment | Checks `GraphicsEnvironment.isHeadless()`, sets global uncaught exception handler, sets system Look & Feel, configures 10s JDBC login timeout | Opens `MainFrame` on Swing EDT (or exits cleanly in headless mode) |
| **Auth & Sign-Up** (`MainFrame`, `AdminDAO`, `CollectorDAO`, `SupplierDAO`) | Role (`collector`/`supplier`/`admin`), username, password; sign-up fields (`name`, `contact_no`, `location`, `account_details`, assigned `collector_id`) | `Validator.person` + length/regex checks; `PasswordUtil.verify` (upgrades legacy plain-text passwords to `pbkdf2$...`); Admin public sign-up restricted to `adminDAO.count() == 0` | Role-scoped dashboard tabs (`Windows`, `Manage Batches`, `Manage Suppliers`, `Manage Collectors`, `Manage Admins`) or error dialog |
| **User Management** (`AdminPanel`, `CollectorPanel`, `SupplierPanel`) | Form text fields, collector dropdown, selected table row | Validates uniqueness of `username`; `SupplierDAO.delete` recalculates affected `tea_batch` & `factory_batch` weights in one transaction; `AdminPanel` blocks self-delete and admins with payments | Refreshed `JTable`, persisted MySQL rows, confirmation/error dialogs |
| **Weather Logging** (`WeatherLogFrame`, `WeatherLogDAO`) | `weather_code` (`W###`), `log_date`, `temperature` (`-20..60`), `humidity` (`0..100`) | `TeaCalc.moistFromHumidity` (`0/2/4/6/8%`) and `conditionFromHumidity` (`Dry/Normal/Humid/Rainy`). On humidity update, recalculates linked `collection_record` rows and `tea_batch`/`factory_batch` totals in one transaction (blocked if any linked record's payment is `'Received'`) | Saved `weather_log`, recalculated downstream records/batches, formatted log list |
| **Payments** (`PaymentFrame`, `PaymentDAO`) | `payment_code` (`P###`), `payment_date`, `supplier`, `admin`, `status` (`Due`/`Received`) | Enforces valid supplier/admin selection, locks supplier on update, confirms `'Received' -> 'Due'` revert, blocks deleting `'Received'` or referenced payments | Saved `payment`, role-scoped payment summary with aggregated `SUM(amount_to_pay)` |
| **Tea Collection Records** (`CollectionRecordFrame`, `CollectionRecordDAO`) | `record_code` (`CR###`), `collection_date`, `supplier`, `gross_weight`, `bag_weight`, `price_per_kg`, `Due` `payment`, `weather_log` | Validates `0 <= bag_weight < gross_weight <= 10000`, `0 < price <= 100000`; computes `leaf = round2(gross - bag)`, `deduction = round2(leaf * moist% / 100)`, `net = round2(leaf - deduction)`, `amount = round2(net * price)`. Transactionally finds/creates `(collector_id, collection_date)` `tea_batch`, saves record, and recalculates `tea_batch` & `factory_batch` totals | Populated read-only calculation fields, saved `collection_record`, updated `tea_batch` (`B###`) & `factory_batch` (`F###`), monospaced table report |
| **Tea & Factory Batches** (`BatchPanel`, `BatchDetailsFrame`, `TeaBatchDAO`, `FactoryBatchDAO`) | `batch_date` / `dispatch_date`, `quality_grade`, `collector`, `factory_name`, `tea_batch`, `factory_batch_id` (`F###`) | Enforces `UNIQUE(collector_id, batch_date)` on tea batches, validates `dispatch_date >= tea_batch.batch_date`, copies & syncs `factory_batch.total_weight` from `tea_batch.total_weight`, blocks deleting tea batches with dependents | Saved/updated/deleted batch rows, role-scoped tea & factory batch reports |

---

## 3. Data Flow Diagram

```mermaid
flowchart TD
    Props["db.properties (URL, User, Password)"] --> DB["DBConnection (JDBC DriverManager)"]
    User["User (Admin / Collector / Supplier)"] --> Main["Main & MainFrame (Swing EDT)"]
    Main -->|"Login / Signup"| AuthDAO["AdminDAO / CollectorDAO / SupplierDAO"]
    AuthDAO <-->|"PasswordUtil (PBKDF2) & SQL"| DB
    Main -->|"Role Dashboard"| Panels["BasePanel Tabs (Admin / Collector / Supplier / Batch)"]
    Main -->|"Open Window"| Frames["FormFrame Windows"]

    subgraph FramesGroup["Management Windows & Business Rules"]
        Frames --> CR["CollectionRecordFrame"]
        Frames --> PAY["PaymentFrame"]
        Frames --> WTH["WeatherLogFrame"]
        Frames --> BAT["BatchDetailsFrame"]
        CR -->|"Gross, Bag, Price, Moist%"| Calc["TeaCalc (Leaf, Deduction, Net, Amount)"]
        WTH -->|"Humidity %"| Calc
    end

    Panels -->|"Validator Checks"| UserDAOs["Admin / Collector / Supplier / TeaBatch DAOs"]
    CR -->|"Record + Date + Collector"| CRDAO["CollectionRecordDAO (ACID Transaction)"]
    PAY -->|"Payment Status (Due / Received)"| PAYDAO["PaymentDAO"]
    WTH -->|"Weather Update -> Recalc Due Records"| WDAO["WeatherLogDAO (ACID Transaction)"]
    BAT -->|"Tea & Factory Batches"| BDAO["TeaBatchDAO & FactoryBatchDAO"]

    CRDAO -->|"1. findOrCreate(collector, date)"| BDAO
    CRDAO -->|"2. recalcTotal & syncTotals"| BDAO
    WDAO -->|"recalcTotal on moist% change"| BDAO
    UserDAOs -->|"Supplier delete -> recalcTotal"| BDAO

    UserDAOs <--> DB
    CRDAO <--> DB
    PAYDAO <--> DB
    WDAO <--> DB
    BDAO <--> DB

    DB <-->|"JDBC SQL"| MySQL[("MySQL 8: tea_management (8 Tables)")]
    CRDAO -->|"Outputs: Receipt Totals & Batch ID"| CR
    PAYDAO -->|"Outputs: Due / Received Summaries"| PAY
    WDAO -->|"Outputs: Weather & Recalc Status"| WTH
    BDAO -->|"Outputs: Tea & Factory Batch Reports"| BAT
```

---

## 4. Possible Exceptions & Handling Audit

| Layer | Possible Exception | Cause / Trigger | Current Handling Status |
|---|---|---|---|
| **Startup / EDT** (`Main`, `MainFrame`) | `HeadlessException`, `UnsupportedLookAndFeelException` / `ClassNotFoundException`, uncaught `RuntimeException` on Swing EDT | Launching without a GUI display, Look & Feel mismatch, or unexpected runtime error during window/listener execution | **Handled:** `GraphicsEnvironment.isHeadless()` exits cleanly; L&F fallback caught; `Thread.setDefaultUncaughtExceptionHandler` + `MainFrame.open(...)` show a friendly error dialog |
| **Config / JDBC** (`DBConnection`) | `IOException`, `IllegalArgumentException` (malformed `.properties`), `SQLException` (`CommunicationsException`, `SQLTimeoutException`, `Access denied`, `No suitable driver`) | Missing/corrupt `db.properties`, blank `db.url`, MySQL stopped, wrong credentials, or network hang | **Handled:** `db.properties` ignores blank overrides; `DriverManager.setLoginTimeout(10)` prevents EDT freeze; `getConnection()` records non-null `lastError` and clears it on success |
| **Hashing / Security** (`PasswordUtil`) | `NullPointerException`, `IllegalArgumentException`, `ArrayIndexOutOfBoundsException`, `NumberFormatException`, `GeneralSecurityException` (`IllegalStateException`) | `null` password, corrupted `pbkdf2$...` hash string, invalid Base64/iteration count, or missing JCE algorithm | **Handled:** `hash()` rejects `null` with `IllegalArgumentException`; `verify()` validates split length, `iter` bounds (`1..1,000,000`), and non-empty decoded arrays, catching `RuntimeException` -> `false`; DAOs catch `IllegalStateException` |
| **Calculations & Parsing** (`TeaCalc`, `FormFrame`) | `ArithmeticException`, `NumberFormatException`, `DateTimeParseException`, `IllegalArgumentException` | `NaN`/`Infinity` in `TeaCalc`, non-numeric input (`abc`, `10d`, `NaN`), bad date format, year outside `1000..9999`, or malformed code (`CR001`, `P001`, `W001`, `F001`) | **Handled:** `TeaCalc` rejects non-finite doubles; `FormFrame.number`/`date`/`code` catch parse exceptions and throw readable `IllegalArgumentException`s caught by UI handlers |
| **DAO / SQL Queries** (`com.tea.dao.*`, `CodeGenerator`) | `SQLException` (`Parameter index out of range`, `SQLIntegrityConstraintViolationException` / duplicate key `1062` / FK violation, `Data truncation`, `Column cannot be null`), secondary `SQLException` on `rollback()`, `NullPointerException` on null arguments/messages | Unknown/null `role` in `getByRole`, concurrent `findOrCreate` or duplicate code insert, deleting referenced rows, oversized strings, null model/code, or connection drop during rollback | **Handled:** `getByRole` validates known roles before binding `?`; `null` inputs return `fail(...)`; `DBConnection.rollbackQuietly(con)` catches `SQLException \| RuntimeException` without masking primary errors; `findOrCreate` recovers from concurrent `1062` race; `Validator` enforces SQL column max lengths |
| **UI State & Swing Tables** (`BasePanel`, `BatchPanel`, `CollectionRecordFrame`, `PaymentFrame`, `WeatherLogFrame`, `BatchDetailsFrame`) | `NullPointerException`, `ClassCastException`, `ArrayIndexOutOfBoundsException` | `DBConnection.lastError` being `null` during `.contains(...)`, clearing `tableModel` while a row is selected, `(int)` cast on non-numeric/null table cell, `null` SQL `Date` or summary `Object[]` fields, dialog re-entry on `windowActivated` | **Handled:** `DBConnection.hasDuplicateError()` is null-safe; `BasePanel.selectedId()` & `BatchPanel` check row bounds and convert view-to-model indices safely; `FormFrame` ignores `JDialog` activation; null `Date` and `Number` checks added across frames |

---

## 5. List of Changes Made (Overwriting Previous Mistakes, Errors & Bugs)

### A. Exception-Handling & Bug Fixes Implemented in This Pass

1. **Global Startup & Swing EDT Safety (`src/main/java/com/tea/Main.java`, `src/main/java/com/tea/ui/MainFrame.java`):**
   - Added a `GraphicsEnvironment.isHeadless()` guard in `Main.main` so headless execution exits cleanly instead of throwing `HeadlessException`.
   - Installed `Thread.setDefaultUncaughtExceptionHandler` in `Main.main` to log unexpected EDT/background exceptions and display a clear `JOptionPane` error dialog.
   - Updated `MainFrame.open(...)` to accept a window factory and catch `RuntimeException`s during child-window construction; delegated `MainFrame.main` to `Main.main`.

2. **Database Connection, Timeout & Null-Safe Error Tracking (`src/main/java/com/tea/db/DBConnection.java`):**
   - Made `lastError` `volatile`, set `DriverManager.setLoginTimeout(10)` to prevent indefinite UI freezes on unreachable hosts, and guarded against blank `db.url`/`db.user` entries in `db.properties`.
   - Updated `getConnection()` to populate `lastError` whenever `DriverManager.getConnection(...)` fails.
   - Added `safeMessage(Throwable, String)`, `hasDuplicateError()`, and `rollbackQuietly(Connection)` helpers so no caller can hit a `NullPointerException` on `lastError` or mask an exception during rollback.

3. **Utility Hardening (`CodeGenerator.java`, `PasswordUtil.java`, `TeaCalc.java`):**
   - `CodeGenerator.next(...)`: validated non-null/non-empty `table`, `column`, `prefix` and clamped generated sequence numbers to `>= 1`.
   - `PasswordUtil`: added `null` check in `hash(...)` and `upgradeLegacy(...)`, and validated `pbkdf2$...` token count (`4`), iteration range (`1..1,000,000`), and non-empty decoded salt/hash in `verify(...)`.
   - `TeaCalc`: added `Double.isFinite(...)` checks in `moistFromHumidity`, `conditionFromHumidity`, and `round2` to reject `NaN` and `Infinity`.

4. **DAO Parameter, Transaction, Concurrency & Null-Safety Fixes (`com.tea.dao.*`):**
   - **Fixed unhandled `SQLException` (`Parameter index out of range`)** in `CollectionRecordDAO.getByRole(...)` and `PaymentDAO.getByRole(...)` when `role` is `null` or unrecognized (previously `if (!"Admin".equalsIgnoreCase(role)) ps.setInt(1, userId)` executed on a SQL query with 0 `?` placeholders).
   - **Fixed transaction rollback handling** across `SupplierDAO.delete(...)`, `CollectionRecordDAO.add/update/delete(...)`, and `WeatherLogDAO.update(...)` by catching `SQLException | RuntimeException` and using `DBConnection.rollbackQuietly(con)`.
   - **Added `Received`-payment race guard** inside `CollectionRecordDAO.add(...)` and `CollectionRecordDAO.update(...)` (checking the target `payment_id` status inside the transaction).
   - **Fixed missing `lastError` on 0-row updates/deletes/inserts** in `TeaBatchDAO` (`add`, `updateGrade`, `delete`), `AdminDAO.register`, `CollectorDAO.register`, and `SupplierDAO.register`, plus `null` argument guards across all 8 DAOs and `IllegalStateException`/`RuntimeException` catches around password hashing.
   - **Handled concurrent `findOrCreate` duplicate-key race** in `TeaBatchDAO.findOrCreate(...)` (`SQLState 23000` / error `1062` re-selects the existing `(collector_id, batch_date)` batch) and validated `date != null`.
   - **Authoritative batch weight on `FactoryBatchDAO.add(...)`:** reads current `tea_batch.total_weight` in the DB when `batchId > 0` and reports a friendly error if the tea batch no longer exists.

5. **UI Bounds, Null-Safety & Event Fixes (`com.tea.ui.*`):**
   - `BasePanel.selectedId()`: added `table.convertRowIndexToModel(...)`, row bounds validation, and `instanceof Number` check instead of unsafe `(int)` cast; added a 1-second cooldown in `checkDbDown()` so `openDashboard` does not spam 4 consecutive modal DB dialogs if the connection drops during login.
   - `BatchPanel`: removed duplicate `CollectorDAO.getAll()` call in constructor and added `row < tableModel.getRowCount()` + `convertRowIndexToModel` + null-safe grade text in the `ListSelectionListener` to prevent `ArrayIndexOutOfBoundsException` during table refresh.
   - `FormFrame`: ignored `JDialog` closures in `windowActivated` (matching `MainFrame`) to avoid redundant DB queries and dialog re-entry loops; validated parsed years (`1000..9999`) in `date(...)`.
   - `CollectionRecordFrame`, `PaymentFrame`, `WeatherLogFrame`, `BatchDetailsFrame`: replaced `.contains("Duplicate entry")` on `DBConnection.lastError` with `DBConnection.hasDuplicateError()`; added null guards on `Date` fields and `tea_batch.batchDate`; in `CollectionRecordFrame.save(false)`, moved supplier-lock and `'Received'`-payment checks before `calculate()`; in `PaymentFrame`, replaced unsafe `(Double)`/`(String)` casts in summary rendering with `Number`/`String.valueOf` checks and cleared stale selections on `loadByCode()`.

### B. Previously Resolved Issues (v11 & v12 Baseline Retained in Codebase)
- Removed duplicate `src/main/java/.../db.properties`, added `db.properties.example`, `.gitignore`, `README.md`, and `maven-shade-plugin` in `pom.xml`.
- Added `CREATE USER IF NOT EXISTS 'tea_user'@'localhost'` and `UNIQUE KEY uq_tea_batch_collector_date (collector_id, batch_date)` in `database/tea_project.sql`.
- Moved `DBConnectionTest` and `TestRunner` to `src/test/java`.
- Implemented `TeaCalc` 2-decimal rounding, `ROUND(SUM(net_weight), 2)` batch totals, editable `bag_weight` & `collection_date`, weather moisture propagation with `'Received'` payment protection, role scoping on batch/record/payment screens, PBKDF2 password hashing, `Validator` checks, and `Refreshable` tab/window syncing.
