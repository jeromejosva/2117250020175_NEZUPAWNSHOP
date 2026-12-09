
import java.sql.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class PledgedITemDAO {

    public List<PledgedItem> getAll() throws SQLException {
        List<PledgedItem> list = new ArrayList<>();

        String sql = "SELECT * FROM pledged_items ORDER BY item_id DESC";

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            while (r.next()) {
                list.add(mapRow(r));
            }
        }
        return list;
    }

    private PledgedItem mapRow(ResultSet r) throws SQLException {
        java.sql.Date pledgeSqlDate = r.getDate("pledge_date");
        java.sql.Date dueSqlDate = r.getDate("due_date");
        int purityVal = r.getInt("gold_purity");
        Integer purity = r.wasNull() ? null : purityVal;
        BigDecimal rate = r.getBigDecimal("gold_rate_per_gram");
        BigDecimal estimated = r.getBigDecimal("estimated_gold_value");
        String status = "PLEDGED";
        try {
            String dbStatus = r.getString("status");
            if (dbStatus != null && !dbStatus.isBlank()) {
                status = dbStatus;
            }
        } catch (SQLException ignored) {
        }
        return new PledgedItem(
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
            status
        );
    }

    public void add(int customerId, String type, String description,
                    BigDecimal weight, BigDecimal loan, LocalDate date)
                    throws SQLException {

        validate(type, description, weight, loan, date);

        String sql = "INSERT INTO pledged_items " +
            "(customer_id,item_type,item_description,weight,loan_amount,pledge_date) " +
            "VALUES(?,?,?,?,?,?)";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, customerId);
            p.setString(2, type);
            p.setString(3, description);
            p.setBigDecimal(4, weight);
            p.setBigDecimal(5, loan);
            p.setDate(6, java.sql.Date.valueOf(date));

            p.executeUpdate();
        }
    }

    public void update(int itemId, int customerId, String type,
                       String description, BigDecimal weight,
                       BigDecimal loan, LocalDate date)
                       throws SQLException {

        validate(type, description, weight, loan, date);

        String sql = "UPDATE pledged_items SET customer_id=?, item_type=?, " +
            "item_description=?, weight=?, loan_amount=?, pledge_date=? " +
            "WHERE item_id=?";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, customerId);
            p.setString(2, type);
            p.setString(3, description);
            p.setBigDecimal(4, weight);
            p.setBigDecimal(5, loan);
            p.setDate(6, java.sql.Date.valueOf(date));
            p.setInt(7, itemId);

            if (p.executeUpdate() == 0) {
                throw new SQLException("Pledged Item ID not found!");
            }
        }
    }

    public void delete(int itemId) throws SQLException {
        String sql = "DELETE FROM pledged_items WHERE item_id=?";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, itemId);

            if (p.executeUpdate() == 0) {
                throw new SQLException("Pledged Item ID not found!");
            }
        }
    }

    public List<PledgedItem> search(String keyword) throws SQLException {
        List<PledgedItem> list = new ArrayList<>();

        String sql = "SELECT * FROM pledged_items " +
            "WHERE item_type LIKE ? OR item_description LIKE ? " +
            "OR CAST(customer_id AS CHAR) LIKE ? " +
            "OR CAST(item_id AS CHAR) LIKE ? " +
            "ORDER BY item_id DESC";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            String value = "%" + keyword.trim() + "%";

            p.setString(1, value);
            p.setString(2, value);
            p.setString(3, value);
            p.setString(4, value);

            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    list.add(mapRow(r));
                }
            }
        }
        return list;
    }

    private void validate(String type, String description,
                          BigDecimal weight, BigDecimal loan,
                          LocalDate date) {

        if (!"Gold".equals(type) && !"Silver".equals(type)) {
            throw new IllegalArgumentException("Choose Gold or Silver.");
        }

        if (description == null || description.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter item description.");
        }

        if (weight == null || weight.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Weight must be greater than zero.");
        }

        if (loan == null || loan.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Loan amount must be greater than zero.");
        }

        if (date == null) {
            throw new IllegalArgumentException("Choose pledge date.");
        }
    }
}
