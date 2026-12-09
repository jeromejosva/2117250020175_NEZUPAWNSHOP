#include <SPI.h>
#include <MFRC522.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>

// RFID pins
#define SS_PIN 5
#define RST_PIN 4

// OLED pins
#define OLED_SDA 21
#define OLED_SCL 22

#define SCREEN_WIDTH 128
#define SCREEN_HEIGHT 64

MFRC522 rfid(SS_PIN, RST_PIN);

Adafruit_SSD1306 display(
  SCREEN_WIDTH,
  SCREEN_HEIGHT,
  &Wire,
  -1
);

bool awaitingResponse = false;
bool showingResult = false;

unsigned long responseStart = 0;
unsigned long resultStart = 0;

const unsigned long RESPONSE_TIMEOUT = 10000;
const unsigned long RESULT_DISPLAY_TIME = 3000;

String incomingMessage = "";

void showMessage(String line1, String line2) {
  display.clearDisplay();
  display.setTextColor(SSD1306_WHITE);
  display.setTextSize(1);

  display.setCursor(0, 15);
  display.println(line1);

  display.setCursor(0, 35);
  display.println(line2);

  display.display();
}

void setup() {
  Serial.begin(115200);
  Serial.setTimeout(50);

  SPI.begin(18, 19, 23, 5);
  rfid.PCD_Init();

  Wire.begin(OLED_SDA, OLED_SCL);

  if (!display.begin(SSD1306_SWITCHCAPVCC, 0x3C)) {
    while (true) {
      delay(100);
    }
  }

  showMessage("NEZU PAWN SHOP", "SCAN YOUR RFID CARD");

  Serial.println("NEZU RFID READY");
}

void readJavaResponse() {
  while (Serial.available() > 0) {
    char c = Serial.read();

    if (c == '\n') {
      incomingMessage.trim();

      if (awaitingResponse) {
        if (incomingMessage == "VERIFIED") {
          showMessage("ACCESS VERIFIED", "CUSTOMER APPROVED");
          awaitingResponse = false;
          showingResult = true;
          resultStart = millis();
        }
        else if (incomingMessage == "DENIED") {
          showMessage("ACCESS DENIED", "UNKNOWN RFID CARD");
          awaitingResponse = false;
          showingResult = true;
          resultStart = millis();
        }
      }

      incomingMessage = "";
    }
    else if (c != '\r') {
      incomingMessage += c;

      if (incomingMessage.length() > 100) {
        incomingMessage = "";
      }
    }
  }
}

void loop() {

  // Receive result from JavaFX
  readJavaResponse();

  // Show result for 3 seconds, then return to waiting
  if (showingResult &&
      millis() - resultStart >= RESULT_DISPLAY_TIME) {

    showingResult = false;
    showMessage("NEZU PAWN SHOP", "SCAN YOUR RFID CARD");
  }

  // Check for Java response timeout
  if (awaitingResponse &&
      millis() - responseStart >= RESPONSE_TIMEOUT) {

    awaitingResponse = false;
    showingResult = true;
    resultStart = millis();

    showMessage("NO RESPONSE", "CHECK JAVA CONNECTION");
  }

  // Do not accept another card while verification is pending
  if (awaitingResponse || showingResult) {
    return;
  }

  // Detect RFID card
  if (!rfid.PICC_IsNewCardPresent()) {
    return;
  }

  if (!rfid.PICC_ReadCardSerial()) {
    return;
  }

  String uid = "";

  for (byte i = 0; i < rfid.uid.size; i++) {

    if (rfid.uid.uidByte[i] < 0x10) {
      uid += "0";
    }

    uid += String(rfid.uid.uidByte[i], HEX);

    if (i < rfid.uid.size - 1) {
      uid += " ";
    }
  }

  uid.toUpperCase();

  // Display scanning status
  showMessage("CARD SCANNED", "VERIFYING...");

  // Send UID to JavaFX over USB
  Serial.println(uid);

  Serial.print("RFID SENT: ");
  Serial.println(uid);

  awaitingResponse = true;
  responseStart = millis();

  rfid.PICC_HaltA();
  rfid.PCD_StopCrypto1();
}
