-- ============================================================================
-- NEZU - Pawn Shop Management System
-- MySQL Database Schema & Sample Dataset (pawnshop_db)
-- ============================================================================

CREATE DATABASE IF NOT EXISTS pawnshop_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE pawnshop_db;

-- 1. Customers table
CREATE TABLE IF NOT EXISTS customers (
    customer_id INT NOT NULL AUTO_INCREMENT,
    customer_name VARCHAR(100) NOT NULL,
    phone VARCHAR(15) NOT NULL,
    address VARCHAR(255) DEFAULT NULL,
    created_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 2. Pledged items table (linked to customers)
CREATE TABLE IF NOT EXISTS pledged_items (
    item_id INT NOT NULL AUTO_INCREMENT,
    customer_id INT DEFAULT NULL,
    item_type VARCHAR(20) DEFAULT NULL,
    item_description VARCHAR(255) DEFAULT NULL,
    weight DECIMAL(10,2) DEFAULT NULL,
    loan_amount DECIMAL(10,2) DEFAULT NULL,
    pledge_date DATE DEFAULT NULL,
    gold_purity INT DEFAULT 22,
    gold_rate_per_gram DECIMAL(10,2) DEFAULT NULL,
    estimated_gold_value DECIMAL(12,2) DEFAULT NULL,
    due_date DATE DEFAULT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PLEDGED',
    PRIMARY KEY (item_id),
    KEY customer_id (customer_id),
    CONSTRAINT pledged_items_ibfk_1 FOREIGN KEY (customer_id)
        REFERENCES customers (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 3. Automatic 30-day due date trigger when due_date is NULL on insert
DROP TRIGGER IF EXISTS set_pledge_due_date;
DELIMITER $$
CREATE TRIGGER set_pledge_due_date
BEFORE INSERT ON pledged_items
FOR EACH ROW
BEGIN
    IF NEW.due_date IS NULL THEN
        SET NEW.due_date = DATE_ADD(NEW.pledge_date, INTERVAL 30 DAY);
    END IF;
END$$
DELIMITER ;

-- 4. Payments table (linked to customers via customer_id in existing schema)
CREATE TABLE IF NOT EXISTS payments (
    payment_amount DECIMAL(10,2) DEFAULT NULL,
    payment_date DATE DEFAULT NULL,
    payment_type VARCHAR(30) DEFAULT NULL,
    customer_id INT DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 5. RFID cards table (linked to customers, supports ACTIVE / DEACTIVATED status)
CREATE TABLE IF NOT EXISTS rfid_cards (
    rfid_id INT NOT NULL AUTO_INCREMENT,
    customer_id INT DEFAULT NULL,
    card_uid VARCHAR(50) DEFAULT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    status_reason VARCHAR(150) DEFAULT NULL,
    PRIMARY KEY (rfid_id),
    UNIQUE KEY card_uid (card_uid),
    KEY customer_id (customer_id),
    CONSTRAINT rfid_cards_ibfk_1 FOREIGN KEY (customer_id)
        REFERENCES customers (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 6. RFID Access Scan History table (records both VERIFIED and DENIED scans)
CREATE TABLE IF NOT EXISTS scan_history (
    scan_id INT NOT NULL AUTO_INCREMENT,
    rfid_uid VARCHAR(50) NOT NULL,
    customer_name VARCHAR(100) DEFAULT NULL,
    phone VARCHAR(30) DEFAULT NULL,
    address VARCHAR(255) DEFAULT NULL,
    access_status VARCHAR(20) NOT NULL,
    scan_datetime TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (scan_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ============================================================================
-- Sample Placeholder Data (No real personal data or passwords)
-- ============================================================================

INSERT INTO customers (customer_id, customer_name, phone, address) VALUES
(1, 'Lakshmi',   '0000000001', '12 Sample Temple St, Mylapore, Chennai, TN'),
(2, 'Meenakshi', '0000000002', '45 Sample West Masi St, Madurai, TN'),
(3, 'Kavitha',   '0000000003', '78 Sample Big Bazaar St, Trichy, TN'),
(4, 'Priya',     '0000000004', '23 Sample Cross Cut Rd, Coimbatore, TN');

INSERT INTO pledged_items (
    item_id, customer_id, item_type, item_description, weight, loan_amount,
    pledge_date, gold_purity, gold_rate_per_gram, estimated_gold_value, due_date, status
) VALUES
(1, 1, 'Gold', 'Kasu Malai',                              24.00, 120000.00, '2026-12-01', 22, 7000.00, 154000.00, '2026-12-31', 'PLEDGED'),
(2, 2, 'Gold', 'Mango Malai',                             18.50,  92000.00, '2026-12-02', 22, 7000.00, 118708.33, '2027-01-01', 'PLEDGED'),
(3, 3, 'Gold', 'Thali Chain',                             16.00,  80000.00, '2026-12-03', 22, 7000.00, 102666.67, '2027-01-02', 'PLEDGED'),
(4, 4, 'Gold', 'Mullai Mottu Chain (Redeemed / Returned)', 8.00,  35000.00, '2026-11-10', 22, 7000.00,  51333.33, '2026-12-10', 'REDEEMED');

INSERT INTO payments (customer_id, payment_amount, payment_date, payment_type) VALUES
(1,  6000.00, '2026-12-05', 'Interest'),
(2,  4500.00, '2026-12-06', 'Interest'),
(3,  4000.00, '2026-12-07', 'Interest'),
(4, 35000.00, '2026-12-08', 'Principal');

INSERT INTO rfid_cards (customer_id, card_uid, status, status_reason) VALUES
(1, '72 C7 B8 E3', 'ACTIVE',      NULL),
(2, '94 72 29 F4', 'ACTIVE',      NULL),
(3, 'C1 69 EE 66', 'ACTIVE',      NULL),
(4, 'E1 43 F3 66', 'DEACTIVATED', 'LOAN FULLY PAID — RFID DEACTIVATED');
