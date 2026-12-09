import java.sql.*;

public class Report {

    public String getSummary() throws SQLException {
        String sql = """
            SELECT
            (SELECT COUNT(*) FROM customers) AS customers,
            (SELECT COUNT(*) FROM pledged_items) AS items,
            (SELECT COALESCE(SUM(loan_amount),0) FROM pledged_items) AS loans,
            (SELECT COALESCE(SUM(payment_amount),0) FROM payments) AS payments
            """;

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            r.next();
            return "Total Customers: " + r.getInt("customers")
                + "\nTotal Pledged Items: " + r.getInt("items")
                + "\nTotal Loan Value: ₹" + r.getBigDecimal("loans")
                + "\nTotal Payments Received: ₹" + r.getBigDecimal("payments");
        }
    }
}
