import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PawnShopApp extends Application {

    private BorderPane root;
    private VBox content;
    private Label title;

    private final CustomerDAO customers = new CustomerDAO();
    private final PledgedITemDAO pledges = new PledgedITemDAO();
    private final PaymentDAO payments = new PaymentDAO();
    private final DashboardService dashboard = new DashboardService();
    private final RFIDServices rfid = new RFIDServices();
    private final Report reports = new Report();

    private final String GOLD = "#D6B779";

    private SerialRFIDReader serialReader;
    private final ExecutorService scanExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RFID-Verification-Queue");
        t.setDaemon(true);
        return t;
    });
    private boolean serialConnected = false;
    private String serialStatusText = "Disconnected";
    private RFIDServices.RFIDVerificationResult latestScanResult = null;

    // Live Dashboard UI references (updated immediately when on Dashboard)
    private Label dashboardSerialStatusLabel;
    private Button dashboardConnectButton;
    private ComboBox<String> dashboardPortSelector;
    private VBox rfidVerificationBox;

    // Live RFID Access History state (updated automatically on scan)
    private final ObservableList<RFIDServices.RFIDScanLog> scanHistoryMasterList =
            FXCollections.observableArrayList();
    private Label historyTotalLabel;
    private Label historyVerifiedLabel;
    private Label historyDeniedLabel;

    @Override
    public void start(Stage stage) {
        root = new BorderPane();
        root.setStyle("-fx-background-color:#F4F6F9;");

        VBox sidebar = new VBox(12);
        sidebar.setPadding(new Insets(25));
        sidebar.setPrefWidth(210);
        sidebar.setStyle("-fx-background-color:#172033;");

        Label logo = new Label("NEZU");
        logo.setStyle(
                "-fx-text-fill:#D6B779;" +
                "-fx-font-size:28px;" +
                "-fx-font-weight:bold;");
        sidebar.getChildren().add(logo);

        addMenu(sidebar, "Dashboard", this::showDashboard);
        addMenu(sidebar, "Customers", this::showCustomers);
        addMenu(sidebar, "Pledged Assets", this::showPledges);
        addMenu(sidebar, "Payments", this::showPayments);
        addMenu(sidebar, "Asset Inventory", this::showPledges);
        addMenu(sidebar, "RFID Management", this::showRFID);
        addMenu(sidebar, "RFID Access History", this::showRFIDHistory);
        addMenu(sidebar, "Reports", this::showReports);

        title = new Label("Dashboard");
        title.setStyle("-fx-font-size:24px;-fx-font-weight:bold;");

        HBox top = new HBox(title);
        top.setPadding(new Insets(20));
        top.setStyle("-fx-background-color:white;");

        content = new VBox(15);
        content.setPadding(new Insets(25));

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background:#F4F6F9;");

        root.setLeft(sidebar);
        root.setTop(top);
        root.setCenter(scroll);

        initSerialReader();
        loadScanHistoryAsync();
        showDashboard();

        stage.setTitle("NEZU Pawn Shop");
        stage.setScene(new Scene(root, 1180, 820));
        stage.show();
    }

    @Override
    public void stop() {
        scanExecutor.shutdownNow();
        if (serialReader != null) {
            serialReader.disconnect();
        }
    }

    private void initSerialReader() {
        serialReader = new SerialRFIDReader(
                this::handleIncomingRfidUid,
                this::handleSerialStatusChange);

        if (!SerialRFIDReader.isLibraryAvailable()) {
            serialStatusText = "Disconnected: jSerialComm JAR missing — add jSerialComm-2.11.4.jar to Build Path";
            return;
        }

        String likelyPort = SerialRFIDReader.findLikelyEsp32Port();
        if (likelyPort != null) {
            serialReader.connect(likelyPort);
        } else {
            serialStatusText = "Disconnected: No ESP32 serial port detected";
        }
    }

    private void handleSerialStatusChange(boolean connected, String statusText) {
        this.serialConnected = connected;
        this.serialStatusText = statusText;
        updateDashboardSerialControls();
    }

    private void updateDashboardSerialControls() {
        if (dashboardSerialStatusLabel != null) {
            dashboardSerialStatusLabel.setText(serialStatusText);
            dashboardSerialStatusLabel.setStyle(
                    "-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:" +
                    (serialConnected ? "#15803D;" : "#B91C1C;"));
        }
        if (dashboardConnectButton != null) {
            dashboardConnectButton.setText(serialConnected ? "Disconnect" : "Connect");
        }
    }

    private void handleIncomingRfidUid(String uid) {
        System.out.println("[NEZU RFID] Scanned UID received: '" + uid + "'");
        scanExecutor.submit(() -> {
            try {
                RFIDServices.RFIDVerificationResult result = rfid.verifyCard(uid);
                boolean sent = false;
                if (serialReader != null) {
                    sent = serialReader.sendVerificationResult(result.isVerified());
                }
                System.out.println(
                        "[NEZU RFID] Verify result -> registered=" + result.isRegistered()
                                + ", verified=" + result.isVerified()
                                + ", status=" + result.getCardStatus()
                                + ", sentToESP32=" + (result.isVerified() ? "VERIFIED" : "DENIED")
                                + " (ok=" + sent + ")");

                List<RFIDServices.RFIDScanLog> updatedLogs = null;
                try {
                    rfid.logScan(result);
                    updatedLogs = rfid.getScanLogs();
                } catch (SQLException logEx) {
                    Platform.runLater(() -> error(logEx));
                }

                final List<RFIDServices.RFIDScanLog> logsForUi = updatedLogs;
                Platform.runLater(() -> {
                    latestScanResult = result;
                    renderRfidVerificationPanel();
                    if (logsForUi != null) {
                        updateScanHistoryState(logsForUi);
                    }
                });
            } catch (SQLException e) {
                if (serialReader != null) {
                    serialReader.sendVerificationResult(false);
                }
                Platform.runLater(() -> error(e));
            }
        });
    }

    private void addMenu(VBox sidebar, String name, Runnable action) {
        Button button = new Button(name);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setStyle(
                "-fx-background-color:transparent;" +
                "-fx-text-fill:white;" +
                "-fx-font-size:14px;" +
                "-fx-padding:12;");
        button.setOnAction(e -> action.run());
        sidebar.getChildren().add(button);
    }

    private void page(String name) {
        title.setText(name);
        content.getChildren().clear();
        dashboardSerialStatusLabel = null;
        dashboardConnectButton = null;
        dashboardPortSelector = null;
        rfidVerificationBox = null;
        historyTotalLabel = null;
        historyVerifiedLabel = null;
        historyDeniedLabel = null;
    }

    private Label heading(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        return label;
    }

    private TextField field(String prompt) {
        TextField f = new TextField();
        f.setPromptText(prompt);
        f.setPrefWidth(180);
        return f;
    }

    private Button actionButton(String text, Runnable action) {
        Button b = new Button(text);
        b.setStyle(
                "-fx-background-color:" + GOLD + ";" +
                "-fx-text-fill:#172033;" +
                "-fx-font-weight:bold;" +
                "-fx-padding:9 18;");
        b.setOnAction(e -> action.run());
        return b;
    }

    private void error(Exception e) {
        String message = e.getMessage();
        if (e instanceof SQLException &&
                "23000".equals(((SQLException) e).getSQLState())) {
            message = "This record is linked to another record. Delete its related records first.";
        }
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("NEZU Error");
        alert.setHeaderText("Operation failed");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private boolean confirmDelete(String record) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Confirm Delete");
        alert.setHeaderText("Delete " + record + "?");
        alert.setContentText("Are you sure you want to delete this record?");
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private <T> TableColumn<T, Object> column(String title, String property) {
        TableColumn<T, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(property));
        c.setPrefWidth(125);
        return c;
    }

    // DASHBOARD
    private void showDashboard() {
        page("Dashboard");

        try {
            VBox card1 = dashboardCard(
                    "Total Customers",
                    String.valueOf(dashboard.count("customers")));
            VBox card2 = dashboardCard(
                    "Pledged Items",
                    String.valueOf(dashboard.count("pledged_items")));
            VBox card3 = dashboardCard(
                    "Total Payments",
                    String.valueOf(dashboard.count("payments")));
            VBox card4 = dashboardCard(
                    "Total Loan Amount",
                    "₹ " + dashboard.total("pledged_items", "loan_amount"));

            HBox cards = new HBox(15, card1, card2, card3, card4);

            // ESP32 Serial Connection Bar
            dashboardPortSelector = new ComboBox<>();
            dashboardPortSelector.setPromptText("Select ESP32 COM Port");
            dashboardPortSelector.setPrefWidth(260);
            refreshPortList();

            Button refreshPortsBtn = actionButton("Refresh Ports", this::refreshPortList);

            dashboardConnectButton = actionButton(
                    serialConnected ? "Disconnect" : "Connect",
                    () -> {
                        if (serialReader.isConnected()) {
                            serialReader.disconnect();
                        } else {
                            String selected = dashboardPortSelector.getValue();
                            if (selected == null || selected.isBlank()) {
                                selected = SerialRFIDReader.findLikelyEsp32Port();
                                if (selected != null) {
                                    dashboardPortSelector.setValue(selected);
                                }
                            }
                            serialReader.connect(selected);
                        }
                    });

            Button clearScanBtn = actionButton("Clear Scan", () -> {
                latestScanResult = null;
                serialReader.resetDebounce();
                renderRfidVerificationPanel();
            });

            dashboardSerialStatusLabel = new Label();
            updateDashboardSerialControls();

            HBox serialControls = new HBox(
                    10,
                    new Label("ESP32 Scanner:"),
                    dashboardPortSelector,
                    refreshPortsBtn,
                    dashboardConnectButton,
                    clearScanBtn);
            serialControls.setAlignment(Pos.CENTER_LEFT);

            VBox scannerBar = new VBox(8, serialControls, dashboardSerialStatusLabel);
            scannerBar.setPadding(new Insets(15));
            scannerBar.setStyle("-fx-background-color:white;-fx-background-radius:10;");

            rfidVerificationBox = new VBox(14);
            rfidVerificationBox.setPadding(new Insets(20));
            rfidVerificationBox.setStyle("-fx-background-color:white;-fx-background-radius:10;");
            renderRfidVerificationPanel();

            content.getChildren().addAll(
                    heading("NEZU Dashboard"),
                    cards,
                    actionButton("Refresh Dashboard", this::showDashboard),
                    heading("Live ESP32 RFID Verification"),
                    scannerBar,
                    rfidVerificationBox);
        } catch (Exception e) {
            error(e);
        }
    }

    private void refreshPortList() {
        if (dashboardPortSelector == null) {
            return;
        }
        List<String> ports = SerialRFIDReader.getAvailablePorts();
        dashboardPortSelector.setItems(FXCollections.observableArrayList(ports));

        String connectedPort = serialReader != null ? serialReader.getConnectedPortName() : "";
        if (!connectedPort.isEmpty()) {
            for (String p : ports) {
                if (p.startsWith(connectedPort + " ")) {
                    dashboardPortSelector.setValue(p);
                    return;
                }
            }
        }
        String likely = SerialRFIDReader.findLikelyEsp32Port();
        if (likely != null) {
            dashboardPortSelector.setValue(likely);
        }
    }

    private void renderRfidVerificationPanel() {
        if (rfidVerificationBox == null) {
            return;
        }
        rfidVerificationBox.getChildren().clear();

        boolean hasScan = latestScanResult != null;
        boolean isRegistered = hasScan && latestScanResult.isRegistered() && latestScanResult.getCustomer() != null;
        boolean isVerified = hasScan && latestScanResult.isVerified();
        Customer c = isRegistered ? latestScanResult.getCustomer() : null;
        List<PledgedItem> itemList = isRegistered ? latestScanResult.getPledgedItems() : List.of();
        List<Payment> paymentList = isRegistered ? latestScanResult.getPayments() : List.of();
        PledgedItem primaryItem = itemList.isEmpty() ? null : itemList.get(0);

        // A. RFID ACCESS STATUS
        VBox accessStatusCard = new VBox(6);
        accessStatusCard.setPadding(new Insets(14));
        if (!hasScan) {
            accessStatusCard.setStyle(
                    "-fx-background-color:#F1F5F9;-fx-background-radius:8;-fx-border-color:#CBD5E1;-fx-border-radius:8;");
            Label statusBanner = new Label("A. RFID ACCESS STATUS — WAITING FOR RFID SCAN");
            statusBanner.setStyle("-fx-font-size:19px;-fx-font-weight:bold;-fx-text-fill:#334155;");
            Label sub = new Label("Scanned RFID UID: Waiting... | Card Status: WAITING");
            sub.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#475569;");
            accessStatusCard.getChildren().addAll(statusBanner, sub);
        } else if (!isRegistered) {
            accessStatusCard.setStyle(
                    "-fx-background-color:#FEE2E2;-fx-background-radius:8;-fx-border-color:#FCA5A5;-fx-border-radius:8;");
            Label statusBanner = new Label("A. RFID ACCESS STATUS — ACCESS DENIED — UNKNOWN RFID CARD");
            statusBanner.setWrapText(true);
            statusBanner.setStyle("-fx-font-size:19px;-fx-font-weight:bold;-fx-text-fill:#991B1B;");
            Label sub = new Label("Scanned RFID UID: " + safeText(latestScanResult.getUid()) + " | Card Status: UNKNOWN");
            sub.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
            Label note = new Label("This RFID card is not registered in pawnshop_db.");
            note.setStyle("-fx-text-fill:#7F1D1D;");
            accessStatusCard.getChildren().addAll(statusBanner, sub, note);
        } else if (isVerified) {
            accessStatusCard.setStyle(
                    "-fx-background-color:#DCFCE7;-fx-background-radius:8;-fx-border-color:#86EFAC;-fx-border-radius:8;");
            Label statusBanner = new Label("A. RFID ACCESS STATUS — ACCESS VERIFIED");
            statusBanner.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:#166534;");
            Label sub = new Label(
                    "Scanned RFID UID: " + safeText(latestScanResult.getUid()) +
                    " | Card Status: " + safeText(latestScanResult.getCardStatus()));
            sub.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
            accessStatusCard.getChildren().addAll(statusBanner, sub);
        } else {
            accessStatusCard.setStyle(
                    "-fx-background-color:#FEE2E2;-fx-background-radius:8;-fx-border-color:#FCA5A5;-fx-border-radius:8;");
            Label statusBanner = new Label("A. RFID ACCESS STATUS — ACCESS DENIED");
            statusBanner.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:#991B1B;");
            String reason = latestScanResult.getStatusReason() != null && !latestScanResult.getStatusReason().isBlank()
                    ? latestScanResult.getStatusReason()
                    : "RFID DEACTIVATED";
            Label sub = new Label(
                    "Scanned RFID UID: " + safeText(latestScanResult.getUid()) +
                    " | Card Status: " + safeText(latestScanResult.getCardStatus()));
            sub.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
            Label reasonLine = new Label(
                    "CUSTOMER: " + safeText(c.getCustomerName()).toUpperCase(Locale.ROOT) +
                    " | REASON: " + reason);
            reasonLine.setWrapText(true);
            reasonLine.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-text-fill:#991B1B;");
            accessStatusCard.getChildren().addAll(statusBanner, sub, reasonLine);
        }

        // B. CUSTOMER INFORMATION
        VBox customerSection = sectionBox("B. CUSTOMER INFORMATION");
        GridPane customerGrid = new GridPane();
        customerGrid.setHgap(18);
        customerGrid.setVgap(6);
        addDetailRow(customerGrid, 0, "Customer ID:", c != null ? String.valueOf(c.getCustomerId()) : "—");
        addDetailRow(customerGrid, 1, "Customer Name:", c != null ? safeText(c.getCustomerName()) : "—");
        addDetailRow(customerGrid, 2, "Phone:", c != null ? safeText(c.getPhone()) : "—");
        addDetailRow(customerGrid, 3, "Address:", c != null ? safeText(c.getAddress()) : "—");
        customerSection.getChildren().add(customerGrid);

        // C. PLEDGED NECKLACE
        VBox necklaceSection = sectionBox("C. PLEDGED NECKLACE");
        GridPane necklaceGrid = new GridPane();
        necklaceGrid.setHgap(18);
        necklaceGrid.setVgap(6);
        addDetailRow(necklaceGrid, 0, "Necklace / Item Name:", primaryItem != null ? safeText(primaryItem.getDescription()) : "—");
        addDetailRow(necklaceGrid, 1, "Description / Type:", primaryItem != null ? safeText(primaryItem.getItemType()) + " — " + safeText(primaryItem.getDescription()) : "—");
        addDetailRow(necklaceGrid, 2, "Weight:", primaryItem != null && primaryItem.getWeight() != null ? primaryItem.getWeight() + " g" : "—");
        addDetailRow(necklaceGrid, 3, "Gold Purity:", primaryItem != null && primaryItem.getGoldPurity() != null ? primaryItem.getGoldPurity() + "K" : "—");
        addDetailRow(necklaceGrid, 4, "Gold Rate / Gram:", primaryItem != null && primaryItem.getGoldRatePerGram() != null ? "₹ " + primaryItem.getGoldRatePerGram() : "—");
        addDetailRow(necklaceGrid, 5, "Estimated Gold Value:", primaryItem != null && primaryItem.getEstimatedGoldValue() != null ? "₹ " + primaryItem.getEstimatedGoldValue() : "—");
        addDetailRow(necklaceGrid, 6, "Pledge Date:", primaryItem != null && primaryItem.getPledgeDate() != null ? primaryItem.getPledgeDate().toString() : "—");
        addDetailRow(necklaceGrid, 7, "Due Date:", primaryItem != null && primaryItem.getDueDate() != null ? primaryItem.getDueDate().toString() : "—");
        addDetailRow(necklaceGrid, 8, "Item Status:", primaryItem != null ? safeText(primaryItem.getStatus()) : "—");
        necklaceSection.getChildren().add(necklaceGrid);

        // D. LOAN INFORMATION
        VBox loanSection = sectionBox("D. LOAN INFORMATION");
        GridPane loanGrid = new GridPane();
        loanGrid.setHgap(18);
        loanGrid.setVgap(6);
        addDetailRow(loanGrid, 0, "Principal Loan Amount:", isRegistered ? "₹ " + latestScanResult.getTotalPrincipalLoan() : "—");
        addDetailRow(loanGrid, 1, "Principal Paid:", isRegistered ? "₹ " + latestScanResult.getPrincipalPaid() : "—");
        addDetailRow(loanGrid, 2, "Interest Paid:", isRegistered ? "₹ " + latestScanResult.getInterestPaid() : "—");
        addDetailRow(loanGrid, 3, "Total Paid:", isRegistered ? "₹ " + latestScanResult.getTotalAmountPaid() : "—");
        addDetailRow(loanGrid, 4, "Outstanding Balance:", isRegistered ? "₹ " + latestScanResult.getRemainingPrincipalBalance() : "—");
        addDetailRow(loanGrid, 5, "Remaining Interest:", isRegistered ? latestScanResult.getRemainingInterestDisplay() : "—");
        addDetailRow(loanGrid, 6, "Loan Status:", isRegistered ? latestScanResult.getLoanStatus() : "—");
        loanSection.getChildren().add(loanGrid);

        // E. PAYMENT HISTORY
        VBox paymentsSection = sectionBox("E. PAYMENT HISTORY");
        if (!isRegistered || paymentList.isEmpty()) {
            Label noPayments = new Label(isRegistered ? "No payments recorded for this customer." : "Payment history will appear here when a registered RFID card is scanned.");
            noPayments.setStyle("-fx-text-fill:#64748B;");
            paymentsSection.getChildren().add(noPayments);
        } else {
            TableView<Payment> paymentTable = new TableView<>();
            paymentTable.setPrefHeight(140);
            paymentTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
            paymentTable.getColumns().addAll(
                    column("Payment Date", "date"),
                    column("Payment Type", "type"),
                    column("Payment Amount", "amount"));
            paymentTable.setItems(FXCollections.observableArrayList(paymentList));
            paymentsSection.getChildren().add(paymentTable);
        }

        HBox row1 = new HBox(15, customerSection, necklaceSection);
        HBox.setHgrow(customerSection, Priority.ALWAYS);
        HBox.setHgrow(necklaceSection, Priority.ALWAYS);

        HBox row2 = new HBox(15, loanSection, paymentsSection);
        HBox.setHgrow(loanSection, Priority.ALWAYS);
        HBox.setHgrow(paymentsSection, Priority.ALWAYS);

        rfidVerificationBox.getChildren().addAll(
                accessStatusCard,
                row1,
                row2);
    }

    private VBox sectionBox(String sectionTitle) {
        Label header = new Label(sectionTitle);
        header.setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:#172033;");
        VBox box = new VBox(8, header);
        box.setPadding(new Insets(12));
        box.setStyle(
                "-fx-background-color:#F8FAFC;-fx-background-radius:8;-fx-border-color:#E2E8F0;-fx-border-radius:8;");
        return box;
    }

    private void addDetailRow(GridPane grid, int row, String labelText, String valueText) {
        Label k = new Label(labelText);
        k.setStyle("-fx-font-weight:bold;-fx-text-fill:#334155;");
        Label v = new Label(valueText);
        v.setWrapText(true);
        v.setStyle("-fx-text-fill:#0F172A;");
        grid.add(k, 0, row);
        grid.add(v, 1, row);
    }

    private String safeText(String s) {
        return s == null || s.isBlank() ? "N/A" : s;
    }

    private VBox dashboardCard(String name, String value) {
        Label heading = new Label(name);
        heading.setStyle("-fx-font-size:14px;-fx-text-fill:#555;");

        Label number = new Label(value);
        number.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");

        VBox card = new VBox(12, heading, number);
        card.setPadding(new Insets(20));
        card.setPrefWidth(200);
        card.setStyle(
                "-fx-background-color:white;" +
                "-fx-background-radius:10;");
        return card;
    }

    // CUSTOMERS
    private void showCustomers() {
        page("Customers");

        TextField id = field("Customer ID");
        TextField name = field("Customer Name");
        TextField phone = field("Phone");
        TextField address = field("Address");
        TextField search = field("Search name / phone");

        TableView<Customer> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().addAll(
                column("ID", "customerId"),
                column("Name", "customerName"),
                column("Phone", "phone"),
                column("Address", "address"));

        Runnable refresh = () -> {
            try {
                table.setItems(FXCollections.observableArrayList(customers.getAll()));
            } catch (Exception e) {
                error(e);
            }
        };

        table.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldValue, selected) -> {
                    if (selected != null) {
                        id.setText(String.valueOf(selected.getCustomerId()));
                        name.setText(selected.getCustomerName());
                        phone.setText(selected.getPhone());
                        address.setText(selected.getAddress());
                    }
                });

        Button add = actionButton("Add", () -> {
            try {
                if (id.getText().isBlank() ||
                        name.getText().isBlank() ||
                        phone.getText().isBlank() ||
                        address.getText().isBlank()) {
                    throw new IllegalArgumentException("Fill all customer fields.");
                }
                customers.add(
                        Integer.parseInt(id.getText().trim()),
                        name.getText().trim(),
                        phone.getText().trim(),
                        address.getText().trim());
                refresh.run();
                new Alert(Alert.AlertType.INFORMATION, "Customer added!").showAndWait();
            } catch (Exception e) {
                error(e);
            }
        });

        Button update = actionButton("Update", () -> {
            try {
                customers.update(
                        Integer.parseInt(id.getText().trim()),
                        name.getText().trim(),
                        phone.getText().trim(),
                        address.getText().trim());
                refresh.run();
                new Alert(Alert.AlertType.INFORMATION, "Customer updated!").showAndWait();
            } catch (Exception e) {
                error(e);
            }
        });

        Button delete = actionButton("Delete", () -> {
            try {
                int customerId = Integer.parseInt(id.getText().trim());
                if (confirmDelete("customer")) {
                    customers.delete(customerId);
                    refresh.run();
                    id.clear();
                    name.clear();
                    phone.clear();
                    address.clear();
                }
            } catch (Exception e) {
                error(e);
            }
        });

        Button find = actionButton("Search", () -> {
            try {
                table.setItems(
                        FXCollections.observableArrayList(customers.search(search.getText())));
            } catch (Exception e) {
                error(e);
            }
        });

        Button all = actionButton("Show All", refresh);

        content.getChildren().addAll(
                heading("Customer Management"),
                new HBox(10, id, name),
                new HBox(10, phone, address),
                new HBox(10, add, update, delete),
                new HBox(10, search, find, all),
                table);
        refresh.run();
    }

    // PLEDGED ITEMS
    private void showPledges() {
        page("Pledged Items");

        TextField customerId = field("Customer ID");
        TextField description = field("Description");
        TextField weight = field("Weight");
        TextField loan = field("Loan Amount");
        TextField search = field("Search item");

        ComboBox<String> type = new ComboBox<>();
        type.getItems().addAll("Gold", "Silver");
        type.setPromptText("Item Type");

        DatePicker date = new DatePicker(LocalDate.now());

        TableView<PledgedItem> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().addAll(
                column("Customer ID", "customerId"),
                column("Type", "itemType"),
                column("Description", "description"),
                column("Weight", "weight"),
                column("Loan", "loanAmount"),
                column("Date", "pledgeDate"));

        PledgedItem[] selectedItem = new PledgedItem[1];

        Runnable refresh = () -> {
            try {
                table.setItems(FXCollections.observableArrayList(pledges.getAll()));
            } catch (Exception e) {
                error(e);
            }
        };

        table.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldValue, selected) -> {
                    selectedItem[0] = selected;
                    if (selected != null) {
                        customerId.setText(String.valueOf(selected.getCustomerId()));
                        type.setValue(selected.getItemType());
                        description.setText(selected.getDescription());
                        weight.setText(selected.getWeight().toString());
                        loan.setText(selected.getLoanAmount().toString());
                        date.setValue(selected.getPledgeDate());
                    }
                });

        Button add = actionButton("Add", () -> {
            try {
                pledges.add(
                        Integer.parseInt(customerId.getText().trim()),
                        type.getValue(),
                        description.getText(),
                        new BigDecimal(weight.getText().trim()),
                        new BigDecimal(loan.getText().trim()),
                        date.getValue());
                refresh.run();
                new Alert(Alert.AlertType.INFORMATION, "Pledged item added!").showAndWait();
            } catch (Exception e) {
                error(e);
            }
        });

        Button update = actionButton("Update", () -> {
            try {
                if (selectedItem[0] == null) {
                    throw new IllegalArgumentException("Select a pledged item from the table first.");
                }
                pledges.update(
                        selectedItem[0].getItemId(),
                        Integer.parseInt(customerId.getText().trim()),
                        type.getValue(),
                        description.getText(),
                        new BigDecimal(weight.getText().trim()),
                        new BigDecimal(loan.getText().trim()),
                        date.getValue());
                selectedItem[0] = null;
                table.getSelectionModel().clearSelection();
                refresh.run();
                new Alert(Alert.AlertType.INFORMATION, "Pledged item updated!").showAndWait();
            } catch (Exception e) {
                error(e);
            }
        });

        Button delete = actionButton("Delete", () -> {
            try {
                if (selectedItem[0] == null) {
                    throw new IllegalArgumentException("Select a pledged item from the table first.");
                }
                if (confirmDelete("pledged item")) {
                    pledges.delete(selectedItem[0].getItemId());
                    selectedItem[0] = null;
                    table.getSelectionModel().clearSelection();
                    refresh.run();
                    customerId.clear();
                    description.clear();
                    weight.clear();
                    loan.clear();
                }
            } catch (Exception e) {
                error(e);
            }
        });

        Button find = actionButton("Search", () -> {
            try {
                table.setItems(FXCollections.observableArrayList(pledges.search(search.getText())));
            } catch (Exception e) {
                error(e);
            }
        });

        Button all = actionButton("Show All", refresh);

        content.getChildren().addAll(
                heading("Pledged Item Management"),
                new HBox(10, customerId, type),
                new HBox(10, description, weight, loan, date),
                new HBox(10, add, update, delete),
                new HBox(10, search, find, all),
                table);
        refresh.run();
    }

    // PAYMENTS
    private void showPayments() {
        page("Payments");

        TextField customerId = field("Customer ID");
        TextField amount = field("Payment Amount");
        TextField search = field("Search payment");

        ComboBox<String> type = new ComboBox<>();
        type.getItems().addAll("Interest", "Principal");
        type.setPromptText("Payment Type");

        DatePicker date = new DatePicker(LocalDate.now());

        TableView<Payment> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().addAll(
                column("Customer ID", "customerId"),
                column("Amount", "amount"),
                column("Date", "date"),
                column("Type", "type"));

        Payment[] selectedPayment = new Payment[1];

        Runnable refresh = () -> {
            try {
                table.setItems(FXCollections.observableArrayList(payments.getAll()));
            } catch (Exception e) {
                error(e);
            }
        };

        table.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldValue, selected) -> {
                    selectedPayment[0] = selected;
                    if (selected != null) {
                        customerId.setText(String.valueOf(selected.getCustomerId()));
                        amount.setText(selected.getAmount().toString());
                        date.setValue(selected.getDate());
                        type.setValue(selected.getType());
                    }
                });

        Button add = actionButton("Add", () -> {
            try {
                payments.add(
                        Integer.parseInt(customerId.getText().trim()),
                        new BigDecimal(amount.getText().trim()),
                        date.getValue(),
                        type.getValue());
                refresh.run();
                new Alert(Alert.AlertType.INFORMATION, "Payment added!").showAndWait();
            } catch (Exception e) {
                error(e);
            }
        });

        Button update = actionButton("Update", () -> {
            try {
                if (selectedPayment[0] == null) {
                    throw new IllegalArgumentException("Select a payment from the table first.");
                }
                payments.update(
                        selectedPayment[0],
                        Integer.parseInt(customerId.getText().trim()),
                        new BigDecimal(amount.getText().trim()),
                        date.getValue(),
                        type.getValue());
                selectedPayment[0] = null;
                table.getSelectionModel().clearSelection();
                refresh.run();
                new Alert(Alert.AlertType.INFORMATION, "Payment updated!").showAndWait();
            } catch (Exception e) {
                error(e);
            }
        });

        Button delete = actionButton("Delete", () -> {
            try {
                if (selectedPayment[0] == null) {
                    throw new IllegalArgumentException("Select a payment from the table first.");
                }
                if (confirmDelete("payment")) {
                    payments.delete(selectedPayment[0]);
                    selectedPayment[0] = null;
                    table.getSelectionModel().clearSelection();
                    refresh.run();
                    customerId.clear();
                    amount.clear();
                }
            } catch (Exception e) {
                error(e);
            }
        });

        Button find = actionButton("Search", () -> {
            try {
                table.setItems(FXCollections.observableArrayList(payments.search(search.getText())));
                selectedPayment[0] = null;
            } catch (Exception e) {
                error(e);
            }
        });

        Button all = actionButton("Show All", refresh);

        content.getChildren().addAll(
                heading("Payment Management"),
                new HBox(10, customerId, amount),
                new HBox(10, type, date),
                new HBox(10, add, update, delete),
                new HBox(10, search, find, all),
                table);
        refresh.run();
    }

    // RFID MANAGEMENT (Owner-controlled registration & blocking/removal)
    private void showRFID() {
        page("RFID Management");

        TextField customerId = field("Customer ID");
        TextField uid = field("RFID UID");
        TextField search = field("Search RFID UID");

        Label result = new Label("Customer details will appear here.");
        result.setStyle("-fx-font-size:16px;-fx-padding:15;");
        result.setWrapText(true);

        Button register = actionButton("Register RFID", () -> {
            try {
                if (customerId.getText().isBlank() || uid.getText().isBlank()) {
                    throw new IllegalArgumentException("Enter Customer ID and RFID UID.");
                }
                rfid.register(
                        Integer.parseInt(customerId.getText().trim()),
                        uid.getText().trim());
                new Alert(Alert.AlertType.INFORMATION, "RFID registered successfully!").showAndWait();
                customerId.clear();
                uid.clear();
            } catch (Exception e) {
                error(e);
            }
        });

        Button revoke = actionButton("Block / Remove RFID", () -> {
            try {
                String targetUid = uid.getText().isBlank() ? search.getText().trim() : uid.getText().trim();
                if (targetUid.isEmpty()) {
                    throw new IllegalArgumentException("Enter RFID UID to block/remove.");
                }
                if (confirmDelete("RFID card (" + targetUid + ")")) {
                    rfid.revoke(targetUid);
                    new Alert(Alert.AlertType.INFORMATION, "RFID card removed!").showAndWait();
                    uid.clear();
                }
            } catch (Exception e) {
                error(e);
            }
        });

        Button find = actionButton("Find Customer", () -> {
            try {
                if (search.getText().isBlank()) {
                    throw new IllegalArgumentException("Enter RFID UID.");
                }
                result.setText(rfid.findCustomer(search.getText().trim()));
            } catch (Exception e) {
                error(e);
            }
        });

        content.getChildren().addAll(
                heading("RFID Management"),
                new HBox(10, customerId, uid, register, revoke),
                new HBox(10, search, find),
                result);
    }

    // RFID ACCESS HISTORY
    private void showRFIDHistory() {
        page("RFID Access History");

        historyTotalLabel = new Label("0");
        historyTotalLabel.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:#172033;");
        VBox totalCard = historyStatCard("Total Scans", historyTotalLabel);

        historyVerifiedLabel = new Label("0");
        historyVerifiedLabel.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:#166534;");
        VBox verifiedCard = historyStatCard("Successful Access", historyVerifiedLabel);

        historyDeniedLabel = new Label("0");
        historyDeniedLabel.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:#991B1B;");
        VBox deniedCard = historyStatCard("Denied Access", historyDeniedLabel);

        HBox statCards = new HBox(15, totalCard, verifiedCard, deniedCard);

        TextField searchField = field("Search UID or customer name");
        searchField.setPrefWidth(260);

        ToggleGroup filterGroup = new ToggleGroup();
        ToggleButton allBtn = filterToggleButton("All", filterGroup, true);
        ToggleButton verifiedBtn = filterToggleButton("VERIFIED", filterGroup, false);
        ToggleButton deniedBtn = filterToggleButton("DENIED", filterGroup, false);

        Button refreshBtn = actionButton("Refresh", this::loadScanHistoryAsync);

        HBox controlsBar = new HBox(10, searchField, allBtn, verifiedBtn, deniedBtn, refreshBtn);
        controlsBar.setAlignment(Pos.CENTER_LEFT);
        controlsBar.setPadding(new Insets(12));
        controlsBar.setStyle("-fx-background-color:white;-fx-background-radius:10;");

        FilteredList<RFIDServices.RFIDScanLog> filteredLogs =
                new FilteredList<>(scanHistoryMasterList, log -> true);

        Runnable applyFilter = () -> {
            String keyword = searchField.getText() == null
                    ? ""
                    : searchField.getText().trim().toLowerCase(Locale.ROOT);
            String statusMode = "ALL";
            if (verifiedBtn.isSelected()) {
                statusMode = "VERIFIED";
            } else if (deniedBtn.isSelected()) {
                statusMode = "DENIED";
            }
            final String activeStatus = statusMode;

            filteredLogs.setPredicate(log -> {
                boolean statusMatch = "ALL".equals(activeStatus)
                        || activeStatus.equalsIgnoreCase(log.getScanStatus());
                if (!statusMatch) {
                    return false;
                }
                if (keyword.isEmpty()) {
                    return true;
                }
                String uidText = log.getCardUid() != null ? log.getCardUid().toLowerCase(Locale.ROOT) : "";
                String uidCompact = uidText.replaceAll("[\\s:\\-]+", "");
                String keywordCompact = keyword.replaceAll("[\\s:\\-]+", "");
                String nameText = log.getCustomerName() != null ? log.getCustomerName().toLowerCase(Locale.ROOT) : "";
                return uidText.contains(keyword)
                        || (!keywordCompact.isEmpty() && uidCompact.contains(keywordCompact))
                        || nameText.contains(keyword);
            });
        };

        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilter.run());
        filterGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null && oldVal != null) {
                oldVal.setSelected(true);
            }
            applyFilter.run();
        });

        TableView<RFIDServices.RFIDScanLog> historyTable = new TableView<>(filteredLogs);
        historyTable.setPrefHeight(430);
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        historyTable.setPlaceholder(new Label("No RFID scan history recorded yet."));

        TableColumn<RFIDServices.RFIDScanLog, Object> scanIdCol = column("Scan ID", "scanId");
        scanIdCol.setPrefWidth(80);

        TableColumn<RFIDServices.RFIDScanLog, Object> uidCol = column("RFID UID", "rfidUid");
        uidCol.setPrefWidth(130);

        TableColumn<RFIDServices.RFIDScanLog, String> nameCol = nullableTextColumn("Customer Name", "customerName", 150);
        TableColumn<RFIDServices.RFIDScanLog, String> phoneCol = nullableTextColumn("Phone", "phone", 120);
        TableColumn<RFIDServices.RFIDScanLog, String> addressCol = nullableTextColumn("Address", "address", 220);

        TableColumn<RFIDServices.RFIDScanLog, String> statusCol = new TableColumn<>("Access Status");
        statusCol.setCellValueFactory(new PropertyValueFactory<>("accessStatus"));
        statusCol.setPrefWidth(130);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(status);
                setAlignment(Pos.CENTER);
                if ("VERIFIED".equalsIgnoreCase(status)) {
                    setStyle("-fx-font-weight:bold;-fx-text-fill:#166534;-fx-background-color:#DCFCE7;");
                } else {
                    setStyle("-fx-font-weight:bold;-fx-text-fill:#991B1B;-fx-background-color:#FEE2E2;");
                }
            }
        });

        TableColumn<RFIDServices.RFIDScanLog, Object> timeCol = column("Scan Date & Time", "scanTimeFormatted");
        timeCol.setPrefWidth(165);

        historyTable.getColumns().addAll(
                scanIdCol,
                uidCol,
                nameCol,
                phoneCol,
                addressCol,
                statusCol,
                timeCol);

        content.getChildren().addAll(
                heading("RFID Access History"),
                statCards,
                controlsBar,
                historyTable);

        refreshHistoryStatLabels();
        loadScanHistoryAsync();
    }

    private VBox historyStatCard(String labelText, Label valueLabel) {
        Label heading = new Label(labelText);
        heading.setStyle("-fx-font-size:14px;-fx-text-fill:#555;");
        VBox card = new VBox(10, heading, valueLabel);
        card.setPadding(new Insets(18));
        card.setPrefWidth(220);
        card.setStyle("-fx-background-color:white;-fx-background-radius:10;");
        return card;
    }

    private ToggleButton filterToggleButton(String text, ToggleGroup group, boolean selected) {
        ToggleButton btn = new ToggleButton(text);
        btn.setToggleGroup(group);
        btn.setSelected(selected);
        Runnable updateStyle = () -> {
            if (btn.isSelected()) {
                btn.setStyle(
                        "-fx-background-color:#172033;-fx-text-fill:#D6B779;-fx-font-weight:bold;-fx-padding:8 16;");
            } else {
                btn.setStyle(
                        "-fx-background-color:#E2E8F0;-fx-text-fill:#1E293B;-fx-font-weight:bold;-fx-padding:8 16;");
            }
        };
        updateStyle.run();
        btn.selectedProperty().addListener((obs, o, n) -> updateStyle.run());
        return btn;
    }

    private TableColumn<RFIDServices.RFIDScanLog, String> nullableTextColumn(
            String title, String property, double width) {
        TableColumn<RFIDServices.RFIDScanLog, String> col = new TableColumn<>(title);
        col.setCellValueFactory(new PropertyValueFactory<>(property));
        col.setPrefWidth(width);
        col.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item == null || item.isBlank() ? "-" : item);
                }
            }
        });
        return col;
    }

    private void loadScanHistoryAsync() {
        Thread loader = new Thread(() -> {
            try {
                List<RFIDServices.RFIDScanLog> logs = rfid.getScanLogs();
                Platform.runLater(() -> updateScanHistoryState(logs));
            } catch (SQLException e) {
                Platform.runLater(() -> error(e));
            }
        }, "RFID-History-Loader");
        loader.setDaemon(true);
        loader.start();
    }

    private void updateScanHistoryState(List<RFIDServices.RFIDScanLog> logs) {
        scanHistoryMasterList.setAll(logs);
        refreshHistoryStatLabels();
    }

    private void refreshHistoryStatLabels() {
        int total = scanHistoryMasterList.size();
        int verified = 0;
        int denied = 0;
        for (RFIDServices.RFIDScanLog log : scanHistoryMasterList) {
            if ("VERIFIED".equalsIgnoreCase(log.getScanStatus())) {
                verified++;
            } else if ("DENIED".equalsIgnoreCase(log.getScanStatus())) {
                denied++;
            }
        }
        if (historyTotalLabel != null) {
            historyTotalLabel.setText(String.valueOf(total));
        }
        if (historyVerifiedLabel != null) {
            historyVerifiedLabel.setText(String.valueOf(verified));
        }
        if (historyDeniedLabel != null) {
            historyDeniedLabel.setText(String.valueOf(denied));
        }
    }

    // REPORTS
    private void showReports() {
        page("Reports");

        try {
            Label report = new Label(reports.getSummary());
            report.setStyle("-fx-font-size:16px;");
            report.setWrapText(true);

            content.getChildren().addAll(
                    heading("NEZU Reports"),
                    report);
        } catch (Exception e) {
            error(e);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }

}
