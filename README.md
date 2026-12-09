# Tea Collection Management System

Java Swing desktop app (MySQL, DAO pattern) for tea leaf collection, payments, weather logs and tea/factory batches.

## Requirements
JDK 17+, Maven 3.8+, MySQL 8.

## Setup
1. Import the database as a MySQL admin: `mysql -u root -p < database/tea_project.sql`
   (this recreates `tea_management`, creates the `tea_user` login and loads sample data).
2. Copy `src/main/resources/com/tea/db/db.properties.example` to `db.properties` in the same folder and edit it
   if you changed the DB user/password (the app falls back to the example defaults when the file is missing).
3. Run: `mvn compile exec:java`

## Build a standalone jar
`mvn package` then `java -jar target/TeaCollectionManagementSystem-1.0-SNAPSHOT.jar` (MySQL driver is bundled).

## Logins (sample data)
`admin` / `admin123`, collectors/suppliers as in `database/tea_project.sql`. Sample passwords are plain text in the
SQL on purpose; each one is converted to a salted hash the first time that user logs in. New admins are added by an
existing admin (Manage Admins tab); public admin sign-up only works while no admin exists.

See `CHANGES_v12.md` for the full change log.
