# Tea Collection Management System: v11 changes

v11 = the newer Swing project (v10) plus the batch logic from the older console project, the weather-data alignment, and one missing payment.
Schema is **unchanged** (`tea_management`, 8 tables); only sample data and Java code changed.

## 1. Batch auto-linking and totals (ported from the old project)

The old project built batches and totals automatically when a record was saved. v10 had dropped that. Restored, adapted to the integer-key schema.

When a collection record is **added** (`CollectionRecordDAO.add`), in one transaction:
1. Find the collector's tea batch for the record's date, or create one (weight 0, grade `Pending`). One batch per collector per date.
2. Save the record with that `batch_id`.
3. Recalculate the tea batch total = sum of its records' `net_weight`.
4. Recalculate the linked factory batch total = the tea batch total.

If any step fails, everything is rolled back (no stray batch, no half-saved record).

When a record is **updated** (`update`), the same totals are recalculated. An older record with no batch is attached to its collector's batch for its date first.

| File | Change |
|---|---|
| `dao/TeaBatchDAO.java` | New `findOrCreate(...)`, `recalcTotal(...)`, `DEFAULT_GRADE = "Pending"` |
| `dao/FactoryBatchDAO.java` | New `syncTotals(...)` |
| `dao/CollectionRecordDAO.java` | `add` / `update` rewritten as above; `map` now reads `batch_id` |
| `model/CollectionRecord.java` | New `batchId` field |
| `ui/CollectionRecordFrame.java` | View shows a **Batch** column; add message names the tea batch |

### Batch screens: weight is no longer typed
Since totals are now computed, the manual weight inputs are removed so they cannot be overwritten or drift.
- `ui/BatchDetailsFrame.java`: no "Total weight" box. A new tea batch starts at 0 kg and fills from its records. A new factory batch copies the chosen tea batch's weight.
- `ui/BatchPanel.java`: same (no weight field). Default date is today instead of the hard-coded `2026-12-02`.

## 2. Weather data aligned with `TeaCalc`
The old sample weather rows disagreed with the code, so editing any row in the UI silently changed it. Moist % and condition now follow the rules (`<=60` Dry/0, `<=70` 2, `<=75` Normal/4, `<=80` 4, `<=90` Humid/6, `>90` Rainy/8).

| Log | Humidity | Moist % (before → now) | Condition (before → now) |
|---|---|---|---|
| W003 | 92 | 10 → 8 | Rainy |
| W005 | 75 | 4 | Cloudy → Normal |
| W006 | 88 | 8 → 6 | Misty → Humid |
| W007 | 48 | 0 | Sunny → Dry |
| W008 | 80 | 5 → 4 | Humid |
| W009 | 95 | 12 → 8 | Heavy Rain → Rainy |
| W010 | 60 | 2 → 0 | Partly Cloudy → Dry |

(W001, W002, W004 were already correct.)

Dependent data recalculated:

| Record | Net kg (before → now) | Amount Rs. (before → now) |
|---|---|---|
| CR003 | 54.0 → 55.2 | 6210 → 6348 |
| CR006 | 36.8 → 37.6 | 4342.4 → 4436.8 |
| CR008 | 57.0 → 57.6 | 6840 → 6912 |
| CR009 | 44.0 → 46.0 | 4840 → 5060 |
| CR010 | 63.7 → 65.0 | 7771.4 → 7930 |

Tea batches 3, 6, 8, 9, 10 and factory batches 3, 6, 8, 9, 10 totals were updated to match.

## 3. Supplier 9 payment
CR010 (supplier 9) had no payment and none existed for that supplier, so the Collection Record window could not update it (a payment is required). Added **P011** (supplier 9, admin 9, 2026-12-10, `Due`) and linked CR010 to it.

## Other data changes in `database/tea_project.sql`
- Replaces the zip's old copy (1–2 sample rows per table) with the 10-rows-per-table dataset.
- Records are linked to batches via `batch_id`.
- Header comment explains v11.

## How it was checked
- Whole project compiles.
- Imported the SQL into a real MariaDB and ran 28 checks against the DAOs, all passing: seed totals consistent, weather rows match `TeaCalc`, record arithmetic correct, add joins an existing batch, add on a new date creates one, a second record reuses it, duplicate code rolls back cleanly, update recalculates, an old unlinked record gets attached, CR010 updates with P011.
- **Not tested:** the Swing screens (no display) and the real MySQL Connector/J driver (the test used MariaDB's driver; the SQL and queries are standard).

## Not changed (still worth knowing)
- Admin must still create a **payment** for a supplier before adding that supplier's record.
- The DB does not enforce "payment belongs to the record's supplier" (the UI does).
- `db.properties` still exists twice (only `src/main/resources/...` is read) and expects MySQL user `tea_user` / `yourpass`, which the SQL does not create.
- Passwords are plain text.
- Auto-created tea batches get grade `Pending`; there is no screen to edit a grade yet.
- A factory batch is linked to one tea batch (schema), so factory batches are still created by the admin; only their weight is automatic.
- Record date is always "today" when added, so batches follow the day records are entered.
