
import java.sql.*;

public class DashboardService {

    public int count(String table) throws SQLException {

        if (!table.equals("customers") &&
            !table.equals("pledged_items") &&
            !table.equals("payments"))
            throw new IllegalArgumentException("Invalid table");

        String sql = "SELECT COUNT(*) FROM " + table;

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            r.next();
            return r.getInt(1);
        }
    }

    public double total(String table, String column)
            throws SQLException {

        if (!table.equals("pledged_items") &&
            !table.equals("payments"))
            throw new IllegalArgumentException("Invalid table");

        if (!column.equals("loan_amount") &&
            !column.equals("payment_amount"))
            throw new IllegalArgumentException("Invalid column");

        String sql = "SELECT COALESCE(SUM(" + column + "),0) FROM " + table;

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            r.next();
            return r.getDouble(1);
        }
    }

    // 1. OVERDUE LOANS
    public int overdueLoans() throws SQLException {

        String sql = "SELECT COUNT(*) FROM pledged_items " +
                     "WHERE due_date < CURDATE()";

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            r.next();
            return r.getInt(1);
        }
    }

    // 2. UPCOMING LOANS - NEXT 7 DAYS
    public int upcomingLoans() throws SQLException {

        String sql = "SELECT COUNT(*) FROM pledged_items " +
                     "WHERE due_date BETWEEN CURDATE() " +
                     "AND DATE_ADD(CURDATE(), INTERVAL 7 DAY)";

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            r.next();
            return r.getInt(1);
        }
    }

    // 3. HIGH RISK LOANS - 70% OR ABOVE
    public int highRiskLoans() throws SQLException {

        String sql = "SELECT COUNT(*) FROM pledged_items " +
                     "WHERE estimated_gold_value > 0 " +
                     "AND loan_amount / estimated_gold_value >= 0.70";

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            r.next();
            return r.getInt(1);
        }
    }

    // 4. TODAY'S COLLECTION
    public double todayCollection() throws SQLException {

        String sql = "SELECT COALESCE(SUM(payment_amount),0) " +
                     "FROM payments WHERE payment_date = CURDATE()";

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            r.next();
            return r.getDouble(1);
        }
    }
}
