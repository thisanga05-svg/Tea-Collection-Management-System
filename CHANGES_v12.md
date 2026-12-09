# v12 changes (from the Errors & Issues Report)

Every report item was checked against the v11 code first. **Real** = reproduced in code and fixed. **Partly** = real but
smaller than described. **Design** = intentional behaviour, left as is (reason given). Verified: project compiles with
`javac`; password/validation/rounding logic unit-checked. **Not tested** against a live MySQL server, and `mvn package`
(shade plugin) could not be run in the build sandbox (no Maven Central access), so run it once on your machine.

## 1. Configuration, build & database
| # | Verdict | What was done |
|---|---|---|
| 1 Duplicate `db.properties` | Real | Removed `src/main/java/.../db.properties`; only `src/main/resources` copy remains. Added `db.properties.example`. |
| 2 `tea_user` not created | Real | SQL now has `CREATE USER IF NOT EXISTS` + `GRANT` for `tea_management`. |
| 3 Tests in `src/main` | Real | `TestRunner`, `DBConnectionTest` moved to `src/test/java`; `TestRunner` now calls `Main` (system Look & Feel). |
| 4 No unique batch per collector/date | Real | `UNIQUE (collector_id, batch_date)` in SQL; `TeaBatchDAO.add` checks first and shows a clear message. |

## 2A. Measurements & calculations
| # | Verdict | What was done |
|---|---|---|
| 1 gross == 2.0 accepted | Real | Gross must be **more than** the bag weight. Also max gross 10,000 kg, max price Rs. 100,000. |
| 2 Fixed bag weight / `bag_weight` not read | Design | 2 kg bag is the stated business rule and the screen says "(fixed)"; column is written consistently. No change. |
| 3 Unrounded doubles | Real | `TeaCalc` rounds leaf/deduction/net/amount to 2 decimals; batch totals use `ROUND(SUM(),2)`; Batch tab now formats weight. |
| 4 Weather update leaves records stale | Real | `WeatherLogDAO.update` recalculates linked records (moist, deduction, net, amount) and their tea/factory batch totals in one transaction. |
| 5 Date checks | Partly | Factory dispatch date earlier than tea batch date is now rejected. Collection date = today and free weather-log choice are by design. |

## 2B. System & business flow
| # | Verdict | What was done |
|---|---|---|
| 1 Cascade deletes | Real | Supplier delete recalculates affected batch totals (one transaction). Admin delete blocked if they created payments, and for your own account. Tea batch delete blocked while records/factory batches use it. |
| 2 "Pending" grade can't change | Real | `TeaBatchDAO.updateGrade` + **Update Grade of Selected** button in Manage Batches. |
| 3 Duplicate screens / role scoping | Partly | Collectors now only see their own tea batches and factory batches made from them (both screens). Two batch screens kept (different purposes: quick table vs. date search/factory add). |
| 4 Edits under "Received" payments | Real | Cannot add to, or edit a record of, a Received payment. |
| 5 Missing/wrong `collector_id` | Real | Record save requires the supplier to have a collector. Supplier of an existing record/payment can't be changed (avoids wrong batch). |
| 6 `loadByCode` wrong payment | Real | Payment selection cleared when the record has none. |
| 7 Stale dropdowns | Real | Record, Payment and Batch Details windows re-read their lists when brought to front; supplier/batch panels reload collectors on refresh. |
| 8 Missing CRUD | Partly | Added Supplier **Update Selected** (reassign collector, contact, bank, password) and batch grade update. Edit for Admin/Collector panels and delete for records/payments/weather/factory batches NOT added (feature requests; deleting financial history is deliberately absent). |
| 9 Auth & navigation | Real | Admin self-signup only for the very first admin. Back/Logout end the session: child windows closed, login/dashboard panels discarded (no leftover credentials). Cards replaced instead of piling up. Passwords stored as PBKDF2 salted hashes (`PasswordUtil`); old plain-text values upgrade automatically at first login; password hashes are no longer kept in memory. |
| 10 Code generator | Real | Codes must be `CR###` / `P###` / `W###`; generator ignores malformed codes; on a duplicate-key race a fresh code is filled in with a message. |

## 3. Error handling & validation
| Item | Verdict | What was done |
|---|---|---|
| `DBConnection` init / stale `lastError` | Real | Safe defaults, error recorded if properties can't load, `lastError` cleared on each good connection, `hasError()` added. |
| DAOs hide DB outages | Real (mitigated) | Login, View All, "not found" lookups now say "Cannot reach the database" instead of "wrong password"/"no records". DAOs still return empty lists internally (full exception refactor not done). |
| Wrong error field in panels | Real | Panels show `dao.getLastError()` (e.g. "Username already taken"). |
| Nullable FKs in batch `add` | Real | `setNull` when collector/batch id is 0. |
| Login / signup / panel validation | Real | New `Validator` (name, contact, username, password lengths/format, SQL column limits). Used by sign-ups and all panels. Supplier sign-up needs a collector. Panels trim input, clear after add, confirm deletes, tell you to select a row, report failures. |
| Batch screens | Real | Collector is a drop-down; grade required/≤50; factory name ≤100; friendly date error. |
| `number()` accepts `10d` | Real | Strict decimal pattern only. |
| Payment double query / revert to Due | Real | Single lookup; confirmation before Received → Due. |

## 4. GitHub & standalone app
| Item | Verdict | What was done |
|---|---|---|
| No `.gitignore` | Real | Added (target, IDE files, local `db.properties`). |
| No README | Real | Added `README.md`. |
| Credentials in resources | Partly | `db.properties` git-ignored; `.example` file provided. |
| No runnable jar | Real | `maven-shade-plugin` added (main class `com.tea.Main`, MySQL driver bundled). |
| No `.git`, git/java/mvn not on PATH | Not a code issue | Machine-specific; run `git init` yourself. `target/` removed from the zip. |

## Notes
- Re-import `database/tea_project.sql` (it recreates the DB) to get `tea_user` and the unique batch key.
- With the sample data admins already exist, so public Admin sign-up shows an info message by design.
