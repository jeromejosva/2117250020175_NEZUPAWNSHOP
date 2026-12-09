

import java.sql.Connection;

public class DBtest {
    public static void main(String[] args) {
        try (Connection con = DBconnection.getConnection()) {
            System.out.println("NEZU connected to database: " + con.getCatalog());
        } catch (Exception e) {
            System.out.println("Database connection failed.");
            e.printStackTrace();
        }
    }
}
