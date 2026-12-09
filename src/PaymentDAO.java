
import java.sql.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class PaymentDAO {

    private CustomerDAO customerDAO = new CustomerDAO();

    // GET ALL PAYMENTS
    public List<Payment> getAll() throws SQLException {

        List<Payment> list = new ArrayList<>();

        String sql = "SELECT customer_id, payment_amount, " +
            "payment_date, payment_type FROM payments " +
            "ORDER BY payment_date DESC";

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            while (r.next()) {
                list.add(mapRow(r));
            }
        }

        return list;
    }

    // MAP DATABASE ROW
    private Payment mapRow(ResultSet r) throws SQLException {

        return new Payment(
            r.getInt("customer_id"),
            r.getBigDecimal("payment_amount"),
            r.getDate("payment_date").toLocalDate(),
            r.getString("payment_type")
        );
    }

    // ADD PAYMENT
    public void add(int customerId, BigDecimal amount,
                    LocalDate date, String type) throws SQLException {

        validate(customerId, amount, date, type);

        if (!customerDAO.exists(customerId)) {
            throw new SQLException("Customer ID not found!");
        }

        String sql = "INSERT INTO payments " +
            "(customer_id, payment_amount, payment_date, payment_type) " +
            "VALUES (?, ?, ?, ?)";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, customerId);
            p.setBigDecimal(2, amount);
            p.setDate(3, java.sql.Date.valueOf(date));
            p.setString(4, type);

            p.executeUpdate();
        }
    }

    // UPDATE PAYMENT
    public void update(Payment old, int customerId,
                       BigDecimal amount, LocalDate date,
                       String type) throws SQLException {

        if (old == null) {
            throw new SQLException("Select a payment first!");
        }

        validate(customerId, amount, date, type);

        if (!customerDAO.exists(customerId)) {
            throw new SQLException("Customer ID not found!");
        }

        String sql = "UPDATE payments SET customer_id=?, " +
            "payment_amount=?, payment_date=?, payment_type=? " +
            "WHERE customer_id=? AND payment_amount=? " +
            "AND payment_date=? AND payment_type=? LIMIT 1";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, customerId);
            p.setBigDecimal(2, amount);
            p.setDate(3, java.sql.Date.valueOf(date));
            p.setString(4, type);

            p.setInt(5, old.getCustomerId());
            p.setBigDecimal(6, old.getAmount());
            p.setDate(7, java.sql.Date.valueOf(old.getDate()));
            p.setString(8, old.getType());

            int rows = p.executeUpdate();

            if (rows == 0) {
                throw new SQLException("Payment not found!");
            }
        }
    }

    // DELETE PAYMENT
    public void delete(Payment payment) throws SQLException {

        if (payment == null) {
            throw new SQLException("Select a payment first!");
        }

        String sql = "DELETE FROM payments WHERE customer_id=? " +
            "AND payment_amount=? AND payment_date=? " +
            "AND payment_type=? LIMIT 1";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, payment.getCustomerId());
            p.setBigDecimal(2, payment.getAmount());
            p.setDate(3, java.sql.Date.valueOf(payment.getDate()));
            p.setString(4, payment.getType());

            int rows = p.executeUpdate();

            if (rows == 0) {
                throw new SQLException("Payment not found!");
            }
        }
    }

    // SEARCH PAYMENT
    public List<Payment> search(String keyword) throws SQLException {

        List<Payment> list = new ArrayList<>();

        String sql = "SELECT customer_id, payment_amount, " +
            "payment_date, payment_type FROM payments " +
            "WHERE CAST(customer_id AS CHAR) LIKE ? " +
            "OR payment_type LIKE ? " +
            "OR CAST(payment_amount AS CHAR) LIKE ? " +
            "OR CAST(payment_date AS CHAR) LIKE ? " +
            "ORDER BY payment_date DESC";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            String value = "%" + keyword.trim() + "%";

            for (int i = 1; i <= 4; i++) {
                p.setString(i, value);
            }

            try (ResultSet r = p.executeQuery()) {

                while (r.next()) {
                    list.add(mapRow(r));
                }
            }
        }

        return list;
    }

    // VALIDATION
    private void validate(int customerId, BigDecimal amount,
                          LocalDate date, String type) {

        if (customerId <= 0) {
            throw new IllegalArgumentException(
                "Enter a valid Customer ID."
            );
        }

        if (amount == null ||
            amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalArgumentException(
                "Payment amount must be greater than zero."
            );
        }

        if (date == null) {
            throw new IllegalArgumentException(
                "Choose payment date."
            );
        }

        if (!"Interest".equals(type) &&
            !"Principal".equals(type)) {

            throw new IllegalArgumentException(
                "Choose Interest or Principal."
            );
        }
    }
}
