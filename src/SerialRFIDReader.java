import com.fazecast.jSerialComm.SerialPort;
import javafx.application.Platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SerialRFIDReader {

    public static final int BAUD_RATE = 115200;
    private static final long DUPLICATE_COOLDOWN_MS = 500L;

    private SerialPort activePort;
    private OutputStream activeOutput;
    private volatile boolean running;
    private Thread readerThread;

    private final Object writeLock = new Object();

    private String lastUid = "";
    private long lastScanTimeMs = 0L;

    private final Consumer<String> onUidScanned;
    private final BiConsumer<Boolean, String> onStatusChanged;

    public SerialRFIDReader(Consumer<String> onUidScanned,
            BiConsumer<Boolean, String> onStatusChanged) {
        this.onUidScanned = onUidScanned;
        this.onStatusChanged = onStatusChanged;
    }

    public static boolean isLibraryAvailable() {
        return true;
    }

    public static List<String> getAvailablePorts() {
        List<String> ports = new ArrayList<>();
        for (SerialPort port : SerialPort.getCommPorts()) {
            ports.add(formatPortChoice(port));
        }
        return ports;
    }

    public static String findLikelyEsp32Port() {
        SerialPort[] ports = SerialPort.getCommPorts();
        if (ports.length == 0) {
            return null;
        }
        for (SerialPort port : ports) {
            String desc = (port.getPortDescription() + " " + port.getDescriptivePortName())
                    .toLowerCase(Locale.ROOT);
            if (desc.contains("cp210") || desc.contains("ch340") || desc.contains("ch910")
                    || desc.contains("ftdi") || desc.contains("silicon labs")
                    || desc.contains("usb-serial") || desc.contains("uart")
                    || desc.contains("esp32")) {
                return formatPortChoice(port);
            }
        }
        for (SerialPort port : ports) {
            if ("COM5".equalsIgnoreCase(port.getSystemPortName())) {
                return formatPortChoice(port);
            }
        }
        return formatPortChoice(ports[0]);
    }

    private static String formatPortChoice(SerialPort port) {
        return port.getSystemPortName() + " - " + port.getDescriptivePortName();
    }

    private static String extractSystemPortName(String portChoice) {
        if (portChoice == null) {
            return "";
        }
        int idx = portChoice.indexOf(" - ");
        return idx > 0 ? portChoice.substring(0, idx).trim() : portChoice.trim();
    }

    public synchronized boolean isConnected() {
        return running && activePort != null && activePort.isOpen();
    }

    public synchronized String getConnectedPortName() {
        return activePort != null ? activePort.getSystemPortName() : "";
    }

    public synchronized void connect(String portChoice) {
        disconnect();

        String systemPortName = extractSystemPortName(portChoice);
        if (systemPortName.isEmpty()) {
            notifyStatus(false, "Disconnected: No COM port selected");
            return;
        }

        SerialPort port = SerialPort.getCommPort(systemPortName);
        port.setBaudRate(BAUD_RATE);
        port.setNumDataBits(8);
        port.setNumStopBits(SerialPort.ONE_STOP_BIT);
        port.setParity(SerialPort.NO_PARITY);
        port.setComPortTimeouts(
                SerialPort.TIMEOUT_READ_SEMI_BLOCKING,
                250,
                500);

        if (!port.openPort()) {
            notifyStatus(false, "Disconnected: Failed to open " + systemPortName);
            return;
        }

        synchronized (writeLock) {
            activePort = port;
            activeOutput = port.getOutputStream();
        }
        running = true;
        resetDebounce();
        notifyStatus(true, "Connected: " + systemPortName + " @ " + BAUD_RATE + " baud");

        readerThread = new Thread(() -> readLoop(port, systemPortName), "ESP32-RFID-Serial");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    public synchronized void disconnect() {
        running = false;

        synchronized (writeLock) {
            if (activeOutput != null) {
                try {
                    activeOutput.close();
                } catch (Exception ignored) {
                }
                activeOutput = null;
            }
            if (activePort != null) {
                try {
                    if (activePort.isOpen()) {
                        activePort.closePort();
                    }
                } catch (Exception ignored) {
                }
                activePort = null;
            }
        }

        if (readerThread != null && readerThread != Thread.currentThread()) {
            readerThread.interrupt();
            readerThread = null;
        }

        notifyStatus(false, "Disconnected");
    }

    /**
     * Sends VERIFIED\n or DENIED\n back to the ESP32 over the active serial
     * connection.
     */
    public boolean sendVerificationResult(boolean verified) {
        return sendRaw(verified ? "VERIFIED\n" : "DENIED\n");
    }

    /**
     * Thread-safe write to the open ESP32 serial port.
     */
    public boolean sendRaw(String message) {
        if (message == null || message.isEmpty()) {
            return false;
        }
        synchronized (writeLock) {
            if (!running || activePort == null || !activePort.isOpen() || activeOutput == null) {
                return false;
            }
            try {
                byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
                activeOutput.write(bytes);
                activeOutput.flush();
                return true;
            } catch (IOException e) {
                notifyStatus(false, "Disconnected: Write failed (" + e.getMessage() + ")");
                return false;
            }
        }
    }

    public synchronized void resetDebounce() {
        lastUid = "";
        lastScanTimeMs = 0L;
    }

    private void readLoop(SerialPort port, String portName) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(port.getInputStream(), StandardCharsets.UTF_8))) {

            while (running && port.isOpen()) {
                try {
                    String line = reader.readLine();
                    if (line == null) {
                        if (!port.isOpen()) {
                            break;
                        }
                        continue;
                    }

                    String uid = normalizeUid(line);
                    if (!uid.isEmpty() && shouldProcess(uid)) {
                        onUidScanned.accept(uid);
                    }
                } catch (Exception readEx) {
                    if (!running || !port.isOpen()) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            if (running) {
                notifyStatus(false, "Disconnected: " + portName + " (" + e.getMessage() + ")");
            }
        } finally {
            boolean wasRunning = running;
            running = false;
            synchronized (writeLock) {
                if (activeOutput != null) {
                    try {
                        activeOutput.close();
                    } catch (Exception ignored) {
                    }
                    activeOutput = null;
                }
                if (activePort == port) {
                    activePort = null;
                }
            }
            try {
                if (port.isOpen()) {
                    port.closePort();
                }
            } catch (Exception ignored) {
            }
            if (wasRunning) {
                notifyStatus(false, "Disconnected: " + portName + " unplugged or closed");
            }
        }
    }

    private synchronized boolean shouldProcess(String uid) {
        long now = System.currentTimeMillis();
        String currentKey = uid.replaceAll("[\\s:\\-]+", "").toUpperCase(Locale.ROOT);
        String lastKey = lastUid.replaceAll("[\\s:\\-]+", "").toUpperCase(Locale.ROOT);
        if (!currentKey.isEmpty() && currentKey.equals(lastKey) && (now - lastScanTimeMs) < DUPLICATE_COOLDOWN_MS) {
            return false;
        }
        lastUid = uid;
        lastScanTimeMs = now;
        return true;
    }

    private static final Pattern HEX_UID_PATTERN = Pattern.compile(
        "(?<![0-9A-Fa-fxX])([0-9A-Fa-f]{2}(?:[\\s:\\-][0-9A-Fa-f]{2}){3,}|[0-9A-Fa-f]{8}(?:[0-9A-Fa-f]{6})?)(?![0-9A-Fa-f])");

    private String normalizeUid(String rawLine) {
        if (rawLine == null) {
            return "";
        }
        String cleaned = rawLine.replaceAll("[\\x00-\\x1F\\x7F]", "").trim();
        if (cleaned.isEmpty()) {
            return "";
        }

        // Ignore ESP32 ROM bootloader / serial debug lines (e.g. load:0x40080400, entry 0x400805b4)
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (lower.contains("0x") || lower.startsWith("ets ") || lower.startsWith("rst:")
            || lower.startsWith("boot:") || lower.startsWith("configsip:")
            || lower.startsWith("clk_drv:") || lower.startsWith("mode:")
            || lower.startsWith("load:") || lower.startsWith("entry ")
            || lower.startsWith("spiwp:")) {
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
        String singleToken = cleaned.trim().toUpperCase(Locale.ROOT);
        if (singleToken.matches("[A-Z0-9_-]{4,24}") && !singleToken.equals("VERIFIED") && !singleToken.equals("DENIED")) {
            return singleToken;
        }
        return "";
    }

    private void notifyStatus(boolean connected, String statusText) {
        if (onStatusChanged != null) {
            Platform.runLater(() -> onStatusChanged.accept(connected, statusText));
        }
    }
}
