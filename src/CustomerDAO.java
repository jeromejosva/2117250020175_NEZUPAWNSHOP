
import java.sql.*;
import java.util.*;

public class CustomerDAO {

    public List<Customer> getAll() throws SQLException {

        List<Customer> list = new ArrayList<>();

        String sql = "SELECT * FROM customers ORDER BY customer_id DESC";

        try (Connection c = DBconnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {

            while (r.next()) {
                list.add(new Customer(
                    r.getInt("customer_id"),
                    r.getString("customer_name"),
                    r.getString("phone"),
                    r.getString("address")
                ));
            }
        }

        return list;
    }

    public void add(int id, String name, String phone,
                    String address) throws SQLException {

        String sql = "INSERT INTO customers " +
            "(customer_id, customer_name, phone, address) " +
            "VALUES (?, ?, ?, ?)";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, id);
            p.setString(2, name);
            p.setString(3, phone);
            p.setString(4, address);

            p.executeUpdate();
        }
    }

    public void update(int id, String name, String phone,
                       String address) throws SQLException {

        String sql = "UPDATE customers SET customer_name=?, " +
            "phone=?, address=? WHERE customer_id=?";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setString(1, name);
            p.setString(2, phone);
            p.setString(3, address);
            p.setInt(4, id);

            p.executeUpdate();
        }
    }

    public void delete(int id) throws SQLException {

        String sql = "DELETE FROM customers WHERE customer_id=?";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, id);

            int rows = p.executeUpdate();

            if (rows == 0) {
                throw new SQLException("Customer ID not found!");
            }
        }
    }

    public List<Customer> search(String keyword) throws SQLException {

        List<Customer> list = new ArrayList<>();

        String sql = "SELECT * FROM customers " +
            "WHERE customer_name LIKE ? OR phone LIKE ?";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setString(1, "%" + keyword + "%");
            p.setString(2, "%" + keyword + "%");

            try (ResultSet r = p.executeQuery()) {

                while (r.next()) {
                    list.add(new Customer(
                        r.getInt("customer_id"),
                        r.getString("customer_name"),
                        r.getString("phone"),
                        r.getString("address")
                    ));
                }
            }
        }

        return list;
    }

    // CHECK CUSTOMER ID
    public boolean exists(int customerId) throws SQLException {

        String sql = "SELECT COUNT(*) FROM customers WHERE customer_id=?";

        try (Connection c = DBconnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, customerId);

            try (ResultSet r = p.executeQuery()) {

                if (r.next()) {
                    return r.getInt(1) > 0;
                }
            }
        }

        return false;
    }
}
