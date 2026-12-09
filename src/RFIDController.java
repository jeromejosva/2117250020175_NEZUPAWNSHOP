import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

import java.sql.SQLException;

public class RFIDController {

    @FXML
    private TextField customerIdField;

    @FXML
    private TextField uidField;

    @FXML
    private TextField searchUidField;

    @FXML
    private Label resultLabel;

    private RFIDServices rfidService = new RFIDServices();

    @FXML
    private void handleRegister() {

        try {
            int customerId = Integer.parseInt(
                customerIdField.getText().trim()
            );

            String uid = uidField.getText().trim();

            if (uid.isEmpty()) {
                showAlert("Please enter RFID UID.");
                return;
            }

            rfidService.register(customerId, uid);

            showAlert("RFID card registered successfully!");

            customerIdField.clear();
            uidField.clear();

        } catch (NumberFormatException e) {
            showAlert("Please enter a valid Customer ID.");

        } catch (SQLException e) {
            showAlert("Database Error: " + e.getMessage());
        }
    }

    @FXML
    private void handleFind() {

        try {
            String uid = searchUidField.getText().trim();

            if (uid.isEmpty()) {
                showAlert("Please enter RFID UID.");
                return;
            }

            String result = rfidService.findCustomer(uid);

            resultLabel.setText(result);

        } catch (SQLException e) {
            showAlert("Database Error: " + e.getMessage());
        }
    }

    private void showAlert(String message) {

        Alert alert = new Alert(Alert.AlertType.INFORMATION);

        alert.setTitle("RFID Management");
        alert.setHeaderText(null);
        alert.setContentText(message);

        alert.showAndWait();
    }
}
