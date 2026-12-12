-- NOTE: re-importing this file recreates the database (it starts with DROP DATABASE).
-- v13: multiple tea batches combine into one factory batch (with configurable capacity),
--      collection records auto-create Due payments (payment.admin_id nullable until paid),
--      and orphan payment P002 removed so every payment corresponds to collection record(s).
-- v12: tea_user is created, one tea batch per collector per date is enforced, passwords in the sample data are
--      plain text on purpose: the app converts each one to a salted hash the first time that user logs in.
-- v11: weather moist % / condition now follow TeaCalc (humidity rules), collection records are linked to
-- tea batches (batch_id), tea/factory batch totals equal the sum of their records' net weights.
DROP DATABASE IF EXISTS tea_management;
CREATE DATABASE tea_management CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE tea_management;

-- Application login used by db.properties (db.user / db.password). Run this script as a MySQL admin (e.g. root).
-- Change the password here AND in src/main/resources/com/tea/db/db.properties before using this outside a test machine.
CREATE USER IF NOT EXISTS 'tea_user'@'localhost' IDENTIFIED BY 'yourpass';
GRANT ALL PRIVILEGES ON tea_management.* TO 'tea_user'@'localhost';
FLUSH PRIVILEGES;

CREATE TABLE admin (
    admin_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    contact_no VARCHAR(20) NOT NULL,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(100) NOT NULL
);

CREATE TABLE collector (
    collector_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    contact_no VARCHAR(20) NOT NULL,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(100) NOT NULL
);

CREATE TABLE supplier (
    supplier_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    contact_no VARCHAR(20) NOT NULL,
    location VARCHAR(100) NOT NULL,
    account_details VARCHAR(150) NOT NULL,
    collector_id INT,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(100) NOT NULL,
    FOREIGN KEY (collector_id) REFERENCES collector(collector_id) ON DELETE SET NULL
);

CREATE TABLE factory_batch (
    factory_batch_id INT AUTO_INCREMENT PRIMARY KEY,
    dispatch_date DATE NOT NULL,
    total_weight DOUBLE NOT NULL,
    capacity DOUBLE NOT NULL DEFAULT 100.0,
    factory_name VARCHAR(100) NOT NULL
);

CREATE TABLE tea_batch (
    batch_id INT AUTO_INCREMENT PRIMARY KEY,
    batch_date DATE NOT NULL,
    total_weight DOUBLE NOT NULL,
    quality_grade VARCHAR(50) NOT NULL,
    collector_id INT,
    factory_batch_id INT NULL,
    UNIQUE KEY uq_tea_batch_collector_date (collector_id, batch_date),   -- one batch per collector per day
    FOREIGN KEY (collector_id) REFERENCES collector(collector_id) ON DELETE SET NULL,
    FOREIGN KEY (factory_batch_id) REFERENCES factory_batch(factory_batch_id) ON DELETE SET NULL
);

CREATE TABLE weather_log (
    weather_id INT AUTO_INCREMENT PRIMARY KEY,
    weather_code VARCHAR(10) UNIQUE NOT NULL,
    log_date DATE NOT NULL,
    temperature DOUBLE NOT NULL,
    humidity DOUBLE NOT NULL,
    moist_percent DOUBLE NOT NULL,
    weather_condition VARCHAR(30) NOT NULL
);

CREATE TABLE payment (
    payment_id INT AUTO_INCREMENT PRIMARY KEY,
    payment_code VARCHAR(10) UNIQUE NOT NULL,
    supplier_id INT NOT NULL,   -- every payment belongs to exactly one supplier
    admin_id INT NULL,          -- NULL while Due (created automatically); filled when Admin pays it out
    payment_date DATE NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'Due',   -- 'Due' = still to be paid, 'Received' = paid out
    FOREIGN KEY (supplier_id) REFERENCES supplier(supplier_id) ON DELETE CASCADE,
    FOREIGN KEY (admin_id) REFERENCES admin(admin_id) ON DELETE SET NULL
);

CREATE TABLE collection_record (
    record_id INT AUTO_INCREMENT PRIMARY KEY,
    record_code VARCHAR(10) UNIQUE NOT NULL,
    collection_date DATE NOT NULL,
    supplier_id INT NOT NULL,
    collector_id INT NULL,
    payment_id INT NULL,
    weather_id INT NULL,
    batch_id INT NULL,
    gross_weight DOUBLE NOT NULL,
    bag_weight DOUBLE NOT NULL DEFAULT 2.0,
    price_per_kg DOUBLE NOT NULL,
    leaf_weight DOUBLE NOT NULL,
    moist_percent DOUBLE NOT NULL,
    deduction_weight DOUBLE NOT NULL,
    net_weight DOUBLE NOT NULL,
    amount_to_pay DOUBLE NOT NULL,
    FOREIGN KEY (supplier_id) REFERENCES supplier(supplier_id) ON DELETE CASCADE,
    FOREIGN KEY (collector_id) REFERENCES collector(collector_id) ON DELETE SET NULL,
    FOREIGN KEY (payment_id) REFERENCES payment(payment_id) ON DELETE SET NULL,
    FOREIGN KEY (weather_id) REFERENCES weather_log(weather_id) ON DELETE SET NULL,
    FOREIGN KEY (batch_id) REFERENCES tea_batch(batch_id) ON DELETE SET NULL
);

-- ---------- Sample data (10 records per table; every payment maps to a collection record) ----------

INSERT INTO admin (name, contact_no, username, password) VALUES
('System Admin', '0770000000', 'admin', 'admin123'),
('Kasun Perera', '0771000001', 'kasun_a', 'pass123'),
('Dilani Silva', '0771000002', 'dilani_a', 'pass123'),
('Ruwan Jayawardena', '0771000003', 'ruwan_a', 'pass123'),
('Nadeesha Fernando', '0771000004', 'nadeesha_a', 'pass123'),
('Chaminda Bandara', '0771000005', 'chaminda_a', 'pass123'),
('Tharindu Wickramasinghe', '0771000006', 'tharindu_a', 'pass123'),
('Sanduni Herath', '0771000007', 'sanduni_a', 'pass123'),
('Pradeep Kumara', '0771000008', 'pradeep_a', 'pass123'),
('Ishara Gunasekara', '0771000009', 'ishara_a', 'pass123');

INSERT INTO collector (name, contact_no, username, password) VALUES
('Nimal', '0711111111', 'nimal', 'nimal123'),
('Sunil Shantha', '0711111112', 'sunil', 'sunil123'),
('Ajith Kumara', '0711111113', 'ajith', 'ajith123'),
('Rohan Dissanayake', '0711111114', 'rohan', 'rohan123'),
('Mahinda Rajapaksa', '0711111115', 'mahinda', 'mahinda123'),
('Gamini Ratnayake', '0711111116', 'gamini', 'gamini123'),
('Sampath Bandara', '0711111117', 'sampath', 'sampath123'),
('Upul Karunaratne', '0711111118', 'upul', 'upul123'),
('Jagath Ekanayake', '0711111119', 'jagath', 'jagath123'),
('Asela Wijesinghe', '0711111120', 'asela', 'asela123');

INSERT INTO supplier (name, contact_no, location, account_details, collector_id, username, password) VALUES
('Kamal', '0722222222', 'Nuwara Eliya', 'BOC 1234567890', 1, 'kamal', 'kamal123'),
('Saman Kumara', '0722222223', 'Hatton', 'Peoples Bank 2345678901', 2, 'saman', 'saman123'),
('Kumarihamy', '0722222224', 'Talawakelle', 'Commercial Bank 3456789012', 3, 'kumari', 'kumari123'),
('Lakshman Perera', '0722222225', 'Nanu Oya', 'HNB 4567890123', 4, 'lakshman', 'lakshman123'),
('Mala Fernando', '0722222226', 'Bandarawela', 'Sampath Bank 5678901234', 5, 'mala', 'mala123'),
('Bandula Silva', '0722222227', 'Haputale', 'BOC 6789012345', 6, 'bandula', 'bandula123'),
('Chandra Jayawardena', '0722222228', 'Ella', 'NSB 7890123456', 7, 'chandra', 'chandra123'),
('Nimalika Herath', '0722222229', 'Kandy', 'Peoples Bank 8901234567', 8, 'nimalika', 'nimalika123'),
('Wasantha Bandara', '0722222230', 'Gampola', 'Commercial Bank 9012345678', 9, 'wasantha', 'wasantha123'),
('Anura Dissanayake', '0722222231', 'Nawalapitiya', 'HNB 0123456789', 10, 'anura', 'anura123');

-- moist % and condition follow TeaCalc: <=60 -> 0 / Dry, <=70 -> 2, <=75 -> Normal, <=80 -> 4, <=90 -> 6 / Humid, >90 -> 8 / Rainy
INSERT INTO weather_log (weather_code, log_date, temperature, humidity, moist_percent, weather_condition) VALUES
('W001', '2026-12-01', 21.5, 55, 0, 'Dry'),
('W002', '2026-12-02', 19.0, 82, 6, 'Humid'),
('W003', '2026-12-03', 17.5, 92, 8, 'Rainy'),
('W004', '2026-12-04', 22.0, 50, 0, 'Dry'),
('W005', '2026-12-05', 20.0, 75, 4, 'Normal'),
('W006', '2026-12-06', 18.0, 88, 6, 'Humid'),
('W007', '2026-12-07', 23.0, 48, 0, 'Dry'),
('W008', '2026-12-08', 19.5, 80, 4, 'Humid'),
('W009', '2026-12-09', 16.5, 95, 8, 'Rainy'),
('W010', '2026-12-10', 21.0, 60, 0, 'Dry');

INSERT INTO payment (payment_code, supplier_id, admin_id, payment_date, status) VALUES
('P001', 1, 1, '2026-12-01', 'Received'),
('P002', 1, NULL, '2026-12-02', 'Due'),
('P003', 2, 2, '2026-12-03', 'Received'),
('P004', 3, NULL, '2026-12-04', 'Due'),
('P005', 4, 4, '2026-12-05', 'Received'),
('P006', 5, NULL, '2026-12-06', 'Due'),
('P007', 6, 6, '2026-12-07', 'Received'),
('P008', 7, NULL, '2026-12-08', 'Due'),
('P009', 8, 8, '2026-12-09', 'Received'),
('P010', 9, NULL, '2026-12-10', 'Due');

-- factory_batch combines multiple tea batches; total_weight <= capacity (close to capacity)
INSERT INTO factory_batch (dispatch_date, total_weight, capacity, factory_name) VALUES
('2026-12-02', 87.6, 100.0, 'Pedro Tea Factory'),
('2026-12-04', 100.2, 110.0, 'Mackwoods Labookellie'),
('2026-12-06', 104.8, 110.0, 'Damro Labookellie'),
('2026-12-08', 137.6, 150.0, 'Finlays Bogawantalawa'),
('2026-12-10', 111.0, 120.0, 'Glenloch Tea Factory');

-- tea_batch.total_weight = sum of net_weight of the records linked to it (the app keeps this up to date)
INSERT INTO tea_batch (batch_date, total_weight, quality_grade, collector_id, factory_batch_id) VALUES
('2026-12-01', 50.0, 'A', 1, 1),
('2026-12-02', 37.6, 'B', 1, 1),
('2026-12-03', 55.2, 'C', 2, 2),
('2026-12-04', 45.0, 'A', 3, 2),
('2026-12-05', 67.2, 'B', 4, 3),
('2026-12-06', 37.6, 'B', 5, 3),
('2026-12-07', 80.0, 'A', 6, 4),
('2026-12-08', 57.6, 'B', 7, 4),
('2026-12-09', 46.0, 'C', 8, 5),
('2026-12-10', 65.0, 'A', 9, 5);

-- leaf = gross - 2; deduction = leaf * moist% / 100; net = leaf - deduction; amount = net * price
INSERT INTO collection_record (record_code, collection_date, supplier_id, collector_id, payment_id, weather_id, batch_id,
    gross_weight, bag_weight, price_per_kg, leaf_weight, moist_percent, deduction_weight, net_weight, amount_to_pay)
VALUES
('CR001', '2026-12-01', 1, 1, 1, 1, 1,
    52.0, 2.0, 120.0, 50.0, 0, 0.0, 50.0, 6000.0),
('CR002', '2026-12-02', 1, 1, 2, 2, 2,
    42.0, 2.0, 120.0, 40.0, 6, 2.4, 37.6, 4512.0),
('CR003', '2026-12-03', 2, 2, 3, 3, 3,
    62.0, 2.0, 115.0, 60.0, 8, 4.8, 55.2, 6348.0),
('CR004', '2026-12-04', 3, 3, 4, 4, 4,
    47.0, 2.0, 125.0, 45.0, 0, 0.0, 45.0, 5625.0),
('CR005', '2026-12-05', 4, 4, 5, 5, 5,
    72.0, 2.0, 120.0, 70.0, 4, 2.8, 67.2, 8064.0),
('CR006', '2026-12-06', 5, 5, 6, 6, 6,
    42.0, 2.0, 118.0, 40.0, 6, 2.4, 37.6, 4436.8),
('CR007', '2026-12-07', 6, 6, 7, 7, 7,
    82.0, 2.0, 125.0, 80.0, 0, 0.0, 80.0, 10000.0),
('CR008', '2026-12-08', 7, 7, 8, 8, 8,
    62.0, 2.0, 120.0, 60.0, 4, 2.4, 57.6, 6912.0),
('CR009', '2026-12-09', 8, 8, 9, 9, 9,
    52.0, 2.0, 110.0, 50.0, 8, 4.0, 46.0, 5060.0),
('CR010', '2026-12-10', 9, 9, 10, 10, 10,
    67.0, 2.0, 122.0, 65.0, 0, 0.0, 65.0, 7930.0);
