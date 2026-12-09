import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RFIDServices {

    public static class RFIDVerificationResult {
        private final boolean verified;
        private final boolean registered;
        private final String uid;
        private final String cardStatus;
        private final String statusReason;
        private final Customer customer;
        private final List<PledgedItem> pledgedItems;
        private final List<Payment> payments;

        private RFIDVerificationResult(boolean verified,
                                       boolean registered,
                                       String uid,
                                       String cardStatus,
                                       String statusReason,
                                       Customer customer,
                                       List<PledgedItem> pledgedItems,
                                       List<Payment> payments) {
            this.verified = verified;
            this.registered = registered;
            this.uid = uid;
            this.cardStatus = cardStatus;
            this.statusReason = statusReason;
            this.customer = customer;
            this.pledgedItems = pledgedItems;
            this.payments = payments;
        }

        public static RFIDVerificationResult denied(String uid) {
            return new RFIDVerificationResult(
                false,
                false,
                uid,
                "UNKNOWN",
                null,
                null,
                Collections.emptyList(),
                Collections.emptyList()
            );
        }

        public static RFIDVerificationResult deactivated(String uid,
                                                         Customer customer,
                                                         String cardStatus,
                                                         String statusReason,
                                                         List<PledgedItem> pledgedItems,
                                                         List<Payment> payments) {
            return new RFIDVerificationResult(
                false,
                true,
                uid,
                cardStatus,
                statusReason,
                customer,
                Collections.unmodifiableList(pledgedItems),
                Collections.unmodifiableList(payments)
            );
        }

        public static RFIDVerificationResult verified(String uid,
                                                      Customer customer,
                                                      List<PledgedItem> pledgedItems,
                                                      List<Payment> payments) {
            return new RFIDVerificationResult(
                true,
                true,
                uid,
                "ACTIVE",
                null,
                customer,
                Collections.unmodifiableList(pledgedItems),
                Collections.unmodifiableList(payments)
            );
        }

        public boolean isVerified() { return verified; }
        public boolean isRegistered() { return registered; }
        public String getUid() { return uid; }
        public String getCardStatus() { return cardStatus; }
        public String getStatusReason() { return statusReason; }
        public Customer getCustomer() { return customer; }
        public List<PledgedItem> getPledgedItems() { return pledgedItems; }
        public List<Payment> getPayments() { return payments; }

        public BigDecimal getTotalPrincipalLoan() {
            BigDecimal sum = BigDecimal.ZERO;
            for (PledgedItem item : pledgedItems) {
                if (item.getLoanAmount() != null) {
                    sum = sum.add(item.getLoanAmount());
                }
            }
            return sum;
        }

        public BigDecimal getPrincipalPaid() {
            BigDecimal sum = BigDecimal.ZERO;
            for (Payment p : payments) {
                if (p.getAmount() != null && "Principal".equalsIgnoreCase(p.getType())) {
                    sum = sum.add(p.getAmount());
                }
            }
            return sum;
        }

        public BigDecimal getInterestPaid() {
            BigDecimal sum = BigDecimal.ZERO;
            for (Payment p : payments) {
                if (p.getAmount() != null && "Interest".equalsIgnoreCase(p.getType())) {
                    sum = sum.add(p.getAmount());
                }
            }
            return sum;
        }

        public BigDecimal getTotalAmountPaid() {
            return getPrincipalPaid().add(getInterestPaid());
        }

        public BigDecimal getRemainingPrincipalBalance() {
            BigDecimal rem = getTotalPrincipalLoan().subtract(getPrincipalPaid());
            return rem.compareTo(BigDecimal.ZERO) > 0 ? rem : BigDecimal.ZERO;
        }

        public boolean isFullyPaidOrRedeemed() {
            if (pledgedItems.isEmpty()) {
                return false;
            }
            if (getRemainingPrincipalBalance().compareTo(BigDecimal.ZERO) == 0) {
                return true;
            }
            for (PledgedItem item : pledgedItems) {
                if (!"REDEEMED".equalsIgnoreCase(item.getStatus())) {
                    return false;
                }
            }
            return true;
        }

        public String getRemainingInterestDisplay() {
            if (isFullyPaidOrRedeemed()) {
                return "₹ 0.00 (Settled)";
            }
            return "Pending (₹ " + getInterestPaid() + " paid; rate not stored in DB)";
        }

        public String getLoanStatus() {
            if (isFullyPaidOrRedeemed()) {
                return "FULLY PAID / REDEEMED";
            }
            LocalDate today = LocalDate.now();
            for (PledgedItem item : pledgedItems) {
                if (item.getDueDate() != null && item.getDueDate().isBefore(today)) {
                    return "PENDING (OVERDUE)";
                }
            }
            return pledgedItems.isEmpty() ? "NO ACTIVE LOAN" : "PENDING";
        }
    }

    private static final Pattern HEX_UID_PATTERN =
        Pattern.compile("([0-9A-Fa-f]{2}(?:[\\s:\\-]?[0-9A-Fa-f]{2}){3,})");

    public static String normalizeUidDisplay(String rawUid) {
        if (rawUid == null) {
            return "";
        }
        String cleaned = rawUid.replaceAll("[\\x00-\\x1F\\x7F]", "").trim();
        if (cleaned.isEmpty()) {
            return "";
        }
        Matcher matcher = HEX_UID_PATTERN.matcher(cleaned);
        if (matcher.find()) {
            String hexOnly = matcher.group(1).replaceAll("[\\s:\\-]+", "").toUpperCase(Locale.ROOT);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < hexOnly.length(); i += 2) {
                if (i > 0) {
                    sb.append(' ');
                }
                sb.append(hexOnly, i, i + 2);
            }
            return sb.toString();
        }
        String upper = cleaned.toUpperCase(Locale.ROOT);
        if (upper.startsWith("CARD UID:")) {
            cleaned = cleaned.substring(9).trim();
        } else if (upper.startsWith("UID:")) {
            cleaned = cleaned.substring(4).trim();
        } else if (upper.startsWith("CARD:")) {
            cleaned = cleaned.substring(5).trim();
        }
        String hexOnly = canonicalUidKey(cleaned);
        if (hexOnly.matches("[0-9A-F]{8,}") && (hexOnly.length() % 2 == 0)) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < hexOnly.length(); i += 2) {
                if (i > 0) {
                    sb.append(' ');
                }
                sb.append(hexOnly, i, i + 2);
            }
            return sb.toString();
        }
        return cleaned.replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    public static String canonicalUidKey(String uid) {
        if (uid == null) {
            return "";
        }
        return uid.replaceAll("[\\x00-\\x1F\\x7F\\s:\\-]+", "").toUpperCase(Locale.ROOT);
    }

    private static final String UID_NORMALIZED_SQL =
        "REPLACE(REPLACE(REPLACE(UPPER(TRIM(card_uid)), ' ', ''), ':', ''), '-', '')";

    private static final String JOINED_UID_NORMALIZED_SQL =
        "REPLACE(REPLACE(REPLACE(UPPER(TRIM(r.card_uid)), ' ', ''), ':', ''), '-', '')";

    public void register(int customerId, String uid) throws SQLException {
        String displayUid = normalizeUidDisplay(uid);
        String uidKey = canonicalUidKey(displayUid);
        try (Connection c = DBconnection.getConnection()) {
            boolean hasStatus = hasColumn(c, "rfid_cards", "status");
            boolean hasReason = hasColumn(c, "rfid_cards", "status_reason");

            if (hasStatus) {
                String checkSql = "SELECT rfid_id FROM rfid_cards WHERE " + UID_NORMALIZED_SQL + " = ? LIMIT 1";
                try (PreparedStatement chk = c.prepareStatement(checkSql)) {
                    chk.setString(1, uidKey);
                    try (ResultSet rs = chk.executeQuery()) {
                        if (rs.next()) {
                            String updateSql = hasReason
                                ? "UPDATE rfid_cards SET customer_id = ?, card_uid = ?, status = 'ACTIVE', status_reason = NULL WHERE rfid_id = ?"
                                : "UPDATE rfid_cards SET customer_id = ?, card_uid = ?, status = 'ACTIVE' WHERE rfid_id = ?";
                            try (PreparedStatement upd = c.prepareStatement(updateSql)) {
                                upd.setInt(1, customerId);
                                upd.setString(2, displayUid);
                                upd.setInt(3, rs.getInt("rfid_id"));
                                upd.executeUpdate();
                            }
                            return;
                        }
                    }
                }
                String insertSql = "INSERT INTO rfid_cards(customer_id, card_uid, status) VALUES(?, ?, 'ACTIVE')";
                try (PreparedStatement p = c.prepareStatement(insertSql)) {
                    p.setInt(1, customerId);
                    p.setString(2, displayUid);
                    p.executeUpdate();
                }
            } else {
                String sql = "INSERT INTO rfid_cards(customer_id, card_uid) VALUES(?, ?)";
                try (PreparedStatement p = c.prepareStatement(sql)) {
                    p.setInt(1, customerId);
                    p.setString(2, displayUid);
                    p.executeUpdate();
                }
            }
        }
    }

    public void revoke(String uid) throws SQLException {
        String uidKey = canonicalUidKey(normalizeUidDisplay(uid));
        try (Connection c = DBconnection.getConnection()) {
            boolean hasStatus = hasColumn(c, "rfid_cards", "status");
            boolean hasReason = hasColumn(c, "rfid_cards", "status_reason");

            String sql;
            if (hasStatus && hasReason) {
                sql = "UPDATE rfid_cards SET status = 'DEACTIVATED', status_reason = 'DEACTIVATED BY OWNER' WHERE " + UID_NORMALIZED_SQL + " = ?";
            } else if (hasStatus) {
                sql = "UPDATE rfid_cards SET status = 'DEACTIVATED' WHERE " + UID_NORMALIZED_SQL + " = ?";
            } else {
                sql = "DELETE FROM rfid_cards WHERE " + UID_NORMALIZED_SQL + " = ?";
            }

            try (PreparedStatement p = c.prepareStatement(sql)) {
                p.setString(1, uidKey);
                int rows = p.executeUpdate();
                if (rows == 0) {
                    throw new SQLException("RFID UID not found!");
                }
            }
        }
    }

    public String findCustomer(String uid) throws SQLException {
        String uidKey = canonicalUidKey(normalizeUidDisplay(uid));
        try (Connection c = DBconnection.getConnection()) {
            boolean hasStatus = hasColumn(c, "rfid_cards", "status");
            String sql = hasStatus
                ? "SELECT c.customer_id, c.customer_name, c.phone, r.status " +
                  "FROM rfid_cards r " +
                  "JOIN customers c ON r.customer_id = c.customer_id " +
                  "WHERE " + JOINED_UID_NORMALIZED_SQL + " = ?"
                : "SELECT c.customer_id, c.customer_name, c.phone " +
                  "FROM rfid_cards r " +
                  "JOIN customers c ON r.customer_id = c.customer_id " +
                  "WHERE " + JOINED_UID_NORMALIZED_SQL + " = ?";

            try (PreparedStatement p = c.prepareStatement(sql)) {
                p.setString(1, uidKey);
                try (ResultSet r = p.executeQuery()) {
                    if (r.next()) {
                        String details = "Customer ID: " + r.getInt("customer_id")
                            + "\nName: " + r.getString("customer_name")
                            + "\nPhone: " + r.getString("phone");
                        if (hasStatus) {
                            details += "\nRFID Status: " + r.getString("status");
                        }
                        return details;
                    }
                }
            }
        }
        return "Unknown RFID card.";
    }

    /**
     * Verifies an RFID UID against rfid_cards (normalizing spaces/case/hex format),
     * and always loads customer, pledged items, and payment history for registered cards
     * (both ACTIVE and DEACTIVATED). Never creates customers, loans, or payments automatically.
     */
    public RFIDVerificationResult verifyCard(String rawUid) throws SQLException {
        String displayUid = normalizeUidDisplay(rawUid);
        String uidKey = canonicalUidKey(displayUid);
        if (uidKey.isEmpty()) {
            return RFIDVerificationResult.denied("");
        }

        try (Connection c = DBconnection.getConnection()) {
            CardRecord card = findCardByUidKey(c, uidKey);
            if (card == null) {
                return RFIDVerificationResult.denied(displayUid);
            }

            Customer customer = fetchCustomer(c, card.customerId);
            if (customer == null) {
                return RFIDVerificationResult.denied(displayUid);
            }

            List<PledgedItem> items = fetchPledgedItems(c, card.customerId);
            List<Payment> paymentHistory = fetchPayments(c, card.customerId);
            String resolvedUid = card.cardUid != null && !card.cardUid.isBlank()
                ? normalizeUidDisplay(card.cardUid)
                : displayUid;

            if (!"ACTIVE".equalsIgnoreCase(card.status)) {
                String reason = (card.statusReason != null && !card.statusReason.isBlank())
                    ? card.statusReason
                    : "RFID DEACTIVATED";
                return RFIDVerificationResult.deactivated(
                    resolvedUid, customer, card.status, reason, items, paymentHistory
                );
            }

            return RFIDVerificationResult.verified(resolvedUid, customer, items, paymentHistory);
        }
    }

    private static class CardRecord {
        final int customerId;
        final String cardUid;
        final String status;
        final String statusReason;

        CardRecord(int customerId, String cardUid, String status, String statusReason) {
            this.customerId = customerId;
            this.cardUid = cardUid;
            this.status = status;
            this.statusReason = statusReason;
        }
    }

    private CardRecord findCardByUidKey(Connection c, String uidKey) throws SQLException {
        boolean hasStatus = hasColumn(c, "rfid_cards", "status");
        boolean hasReason = hasColumn(c, "rfid_cards", "status_reason");

        String sql;
        if (hasStatus && hasReason) {
            sql = "SELECT customer_id, card_uid, status, status_reason FROM rfid_cards WHERE " + UID_NORMALIZED_SQL + " = ? LIMIT 1";
        } else if (hasStatus) {
            sql = "SELECT customer_id, card_uid, status FROM rfid_cards WHERE " + UID_NORMALIZED_SQL + " = ? LIMIT 1";
        } else {
            sql = "SELECT customer_id, card_uid FROM rfid_cards WHERE " + UID_NORMALIZED_SQL + " = ? LIMIT 1";
        }

        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, uidKey);
            try (ResultSet r = p.executeQuery()) {
                if (r.next()) {
                    String status = hasStatus ? r.getString("status") : "ACTIVE";
                    if (status == null || status.isBlank()) {
                        status = "ACTIVE";
                    }
                    String reason = hasReason ? r.getString("status_reason") : null;
                    return new CardRecord(
                        r.getInt("customer_id"),
                        r.getString("card_uid"),
                        status.trim().toUpperCase(Locale.ROOT),
                        reason
                    );
                }
            }
        }
        return null;
    }

    private Customer fetchCustomer(Connection c, int customerId) throws SQLException {
        String sql = "SELECT customer_id, customer_name, phone, address " +
                     "FROM customers WHERE customer_id = ?";
        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setInt(1, customerId);
            try (ResultSet r = p.executeQuery()) {
                if (r.next()) {
                    return new Customer(
                        r.getInt("customer_id"),
                        r.getString("customer_name"),
                        r.getString("phone"),
                        r.getString("address")
                    );
                }
            }
        }
        return null;
    }

    private List<PledgedItem> fetchPledgedItems(Connection c, int customerId) throws SQLException {
        List<PledgedItem> items = new ArrayList<>();
        boolean hasPurity = hasColumn(c, "pledged_items", "gold_purity");
        boolean hasRate = hasColumn(c, "pledged_items", "gold_rate_per_gram");
        boolean hasEstimated = hasColumn(c, "pledged_items", "estimated_gold_value");
        boolean hasStatus = hasColumn(c, "pledged_items", "status");

        String sql = "SELECT item_id, customer_id, item_type, item_description, " +
                     "weight, loan_amount, pledge_date, due_date" +
                     (hasPurity ? ", gold_purity" : "") +
                     (hasRate ? ", gold_rate_per_gram" : "") +
                     (hasEstimated ? ", estimated_gold_value" : "") +
                     (hasStatus ? ", status" : "") +
                     " FROM pledged_items WHERE customer_id = ? " +
                     "ORDER BY pledge_date DESC, item_id DESC";

        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setInt(1, customerId);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    java.sql.Date pledgeSqlDate = r.getDate("pledge_date");
                    java.sql.Date dueSqlDate = r.getDate("due_date");

                    Integer purity = null;
                    if (hasPurity) {
                        int val = r.getInt("gold_purity");
                        if (!r.wasNull()) {
                            purity = val;
                        }
                    }
                    BigDecimal rate = hasRate ? r.getBigDecimal("gold_rate_per_gram") : null;
                    BigDecimal estimated = hasEstimated ? r.getBigDecimal("estimated_gold_value") : null;
                    String itemStatus = hasStatus ? r.getString("status") : "PLEDGED";
                    if (itemStatus == null || itemStatus.isBlank()) {
                        itemStatus = "PLEDGED";
                    }

                    items.add(new PledgedItem(
                        r.getInt("item_id"),
                        r.getInt("customer_id"),
                        r.getString("item_type"),
                        r.getString("item_description"),
                        r.getBigDecimal("weight"),
                        r.getBigDecimal("loan_amount"),
                        pledgeSqlDate != null ? pledgeSqlDate.toLocalDate() : null,
                        dueSqlDate != null ? dueSqlDate.toLocalDate() : null,
                        purity,
                        rate,
                        estimated,
                        itemStatus.trim().toUpperCase(Locale.ROOT)
                    ));
                }
            }
        }
        return items;
    }

    private List<Payment> fetchPayments(Connection c, int customerId) throws SQLException {
        List<Payment> history = new ArrayList<>();
        boolean hasItemId = hasColumn(c, "payments", "item_id");
        boolean hasCustomerId = hasColumn(c, "payments", "customer_id");

        String sql;
        if (hasItemId && !hasCustomerId) {
            sql = "SELECT pi.customer_id, pay.payment_amount, pay.payment_date, pay.payment_type " +
                  "FROM payments pay " +
                  "JOIN pledged_items pi ON pay.item_id = pi.item_id " +
                  "JOIN customers c ON pi.customer_id = c.customer_id " +
                  "WHERE c.customer_id = ? " +
                  "ORDER BY pay.payment_date DESC";
        } else {
            sql = "SELECT customer_id, payment_amount, payment_date, payment_type " +
                  "FROM payments WHERE customer_id = ? " +
                  "ORDER BY payment_date DESC";
        }

        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setInt(1, customerId);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    java.sql.Date paymentSqlDate = r.getDate("payment_date");
                    history.add(new Payment(
                        r.getInt("customer_id"),
                        r.getBigDecimal("payment_amount"),
                        paymentSqlDate != null ? paymentSqlDate.toLocalDate() : null,
                        r.getString("payment_type")
                    ));
                }
            }
        }
        return history;
    }

    public static class RFIDScanLog {
        private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        private final int scanId;
        private final String rfidUid;
        private final String customerName;
        private final String phone;
        private final String address;
        private final String accessStatus;
        private final LocalDateTime scanDatetime;

        public RFIDScanLog(int scanId,
                           String rfidUid,
                           String customerName,
                           String phone,
                           String address,
                           String accessStatus,
                           LocalDateTime scanDatetime) {
            this.scanId = scanId;
            this.rfidUid = rfidUid;
            this.customerName = customerName;
            this.phone = phone;
            this.address = address;
            this.accessStatus = accessStatus;
            this.scanDatetime = scanDatetime;
        }

        public int getScanId() { return scanId; }
        public String getRfidUid() { return rfidUid; }
        public String getCardUid() { return rfidUid; }
        public String getCustomerName() { return customerName; }
        public String getPhone() { return phone; }
        public String getAddress() { return address; }
        public String getAccessStatus() { return accessStatus; }
        public String getScanStatus() { return accessStatus; }
        public LocalDateTime getScanDatetime() { return scanDatetime; }
        public LocalDateTime getScanTime() { return scanDatetime; }
        public String getScanTimeFormatted() {
            return scanDatetime != null ? scanDatetime.format(TIME_FMT) : "";
        }
    }

    private void ensureScanHistoryTable(Connection conn) throws SQLException {
        String ddl = "CREATE TABLE IF NOT EXISTS scan_history (" +
                     "scan_id INT NOT NULL AUTO_INCREMENT, " +
                     "rfid_uid VARCHAR(50) NOT NULL, " +
                     "customer_name VARCHAR(100) NULL, " +
                     "phone VARCHAR(30) NULL, " +
                     "address VARCHAR(255) NULL, " +
                     "access_status VARCHAR(20) NOT NULL, " +
                     "scan_datetime TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                     "PRIMARY KEY (scan_id))";
        try (Statement st = conn.createStatement()) {
            st.execute(ddl);
        }
    }

    public void logScan(RFIDVerificationResult result) throws SQLException {
        if (result == null) {
            return;
        }
        String uid = normalizeUidDisplay(result.getUid());
        if (uid.isEmpty()) {
            return;
        }
        boolean verified = result.isVerified() && result.getCustomer() != null;
        String status = verified ? "VERIFIED" : "DENIED";
        Customer c = verified ? result.getCustomer() : null;

        String sql = "INSERT INTO scan_history " +
                     "(rfid_uid, customer_name, phone, address, access_status) " +
                     "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = DBconnection.getConnection()) {
            ensureScanHistoryTable(conn);
            try (PreparedStatement p = conn.prepareStatement(sql)) {
                p.setString(1, uid);
                if (c != null) {
                    p.setString(2, c.getCustomerName());
                    p.setString(3, c.getPhone());
                    p.setString(4, c.getAddress());
                } else {
                    p.setNull(2, Types.VARCHAR);
                    p.setNull(3, Types.VARCHAR);
                    p.setNull(4, Types.VARCHAR);
                }
                p.setString(5, status);
                p.executeUpdate();
            }
        }
    }

    public List<RFIDScanLog> getScanLogs() throws SQLException {
        List<RFIDScanLog> logs = new ArrayList<>();
        String sql = "SELECT scan_id, rfid_uid, customer_name, phone, address, " +
                     "access_status, scan_datetime " +
                     "FROM scan_history " +
                     "ORDER BY scan_datetime DESC, scan_id DESC";

        try (Connection conn = DBconnection.getConnection()) {
            ensureScanHistoryTable(conn);
            try (PreparedStatement p = conn.prepareStatement(sql);
                 ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    Timestamp ts = r.getTimestamp("scan_datetime");
                    logs.add(new RFIDScanLog(
                        r.getInt("scan_id"),
                        r.getString("rfid_uid"),
                        r.getString("customer_name"),
                        r.getString("phone"),
                        r.getString("address"),
                        r.getString("access_status"),
                        ts != null ? ts.toLocalDateTime() : null
                    ));
                }
            }
        }
        return logs;
    }

    private boolean hasColumn(Connection c, String tableName, String columnName) throws SQLException {
        DatabaseMetaData meta = c.getMetaData();
        try (ResultSet rs = meta.getColumns(c.getCatalog(), null, tableName, columnName)) {
            return rs.next();
        }
    }
}
