# 🏦 NEZU – Pawn Shop Management System

A full-stack **JavaFX + MySQL + ESP32 IoT** desktop application for managing pawn shop customers, gold/silver pledged assets, loan repayments, owner-controlled RFID card verification, two-way OLED hardware feedback, and real-time RFID scan audit history.

---

## 1. 📖 Project Overview

**NEZU – Pawn Shop Management System** modernizes traditional pawn shop counter operations by combining a **Java 25 / JavaFX 27** desktop management console and **MySQL 8.0** relational database with an **ESP32 + MFRC522 RFID + SSD1306 OLED** hardware terminal over two-way **USB Serial (`115200` baud)**.

When a customer presents an RFID card at the counter:
1. The **ESP32** reads the card UID via RC522 and transmits it over USB Serial to the JavaFX application.
2. The Java backend verifies the UID against **MySQL (`pawnshop_db`)**, checks card status (`ACTIVE` vs `DEACTIVATED`), computes loan/payment balances, and records the scan in `scan_history`.
3. Java sends **`VERIFIED\n`** or **`DENIED\n`** back to the ESP32 so the **OLED display** and the **JavaFX Dashboard** always stay synchronized.

---

## 2. ❓ Problem Statement

Traditional small-scale pawn shops often rely on paper ledgers or disconnected spreadsheets, leading to:
- Slow manual lookup of customer identities, pledged ornaments, and payment history at the counter.
- Risk of unauthorized or stale access when a loan has already been repaid and redeemed.
- Lack of an automated, tamper-resistant log of every verification attempt (both accepted and denied).

---

## 3. 🎯 Project Objectives

- Centralize **Customer**, **Pledged Asset**, **Loan**, **Payment**, and **RFID Card** records in a normalized MySQL database.
- Provide fast, owner-controlled **counter verification** using physical RFID cards without requiring manual ID typing.
- Maintain **two-way hardware synchronization** between the JavaFX desktop UI and an ESP32-driven OLED counter display.
- Persist an automatic, searchable **RFID Access History** (`VERIFIED` and `DENIED` scans) in MySQL.

---

## 4. ✨ Key Features

### Implemented Features
- **📊 Live Dashboard (`PawnShopApp`)**: Displays live MySQL KPIs (*Total Customers*, *Pledged Items*, *Total Payments*, *Total Loan Amount*), ESP32 COM port selector/auto-detection (`COM5` / CP210x / CH340 / FTDI), and a 5-section **Live ESP32 RFID Verification** panel:
  - **A. RFID Access Status** (`WAITING FOR RFID SCAN`, `ACCESS VERIFIED`, `ACCESS DENIED`, or `UNKNOWN RFID CARD`)
  - **B. Customer Information** (Customer ID, Name, Phone, Address)
  - **C. Pledged Necklace** (Name, Item Type, Weight, Gold Purity, Rate/g, Estimated Value, Pledge Date, Due Date, Item Status)
  - **D. Loan Information** (Principal Loan, Principal Paid, Interest Paid, Total Paid, Remaining Principal, Loan Status)
  - **E. Payment History** (`TableView` of recorded payments)
- **👥 Customer Management**: Add, update, delete, and search customers (`CustomerDAO`).
- **💍 Pledged Assets / Inventory**: Manage Gold and Silver pledges with automatic 30-day `due_date` calculation via MySQL `BEFORE INSERT` trigger (`PledgedITemDAO`).
- **💰 Payments Management**: Record, edit, delete, and search `Principal` and `Interest` payments (`PaymentDAO`).
- **🪪 Owner-Controlled RFID Management**: Register new RFID UIDs to customers, reactivate cards, block/deactivate cards (`DEACTIVATED`), and look up card holders (`RFIDServices`). Scanning a card **never** auto-creates customers, loans, or payments.
- **📜 RFID Access History**: Automatic MySQL logging (`scan_history`) for every `VERIFIED` and `DENIED` scan (including repeated taps), live UI auto-refresh via `Platform.runLater`, search by UID or customer name, status filters (`All`, `VERIFIED`, `DENIED`), and total/verified/denied counters.
- **📄 Reports**: Summary report across customers, pledged items, total loan value, and total payments (`Report`).
- **🔌 Two-Way ESP32 + OLED Synchronization**: Background serial reader/writer (`SerialRFIDReader`) at `115200` baud sending `VERIFIED\n` or `DENIED\n` back to the ESP32 OLED.

### Pending / Standalone Modules (Not Yet Integrated into Main UI)
- `Gold.java`: Standalone CLI gold valuation & Loan-to-Value (LTV) calculator (`Scanner`-based) — not yet wired into a JavaFX tab.
- `DashboardService.java` analytics (`overdueLoans()`, `upcomingLoans()`, `highRiskLoans()`, `todayCollection()`): Implemented at the service layer, not yet rendered as extra Dashboard cards.
- `RFID.fxml` & `RFIDController.java`: Alternative FXML RFID view (the active app renders all screens programmatically in `PawnShopApp.java`).
- Fixed-rate interest accrual calculation: `pledged_items` does not yet store an interest rate column, so pending interest balance awaits settlement rate input.

---

## 5. 🛠️ Technologies Used

| Component | Technology / Version | Purpose |
| :--- | :--- | :--- |
| **Language** | Java 25 (`JavaSE-25`) | Core application logic & background concurrency |
| **Desktop UI** | JavaFX `27.0.1.1` | Modern sidebar desktop interface & `TableView` screens |
| **Database** | MySQL `8.0` (`pawnshop_db`) | Relational persistence, foreign keys, and `due_date` trigger |
| **DB Driver** | MySQL Connector/J `26.10.0` (JDBC) | `PreparedStatement`-based SQL access |
| **Serial Library** | `jSerialComm 2.11.4` | Cross-platform USB Serial I/O (`115200` baud) |
| **Microcontroller** | ESP32 DevKit V1 | Hardware controller for RFID & OLED |
| **RFID Reader** | MFRC522 (SPI) | 13.56 MHz contactless RFID UID reading |
| **Display** | SSD1306 128×64 I2C OLED | Live counter status feedback (`VERIFIED` / `DENIED`) |

---

## 6. 🏗️ System Architecture

```mermaid
flowchart LR
    Card["RFID Card / Tag"] -->|"13.56 MHz"| RC522["MFRC522 Reader (SPI)"]
    RC522 --> ESP32["ESP32 DevKit V1"]
    ESP32 -->|"USB Serial 115200 baud (UID)"| Serial["SerialRFIDReader.java (jSerialComm)"]
    Serial -->|"FIFO Executor Queue"| App["PawnShopApp.java (JavaFX)"]
    App -->|"verifyCard() & logScan()"| Service["RFIDServices.java (JDBC)"]
    Service -->|"PreparedStatement"| MySQL[("MySQL 8.0: pawnshop_db")]
    MySQL -->|"Customer, Pledge, Payments, Status"| Service
    Service -->|"RFIDVerificationResult"| App
    App -->|"Platform.runLater()"| UI["Dashboard & Access History UI"]
    App -->|"VERIFIED\n or DENIED\n"| Serial
    Serial -->|"USB Serial 115200 baud"| ESP32
    ESP32 -->|"I2C (0x3C)"| OLED["SSD1306 OLED Display"]
```

---

## 7. 🔩 Hardware Components

- **ESP32 DevKit V1** (38-pin / 30-pin with CP210x or CH340 USB-to-UART bridge)
- **MFRC522 RFID Module** (3.3V SPI interface) + 13.56 MHz MIFARE cards/tags
- **0.96" SSD1306 I2C OLED Display** (128×64, I2C address `0x3C`)
- Micro-USB / USB-C data cable + jumper wires + breadboard

---

## 8. 💻 Software Requirements

- **JDK 25** (e.g., Eclipse JustJ / OpenJDK 25)
- **JavaFX SDK 27.0.1.1**
- **MySQL Server 8.0**
- **MySQL Connector/J 26.10.0** (`mysql-connector-j-26.10.0.jar`)
- **jSerialComm 2.11.4** (`lib/jSerialComm-2.11.4.jar`, included in `lib/`)
- **Eclipse IDE** or **Antigravity / VS Code** with Java Extension Pack
- **Arduino IDE** (with `MFRC522`, `Adafruit_GFX`, and `Adafruit_SSD1306` libraries)

---

## 9. 📁 Project Folder Structure

```text
NEZUPAWNSHOP/
├── .classpath                  # Eclipse Java 25, JavaFX 27, MySQL & jSerialComm classpath
├── .project                    # Eclipse project descriptor
├── .settings/                  # Eclipse JDT compiler preferences (Java 25)
├── .vscode/
│   ├── launch.json             # F5 launch configuration with JavaFX VM arguments
│   └── settings.json           # Java autobuild setting
├── .gitignore                  # Excludes bin/, *.class, db.properties, backup/, SDKs
├── README.md                   # Project documentation
├── db.properties.example       # Template for local MySQL credentials
├── database/
│   └── database.sql            # Complete MySQL schema, trigger & sample data
├── hardware/
│   └── nezu_rfid_oled.ino      # ESP32 + RC522 + SSD1306 OLED Arduino sketch
├── lib/
│   └── jSerialComm-2.11.4.jar  # Official jSerialComm library
├── screenshots/
│   └── README.md               # Instructions/placeholders for project screenshots
└── src/
    ├── Customer.java           # Customer model
    ├── CustomerDAO.java        # Customer JDBC CRUD + search
    ├── DashboardService.java   # Aggregate count/sum & analytics queries
    ├── DBconnection.java       # JDBC connection factory (reads db.properties / env vars)
    ├── DBtest.java             # Quick MySQL connectivity test utility
    ├── Gold.java               # Standalone CLI Gold LTV valuation tool
    ├── PawnShopApp.java        # Main JavaFX application & Dashboard/History UI
    ├── Payment.java            # Payment model
    ├── PaymentDAO.java         # Payment JDBC CRUD + search
    ├── PledgedItem.java        # Pledged item model (with purity, rate, value, due date, status)
    ├── PledgedITemDAO.java     # Pledged item JDBC CRUD + search
    ├── Report.java             # Summary report service
    ├── RFID.fxml               # Alternative FXML layout for RFID screen
    ├── RFIDController.java     # Controller for RFID.fxml
    ├── RFIDServices.java       # UID normalization, verification, balance math & scan_history DAO
    └── SerialRFIDReader.java   # Two-way jSerialComm USB Serial reader/writer (115200 baud)
```

---

## 10. 🗄️ Database Setup Instructions

1. Start **MySQL Server 8.0**.
2. Execute `database/database.sql` in MySQL Workbench or CLI:
   ```sql
   SOURCE path/to/NEZUPAWNSHOP/database/database.sql;
   ```
3. Copy `db.properties.example` to `db.properties` in the project root and set your local MySQL credentials *(never commit `db.properties`)*:
   ```properties
   db.url=jdbc:mysql://localhost:3306/pawnshop_db
   db.user=root
   db.password=YOUR_MYSQL_PASSWORD
   ```
   *(Alternatively, set environment variables `NEZU_DB_URL`, `NEZU_DB_USER`, and `NEZU_DB_PASSWORD`.)*

---

## 11. 📋 MySQL Table Descriptions

| Table | Purpose | Key Columns & Relationships |
| :--- | :--- | :--- |
| **`customers`** | Stores customer profiles | `customer_id` (PK, `AUTO_INCREMENT`), `customer_name`, `phone`, `address`, `created_at` |
| **`pledged_items`** | Stores pledged gold/silver assets & loans | `item_id` (PK, `AUTO_INCREMENT`), `customer_id` (FK → `customers.customer_id`), `item_type`, `item_description`, `weight`, `loan_amount`, `pledge_date`, `gold_purity`, `gold_rate_per_gram`, `estimated_gold_value`, `due_date`, `status` (`PLEDGED` / `REDEEMED`). Includes `BEFORE INSERT` trigger `set_pledge_due_date` (`pledge_date + 30 days`). |
| **`payments`** | Records customer loan repayments | `customer_id`, `payment_amount`, `payment_date`, `payment_type` (`Interest` / `Principal`) |
| **`rfid_cards`** | Maps RFID UIDs to customers with access control | `rfid_id` (PK, `AUTO_INCREMENT`), `customer_id` (FK → `customers.customer_id`), `card_uid` (`UNIQUE`), `status` (`ACTIVE` / `DEACTIVATED`), `status_reason` |
| **`scan_history`** | Audit log of every RFID scan (`VERIFIED` & `DENIED`) | `scan_id` (PK, `AUTO_INCREMENT`), `rfid_uid`, `customer_name`, `phone`, `address`, `access_status`, `scan_datetime` (`DEFAULT CURRENT_TIMESTAMP`) |

---

## 12. 🌒 Eclipse Setup Instructions

1. Open **Eclipse IDE** → **File** → **Import...** → **General** → **Existing Projects into Workspace**.
2. Browse to `NEZUPAWNSHOP` and click **Finish**.
3. Right-click **`NEZUPAWNSHOP`** → **Build Path** → **Configure Build Path...** → **Libraries**:
   - Ensure **JRE System Library [JavaSE-25]** is on **Modulepath**.
   - Ensure **JavaFX 27.0.1.1** JARs are on **Modulepath**.
   - Ensure **`mysql-connector-j-26.10.0.jar`** and **`lib/jSerialComm-2.11.4.jar`** are on **Classpath**.
4. Run **Project** → **Clean...** to build `bin/`.

---

## 13. 🎨 JavaFX Configuration Instructions

In your Eclipse **Run Configurations...** → **Arguments** → **VM arguments** (or already preconfigured in `.vscode/launch.json` for Antigravity/VS Code):

```text
--module-path "C:\Users\JEROMEJOSVA\Downloads\openjfx-27.0.1.1_windows-x64_bin-sdk\javafx-sdk-27.0.1.1\lib" --add-modules javafx.controls,javafx.fxml --enable-native-access=javafx.graphics,ALL-UNNAMED
```

---

## 14. 🔗 MySQL JDBC Connector Setup

1. Download **MySQL Connector/J 26.10.0** (platform-independent ZIP/JAR).
2. Add `mysql-connector-j-26.10.0.jar` to **Classpath** in Eclipse Build Path (or update `.classpath` to match your local JAR path).
3. Test connectivity anytime by running `DBtest.java` — expected output:
   ```text
   NEZU connected to database: pawnshop_db
   ```

---

## 15. 🔌 ESP32 Wiring and Configuration

Upload [`hardware/nezu_rfid_oled.ino`](hardware/nezu_rfid_oled.ino) to your **ESP32 DevKit V1** using Arduino IDE (`115200` baud).

### MFRC522 RFID Reader (SPI — **3.3V only**)
| RC522 Pin | ESP32 Pin |
| :--- | :--- |
| `SDA (SS)` | `GPIO 5` |
| `SCK` | `GPIO 18` |
| `MOSI` | `GPIO 23` |
| `MISO` | `GPIO 19` |
| `RST` | `GPIO 4` |
| `3.3V` | `3.3V` |
| `GND` | `GND` |

### SSD1306 128×64 OLED Display (I2C `0x3C`)
| OLED Pin | ESP32 Pin |
| :--- | :--- |
| `SDA` | `GPIO 21` |
| `SCL` | `GPIO 22` |
| `VCC` | `3.3V` |
| `GND` | `GND` |

> ⚠️ Close the Arduino IDE Serial Monitor before launching the JavaFX application so the COM port (`COM5`) is not locked.

---

## 16. 🔄 RFID Scanning Workflow

1. **Card Tap**: ESP32 reads the card UID via RC522, shows `CARD SCANNED / VERIFYING...` on the OLED, and sends the uppercase hex UID (e.g., `72 C7 B8 E3`) over USB Serial at `115200` baud.
2. **Background Serial Read**: `SerialRFIDReader.java` reads the line on a daemon thread, filters out ESP32 ROM bootloader noise (`0x...`, `load:`, `entry `), normalizes hex spacing/casing, and passes the UID to `PawnShopApp`'s single-thread `ExecutorService` queue.
3. **MySQL Verification**: `RFIDServices.verifyCard(uid)` queries `rfid_cards` (ignoring spaces/colons/casing), loads customer, pledged item(s), and payment history from `customers`, `pledged_items`, and `payments`.
   - **Active registered card** → `VERIFIED` (`ACCESS VERIFIED` + full 5-section customer/loan/payment panel).
   - **Deactivated registered card** (e.g., loan repaid & redeemed) → `DENIED` (`ACCESS DENIED` + `REASON` + full customer/loan/payment panel).
   - **Unregistered card** → `DENIED` (`ACCESS DENIED — UNKNOWN RFID CARD`).
4. **Two-Way OLED Sync**: Java immediately sends `VERIFIED\n` or `DENIED\n` back to the ESP32 over the same serial connection, updating the OLED to `ACCESS VERIFIED` or `ACCESS DENIED`.
5. **Audit Logging**: Every scan (`VERIFIED` and `DENIED`) is inserted into `scan_history` via `PreparedStatement` and pushed live to the **RFID Access History** table via `Platform.runLater(...)`.

---

## 17. ▶️ How to Run the Application

### Option A: Antigravity / VS Code
1. Ensure MySQL (`pawnshop_db`) is running and `db.properties` is configured.
2. Connect the ESP32 via USB.
3. Open `src/PawnShopApp.java` and press **F5** (uses `.vscode/launch.json` → `Launch NEZU PawnShopApp`).

### Option B: Eclipse IDE
1. Ensure MySQL (`pawnshop_db`) is running and `db.properties` is configured.
2. Right-click `src/PawnShopApp.java` → **Run As** → **Java Application** (with JavaFX VM arguments configured).
3. On the Dashboard, verify the ESP32 scanner bar shows `Connected: COMx @ 115200 baud` (or choose your COM port and click **Connect**).

---

## 18. 📸 Screenshots

> Screenshots are not yet captured. Add actual screenshots to [`screenshots/`](screenshots/README.md) using the filenames below:

| Screen | Placeholder Path |
| :--- | :--- |
| Main Dashboard & Verified Scan | `screenshots/dashboard.png` *(add screenshot)* |
| Active Card (`ACCESS VERIFIED`) | `screenshots/rfid_verified.png` *(add screenshot)* |
| Deactivated / Unknown Card (`ACCESS DENIED`) | `screenshots/rfid_denied.png` *(add screenshot)* |
| RFID Access History Table | `screenshots/rfid_history.png` *(add screenshot)* |
| ESP32 + RC522 + OLED Hardware Setup | `screenshots/hardware_setup.jpg` *(add photo)* |

---

## 19. 🚀 Future Enhancements

- Integrate `Gold.java` LTV & purity valuation directly into the JavaFX Pledged Assets workflow.
- Display `DashboardService` overdue/upcoming/high-risk loan analytics on the Dashboard.
- Add configurable monthly interest rates per pledge to calculate live accrued interest balances.
- Add exportable PDF/CSV receipts and audit logs from **Reports** and **RFID Access History**.
- Consolidate `RFID.fxml` / `RFIDController.java` or migrate all screens cleanly to FXML.

---

## 20. 👨‍💻 Author & Project Information

- **Project:** NEZU – Pawn Shop Management System (College Mini Project)
- **Author:** Jerome Josva (`@jeromejosva`)
- **Repository:** [https://github.com/jeromejosva/2117250020175_NEZUPAWNSHOP](https://github.com/jeromejosva/2117250020175_NEZUPAWNSHOP)
