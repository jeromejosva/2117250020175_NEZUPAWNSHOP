(() => {
    "use strict";

    // Realistic demonstration dataset matching the database/database.sql sample schema
    // (Client-side preview only; no real personal data or database credentials)
    const INITIAL_DATA = {
        customers: [
            { customerId: 1, customerName: "Lakshmi", phone: "0000000001", address: "12 Sample Temple St, Mylapore, Chennai, TN" },
            { customerId: 2, customerName: "Meenakshi", phone: "0000000002", address: "45 Sample West Masi St, Madurai, TN" },
            { customerId: 3, customerName: "Kavitha", phone: "0000000003", address: "78 Sample Big Bazaar St, Trichy, TN" },
            { customerId: 4, customerName: "Priya", phone: "0000000004", address: "23 Sample Cross Cut Rd, Coimbatore, TN" }
        ],
        pledgedItems: [
            {
                itemId: 1, customerId: 1, itemType: "Gold", description: "Kasu Malai",
                weight: 24.00, loanAmount: 120000.00, pledgeDate: "2026-12-01",
                goldPurity: 22, goldRatePerGram: 7000.00, estimatedGoldValue: 154000.00,
                dueDate: "2026-12-31", status: "PLEDGED"
            },
            {
                itemId: 2, customerId: 2, itemType: "Gold", description: "Mango Malai",
                weight: 18.50, loanAmount: 92000.00, pledgeDate: "2026-12-02",
                goldPurity: 22, goldRatePerGram: 7000.00, estimatedGoldValue: 118708.33,
                dueDate: "2027-01-01", status: "PLEDGED"
            },
            {
                itemId: 3, customerId: 3, itemType: "Gold", description: "Thali Chain",
                weight: 16.00, loanAmount: 80000.00, pledgeDate: "2026-12-03",
                goldPurity: 22, goldRatePerGram: 7000.00, estimatedGoldValue: 102666.67,
                dueDate: "2027-01-02", status: "PLEDGED"
            },
            {
                itemId: 4, customerId: 4, itemType: "Gold", description: "Mullai Mottu Chain (Redeemed / Returned)",
                weight: 8.00, loanAmount: 35000.00, pledgeDate: "2026-11-10",
                goldPurity: 22, goldRatePerGram: 7000.00, estimatedGoldValue: 51333.33,
                dueDate: "2026-12-10", status: "REDEEMED"
            }
        ],
        payments: [
            { customerId: 1, amount: 6000.00, date: "2026-12-05", type: "Interest" },
            { customerId: 2, amount: 4500.00, date: "2026-12-06", type: "Interest" },
            { customerId: 3, amount: 4000.00, date: "2026-12-07", type: "Interest" },
            { customerId: 4, amount: 35000.00, date: "2026-12-08", type: "Principal" }
        ],
        rfidCards: [
            { rfidId: 1, customerId: 1, cardUid: "72 C7 B8 E3", status: "ACTIVE", statusReason: null },
            { rfidId: 2, customerId: 2, cardUid: "94 72 29 F4", status: "ACTIVE", statusReason: null },
            { rfidId: 3, customerId: 3, cardUid: "C1 69 EE 66", status: "ACTIVE", statusReason: null },
            { rfidId: 4, customerId: 4, cardUid: "E1 43 F3 66", status: "DEACTIVATED", statusReason: "LOAN FULLY PAID — RFID DEACTIVATED" }
        ],
        scanHistory: [
            {
                scanId: 3, rfidUid: "E1 43 F3 66", customerName: null, phone: null, address: null,
                accessStatus: "DENIED", scanDatetime: "2026-12-09 15:18:10"
            },
            {
                scanId: 2, rfidUid: "D1 BE C5 66", customerName: null, phone: null, address: null,
                accessStatus: "DENIED", scanDatetime: "2026-12-09 15:16:27"
            },
            {
                scanId: 1, rfidUid: "72 C7 B8 E3", customerName: "Lakshmi", phone: "0000000001",
                address: "12 Sample Temple St, Mylapore, Chennai, TN",
                accessStatus: "VERIFIED", scanDatetime: "2026-12-09 15:15:53"
            }
        ]
    };

    function cloneInitial() {
        return JSON.parse(JSON.stringify(INITIAL_DATA));
    }

    let state = cloneInitial();
    let currentPage = "dashboard";
    let scannerConnected = true;
    let selectedPort = "COM5 - Silicon Labs CP210x USB to UART Bridge (Demo)";
    let latestScanResult = null;
    let historyStatusFilter = "ALL";
    let historySearchKeyword = "";

    const sidebar = document.getElementById("sidebar");
    const mainContent = document.getElementById("mainContent");
    const pageTitle = document.getElementById("pageTitle");
    const toastEl = document.getElementById("toast");

    function showToast(msg) {
        toastEl.textContent = msg;
        toastEl.classList.add("show");
        setTimeout(() => toastEl.classList.remove("show"), 2600);
    }

    function escapeHtml(value) {
        if (value === null || value === undefined) return "";
        return String(value)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;");
    }

    function fmtMoney(num) {
        return "₹ " + Number(num || 0).toFixed(2);
    }

    function canonicalUidKey(uid) {
        return String(uid || "").replace(/[\s:\-]+/g, "").toUpperCase();
    }

    function normalizeUidDisplay(uid) {
        const hex = canonicalUidKey(uid);
        if (/^[0-9A-F]{8,}$/.test(hex) && hex.length % 2 === 0) {
            return hex.match(/.{1,2}/g).join(" ");
        }
        return String(uid || "").trim().toUpperCase();
    }

    function formatNowTimestamp() {
        const d = new Date();
        const pad = (n) => String(n).padStart(2, "0");
        return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
    }

    function verifyUid(rawUid) {
        const displayUid = normalizeUidDisplay(rawUid);
        const key = canonicalUidKey(displayUid);
        const card = state.rfidCards.find((c) => canonicalUidKey(c.cardUid) === key);

        if (!card) {
            return {
                verified: false,
                registered: false,
                uid: displayUid,
                cardStatus: "UNKNOWN",
                statusReason: null,
                customer: null,
                pledgedItems: [],
                payments: []
            };
        }

        const customer = state.customers.find((c) => c.customerId === card.customerId) || null;
        if (!customer) {
            return {
                verified: false,
                registered: false,
                uid: displayUid,
                cardStatus: "UNKNOWN",
                statusReason: null,
                customer: null,
                pledgedItems: [],
                payments: []
            };
        }

        const items = state.pledgedItems.filter((p) => p.customerId === customer.customerId);
        const custPayments = state.payments.filter((pay) => pay.customerId === customer.customerId);
        const isActive = card.status.toUpperCase() === "ACTIVE";

        return {
            verified: isActive,
            registered: true,
            uid: card.cardUid,
            cardStatus: card.status,
            statusReason: isActive ? null : (card.statusReason || "RFID DEACTIVATED"),
            customer,
            pledgedItems: items,
            payments: custPayments
        };
    }

    function computeLoanStats(result) {
        const totalLoan = result.pledgedItems.reduce((acc, i) => acc + Number(i.loanAmount || 0), 0);
        const principalPaid = result.payments
            .filter((p) => p.type.toLowerCase() === "principal")
            .reduce((acc, p) => acc + Number(p.amount || 0), 0);
        const interestPaid = result.payments
            .filter((p) => p.type.toLowerCase() === "interest")
            .reduce((acc, p) => acc + Number(p.amount || 0), 0);
        const totalPaid = principalPaid + interestPaid;
        const outstanding = Math.max(0, totalLoan - principalPaid);
        const allRedeemed = result.pledgedItems.length > 0 &&
            (outstanding === 0 || result.pledgedItems.every((i) => i.status === "REDEEMED"));

        return {
            totalLoan,
            principalPaid,
            interestPaid,
            totalPaid,
            outstanding,
            remainingInterestDisplay: allRedeemed
                ? "₹ 0.00 (Settled)"
                : `Pending (${fmtMoney(interestPaid)} paid)`,
            loanStatus: allRedeemed
                ? "FULLY PAID / REDEEMED"
                : (result.pledgedItems.length ? "PENDING" : "NO ACTIVE LOAN")
        };
    }

    function simulateScan(rawUid) {
        if (!scannerConnected) {
            showToast("Connect the simulated ESP32 scanner first.");
            return;
        }
        const result = verifyUid(rawUid);
        latestScanResult = result;

        const nextId = state.scanHistory.reduce((m, r) => Math.max(m, r.scanId), 0) + 1;
        state.scanHistory.unshift({
            scanId: nextId,
            rfidUid: result.uid,
            customerName: result.verified && result.customer ? result.customer.customerName : null,
            phone: result.verified && result.customer ? result.customer.phone : null,
            address: result.verified && result.customer ? result.customer.address : null,
            accessStatus: result.verified ? "VERIFIED" : "DENIED",
            scanDatetime: formatNowTimestamp()
        });

        showToast(`Simulated ESP32 scan: ${result.uid} → ${result.verified ? "VERIFIED" : "DENIED"}`);
        renderCurrentPage();
    }

    // =========================================================================
    // PAGE RENDERERS
    // =========================================================================

    function renderDashboard() {
        const totalLoanSum = state.pledgedItems.reduce((acc, i) => acc + Number(i.loanAmount || 0), 0);

        const hasScan = latestScanResult !== null;
        const isRegistered = hasScan && latestScanResult.registered && latestScanResult.customer;
        const isVerified = hasScan && latestScanResult.verified;
        const c = isRegistered ? latestScanResult.customer : null;
        const item = isRegistered && latestScanResult.pledgedItems.length ? latestScanResult.pledgedItems[0] : null;
        const stats = isRegistered ? computeLoanStats(latestScanResult) : null;

        let bannerClass = "access-banner";
        let bannerTitle = "A. RFID ACCESS STATUS — WAITING FOR RFID SCAN";
        let bannerSub = "Scanned RFID UID: Waiting... | Card Status: WAITING";
        let bannerExtra = "";
        let oledLine1 = "NEZU PAWN SHOP";
        let oledLine2 = "SCAN YOUR RFID CARD";

        if (hasScan && !isRegistered) {
            bannerClass = "access-banner denied";
            bannerTitle = "A. RFID ACCESS STATUS — ACCESS DENIED — UNKNOWN RFID CARD";
            bannerSub = `Scanned RFID UID: ${escapeHtml(latestScanResult.uid)} | Card Status: UNKNOWN`;
            bannerExtra = `<div class="muted" style="color:#7F1D1D;">This RFID card is not registered in the demo dataset.</div>`;
            oledLine1 = "ACCESS DENIED";
            oledLine2 = "UNKNOWN RFID CARD";
        } else if (hasScan && isVerified) {
            bannerClass = "access-banner verified";
            bannerTitle = "A. RFID ACCESS STATUS — ACCESS VERIFIED";
            bannerSub = `Scanned RFID UID: ${escapeHtml(latestScanResult.uid)} | Card Status: ${escapeHtml(latestScanResult.cardStatus)}`;
            oledLine1 = "ACCESS VERIFIED";
            oledLine2 = "CUSTOMER APPROVED";
        } else if (hasScan && isRegistered) {
            bannerClass = "access-banner denied";
            bannerTitle = "A. RFID ACCESS STATUS — ACCESS DENIED";
            bannerSub = `Scanned RFID UID: ${escapeHtml(latestScanResult.uid)} | Card Status: ${escapeHtml(latestScanResult.cardStatus)}`;
            bannerExtra = `<div class="access-banner-sub">CUSTOMER: ${escapeHtml(c.customerName.toUpperCase())} | REASON: ${escapeHtml(latestScanResult.statusReason)}</div>`;
            oledLine1 = "ACCESS DENIED";
            oledLine2 = "CARD DEACTIVATED";
        }

        const paymentRowsHtml = !isRegistered || latestScanResult.payments.length === 0
            ? `<p class="muted">${isRegistered ? "No payments recorded for this customer." : "Payment history will appear here when a registered RFID card is scanned."}</p>`
            : `<div class="table-wrap"><table>
                <thead><tr><th>Payment Date</th><th>Payment Type</th><th>Payment Amount</th></tr></thead>
                <tbody>
                    ${latestScanResult.payments.map((p) => `
                        <tr>
                            <td>${escapeHtml(p.date)}</td>
                            <td>${escapeHtml(p.type)}</td>
                            <td>${fmtMoney(p.amount)}</td>
                        </tr>
                    `).join("")}
                </tbody>
               </table></div>`;

        mainContent.innerHTML = `
            <h2 class="section-heading">NEZU Dashboard</h2>
            <div class="kpi-grid">
                <div class="kpi-card"><div class="kpi-label">Total Customers</div><div class="kpi-value">${state.customers.length}</div></div>
                <div class="kpi-card"><div class="kpi-label">Pledged Items</div><div class="kpi-value">${state.pledgedItems.length}</div></div>
                <div class="kpi-card"><div class="kpi-label">Total Payments</div><div class="kpi-value">${state.payments.length}</div></div>
                <div class="kpi-card"><div class="kpi-label">Total Loan Amount</div><div class="kpi-value">${fmtMoney(totalLoanSum)}</div></div>
            </div>

            <h2 class="section-heading">Live ESP32 RFID Verification (Demo Simulator)</h2>
            <div class="panel">
                <div class="scanner-row">
                    <span class="detail-key">ESP32 Scanner:</span>
                    <select class="select" id="portSelect">
                        <option value="COM5 - Silicon Labs CP210x USB to UART Bridge (Demo)" ${selectedPort.startsWith("COM5") ? "selected" : ""}>COM5 - Silicon Labs CP210x USB to UART Bridge (Demo)</option>
                        <option value="COM3 - USB Serial Device (Demo)" ${selectedPort.startsWith("COM3") ? "selected" : ""}>COM3 - USB Serial Device (Demo)</option>
                    </select>
                    <button class="btn-gold" id="toggleConnectBtn">${scannerConnected ? "Disconnect" : "Connect"}</button>
                    <button class="btn-gold" id="clearScanBtn">Clear Scan</button>
                </div>
                <div class="scanner-status ${scannerConnected ? "connected" : "disconnected"}">
                    ${scannerConnected ? `Simulated Link Ready: ${escapeHtml(selectedPort)} @ 115200 baud (browser demo — physical USB Serial requires desktop JavaFX)` : "Disconnected"}
                </div>
                <div class="simulator-bar">
                    <span class="simulator-label">Simulate Card Tap:</span>
                    <button class="btn-secondary btn-sm sim-btn" data-uid="72 C7 B8 E3">Lakshmi (72 C7 B8 E3 — Active)</button>
                    <button class="btn-secondary btn-sm sim-btn" data-uid="94 72 29 F4">Meenakshi (94 72 29 F4 — Active)</button>
                    <button class="btn-secondary btn-sm sim-btn" data-uid="C1 69 EE 66">Kavitha (C1 69 EE 66 — Active)</button>
                    <button class="btn-secondary btn-sm sim-btn" data-uid="E1 43 F3 66">Priya (E1 43 F3 66 — Deactivated)</button>
                    <button class="btn-danger btn-sm sim-btn" data-uid="D1 BE C5 66">Unknown Card (D1 BE C5 66)</button>
                </div>
            </div>

            <div class="panel">
                <div class="${bannerClass}">
                    <div>
                        <div class="access-banner-title">${bannerTitle}</div>
                        <div class="access-banner-sub">${bannerSub}</div>
                        ${bannerExtra}
                    </div>
                    <div class="oled-preview">
                        <div class="oled-tag">ESP32 SSD1306 OLED (Simulated)</div>
                        <div class="oled-line1">${oledLine1}</div>
                        <div class="oled-line2">${oledLine2}</div>
                    </div>
                </div>

                <div class="two-col">
                    <div class="detail-card">
                        <h3>B. CUSTOMER INFORMATION</h3>
                        <div class="detail-grid">
                            <span class="detail-key">Customer ID:</span><span class="detail-val">${c ? c.customerId : "—"}</span>
                            <span class="detail-key">Customer Name:</span><span class="detail-val">${c ? escapeHtml(c.customerName) : "—"}</span>
                            <span class="detail-key">Phone:</span><span class="detail-val">${c ? escapeHtml(c.phone) : "—"}</span>
                            <span class="detail-key">Address:</span><span class="detail-val">${c ? escapeHtml(c.address) : "—"}</span>
                        </div>
                    </div>

                    <div class="detail-card">
                        <h3>C. PLEDGED NECKLACE</h3>
                        <div class="detail-grid">
                            <span class="detail-key">Necklace / Item:</span><span class="detail-val">${item ? escapeHtml(item.description) : "—"}</span>
                            <span class="detail-key">Item Type:</span><span class="detail-val">${item ? escapeHtml(item.itemType) : "—"}</span>
                            <span class="detail-key">Weight:</span><span class="detail-val">${item ? item.weight.toFixed(2) + " g" : "—"}</span>
                            <span class="detail-key">Gold Purity:</span><span class="detail-val">${item ? item.goldPurity + "K" : "—"}</span>
                            <span class="detail-key">Est. Gold Value:</span><span class="detail-val">${item ? fmtMoney(item.estimatedGoldValue) : "—"}</span>
                            <span class="detail-key">Pledge Date:</span><span class="detail-val">${item ? escapeHtml(item.pledgeDate) : "—"}</span>
                            <span class="detail-key">Due Date:</span><span class="detail-val">${item ? escapeHtml(item.dueDate) : "—"}</span>
                            <span class="detail-key">Item Status:</span><span class="detail-val">${item ? escapeHtml(item.status) : "—"}</span>
                        </div>
                    </div>
                </div>

                <div class="two-col">
                    <div class="detail-card">
                        <h3>D. LOAN INFORMATION</h3>
                        <div class="detail-grid">
                            <span class="detail-key">Principal Loan:</span><span class="detail-val">${stats ? fmtMoney(stats.totalLoan) : "—"}</span>
                            <span class="detail-key">Principal Paid:</span><span class="detail-val">${stats ? fmtMoney(stats.principalPaid) : "—"}</span>
                            <span class="detail-key">Interest Paid:</span><span class="detail-val">${stats ? fmtMoney(stats.interestPaid) : "—"}</span>
                            <span class="detail-key">Total Paid:</span><span class="detail-val">${stats ? fmtMoney(stats.totalPaid) : "—"}</span>
                            <span class="detail-key">Outstanding Balance:</span><span class="detail-val">${stats ? fmtMoney(stats.outstanding) : "—"}</span>
                            <span class="detail-key">Remaining Interest:</span><span class="detail-val">${stats ? escapeHtml(stats.remainingInterestDisplay) : "—"}</span>
                            <span class="detail-key">Loan Status:</span><span class="detail-val">${stats ? escapeHtml(stats.loanStatus) : "—"}</span>
                        </div>
                    </div>

                    <div class="detail-card">
                        <h3>E. PAYMENT HISTORY</h3>
                        ${paymentRowsHtml}
                    </div>
                </div>
            </div>
        `;

        document.getElementById("portSelect").addEventListener("change", (e) => {
            selectedPort = e.target.value;
        });
        document.getElementById("toggleConnectBtn").addEventListener("click", () => {
            scannerConnected = !scannerConnected;
            renderDashboard();
        });
        document.getElementById("clearScanBtn").addEventListener("click", () => {
            latestScanResult = null;
            renderDashboard();
        });
        document.querySelectorAll(".sim-btn").forEach((btn) => {
            btn.addEventListener("click", () => simulateScan(btn.dataset.uid));
        });
    }

    function renderCustomers() {
        let searchQuery = "";

        const draw = () => {
            const rows = state.customers.filter((c) => {
                if (!searchQuery) return true;
                const q = searchQuery.toLowerCase();
                return c.customerName.toLowerCase().includes(q) || c.phone.toLowerCase().includes(q);
            });

            mainContent.innerHTML = `
                <h2 class="section-heading">Customer Management</h2>
                <div class="panel">
                    <div class="form-row">
                        <input class="input" id="cId" type="number" placeholder="Customer ID">
                        <input class="input" id="cName" type="text" placeholder="Customer Name">
                        <input class="input" id="cPhone" type="text" placeholder="Phone">
                        <input class="input" id="cAddress" type="text" placeholder="Address">
                    </div>
                    <div class="form-row">
                        <button class="btn-gold" id="cAdd">Add</button>
                        <button class="btn-gold" id="cUpdate">Update</button>
                        <button class="btn-gold" id="cDelete">Delete</button>
                    </div>
                    <div class="form-row">
                        <input class="input" id="cSearch" type="text" value="${escapeHtml(searchQuery)}" placeholder="Search name / phone">
                        <button class="btn-gold" id="cSearchBtn">Search</button>
                        <button class="btn-secondary" id="cAllBtn">Show All</button>
                    </div>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><th>ID</th><th>Name</th><th>Phone</th><th>Address</th></tr></thead>
                            <tbody>
                                ${rows.map((c) => `
                                    <tr class="cust-row" data-id="${c.customerId}">
                                        <td>${c.customerId}</td>
                                        <td>${escapeHtml(c.customerName)}</td>
                                        <td>${escapeHtml(c.phone)}</td>
                                        <td>${escapeHtml(c.address)}</td>
                                    </tr>
                                `).join("")}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;

            document.querySelectorAll(".cust-row").forEach((tr) => {
                tr.addEventListener("click", () => {
                    const c = state.customers.find((x) => x.customerId === Number(tr.dataset.id));
                    if (!c) return;
                    document.getElementById("cId").value = c.customerId;
                    document.getElementById("cName").value = c.customerName;
                    document.getElementById("cPhone").value = c.phone;
                    document.getElementById("cAddress").value = c.address;
                });
            });

            document.getElementById("cAdd").addEventListener("click", () => {
                const id = Number(document.getElementById("cId").value);
                const name = document.getElementById("cName").value.trim();
                const phone = document.getElementById("cPhone").value.trim();
                const address = document.getElementById("cAddress").value.trim();
                if (!id || !name || !phone || !address) return showToast("Fill all customer fields.");
                if (state.customers.some((c) => c.customerId === id)) return showToast("Customer ID already exists.");
                state.customers.unshift({ customerId: id, customerName: name, phone, address });
                showToast("Customer added in demo preview!");
                draw();
            });

            document.getElementById("cUpdate").addEventListener("click", () => {
                const id = Number(document.getElementById("cId").value);
                const c = state.customers.find((x) => x.customerId === id);
                if (!c) return showToast("Customer ID not found.");
                c.customerName = document.getElementById("cName").value.trim() || c.customerName;
                c.phone = document.getElementById("cPhone").value.trim() || c.phone;
                c.address = document.getElementById("cAddress").value.trim() || c.address;
                showToast("Customer updated!");
                draw();
            });

            document.getElementById("cDelete").addEventListener("click", () => {
                const id = Number(document.getElementById("cId").value);
                const linked = state.pledgedItems.some((p) => p.customerId === id) ||
                    state.rfidCards.some((r) => r.customerId === id);
                if (linked) return showToast("Delete linked pledged items / RFID cards first.");
                state.customers = state.customers.filter((x) => x.customerId !== id);
                showToast("Customer removed from demo preview.");
                draw();
            });

            document.getElementById("cSearchBtn").addEventListener("click", () => {
                searchQuery = document.getElementById("cSearch").value.trim();
                draw();
            });
            document.getElementById("cAllBtn").addEventListener("click", () => {
                searchQuery = "";
                draw();
            });
        };

        draw();
    }

    function renderPledges(titleText) {
        let searchQuery = "";
        let selectedItemId = null;

        const draw = () => {
            const rows = state.pledgedItems.filter((p) => {
                if (!searchQuery) return true;
                const q = searchQuery.toLowerCase();
                return p.itemType.toLowerCase().includes(q) ||
                    p.description.toLowerCase().includes(q) ||
                    String(p.customerId).includes(q);
            });

            mainContent.innerHTML = `
                <h2 class="section-heading">${escapeHtml(titleText)}</h2>
                <div class="panel">
                    <div class="form-row">
                        <input class="input" id="pCid" type="number" placeholder="Customer ID">
                        <select class="select" id="pType">
                            <option value="Gold">Gold</option>
                            <option value="Silver">Silver</option>
                        </select>
                        <input class="input" id="pDesc" type="text" placeholder="Description">
                        <input class="input" id="pWeight" type="number" step="0.01" placeholder="Weight (g)">
                        <input class="input" id="pLoan" type="number" step="0.01" placeholder="Loan Amount">
                        <input class="input" id="pDate" type="date" value="2026-12-09">
                    </div>
                    <div class="form-row">
                        <button class="btn-gold" id="pAdd">Add</button>
                        <button class="btn-gold" id="pUpdate">Update</button>
                        <button class="btn-gold" id="pDelete">Delete</button>
                    </div>
                    <div class="form-row">
                        <input class="input" id="pSearch" type="text" value="${escapeHtml(searchQuery)}" placeholder="Search item">
                        <button class="btn-gold" id="pSearchBtn">Search</button>
                        <button class="btn-secondary" id="pAllBtn">Show All</button>
                    </div>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><th>Customer ID</th><th>Type</th><th>Description</th><th>Weight</th><th>Loan</th><th>Pledge Date</th><th>Due Date</th><th>Status</th></tr></thead>
                            <tbody>
                                ${rows.map((p) => `
                                    <tr class="pledge-row" data-id="${p.itemId}">
                                        <td>${p.customerId}</td>
                                        <td>${escapeHtml(p.itemType)}</td>
                                        <td>${escapeHtml(p.description)}</td>
                                        <td>${Number(p.weight).toFixed(2)} g</td>
                                        <td>${fmtMoney(p.loanAmount)}</td>
                                        <td>${escapeHtml(p.pledgeDate)}</td>
                                        <td>${escapeHtml(p.dueDate)}</td>
                                        <td>${escapeHtml(p.status)}</td>
                                    </tr>
                                `).join("")}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;

            document.querySelectorAll(".pledge-row").forEach((tr) => {
                tr.addEventListener("click", () => {
                    const p = state.pledgedItems.find((x) => x.itemId === Number(tr.dataset.id));
                    if (!p) return;
                    selectedItemId = p.itemId;
                    document.getElementById("pCid").value = p.customerId;
                    document.getElementById("pType").value = p.itemType;
                    document.getElementById("pDesc").value = p.description;
                    document.getElementById("pWeight").value = p.weight;
                    document.getElementById("pLoan").value = p.loanAmount;
                    document.getElementById("pDate").value = p.pledgeDate;
                });
            });

            document.getElementById("pAdd").addEventListener("click", () => {
                const cid = Number(document.getElementById("pCid").value);
                const type = document.getElementById("pType").value;
                const desc = document.getElementById("pDesc").value.trim();
                const weight = Number(document.getElementById("pWeight").value);
                const loan = Number(document.getElementById("pLoan").value);
                const pDate = document.getElementById("pDate").value;
                if (!cid || !desc || weight <= 0 || loan <= 0 || !pDate) return showToast("Fill valid pledged item details.");
                const nextId = state.pledgedItems.reduce((m, x) => Math.max(m, x.itemId), 0) + 1;
                const dueObj = new Date(pDate);
                dueObj.setDate(dueObj.getDate() + 30);
                const due = dueObj.toISOString().slice(0, 10);
                state.pledgedItems.unshift({
                    itemId: nextId, customerId: cid, itemType: type, description: desc,
                    weight, loanAmount: loan, pledgeDate: pDate, goldPurity: 22,
                    goldRatePerGram: 7000, estimatedGoldValue: weight * 7000 * 22 / 24,
                    dueDate: due, status: "PLEDGED"
                });
                showToast("Pledged item added!");
                draw();
            });

            document.getElementById("pUpdate").addEventListener("click", () => {
                const p = state.pledgedItems.find((x) => x.itemId === selectedItemId);
                if (!p) return showToast("Select a pledged item from the table first.");
                p.customerId = Number(document.getElementById("pCid").value);
                p.itemType = document.getElementById("pType").value;
                p.description = document.getElementById("pDesc").value.trim();
                p.weight = Number(document.getElementById("pWeight").value);
                p.loanAmount = Number(document.getElementById("pLoan").value);
                p.pledgeDate = document.getElementById("pDate").value;
                showToast("Pledged item updated!");
                draw();
            });

            document.getElementById("pDelete").addEventListener("click", () => {
                if (!selectedItemId) return showToast("Select a pledged item first.");
                state.pledgedItems = state.pledgedItems.filter((x) => x.itemId !== selectedItemId);
                selectedItemId = null;
                showToast("Pledged item deleted!");
                draw();
            });

            document.getElementById("pSearchBtn").addEventListener("click", () => {
                searchQuery = document.getElementById("pSearch").value.trim();
                draw();
            });
            document.getElementById("pAllBtn").addEventListener("click", () => {
                searchQuery = "";
                draw();
            });
        };

        draw();
    }

    function renderPayments() {
        let searchQuery = "";
        let selectedIndex = -1;

        const draw = () => {
            const rows = state.payments
                .map((p, idx) => ({ ...p, idx }))
                .filter((p) => {
                    if (!searchQuery) return true;
                    const q = searchQuery.toLowerCase();
                    return String(p.customerId).includes(q) ||
                        p.type.toLowerCase().includes(q) ||
                        String(p.amount).includes(q) ||
                        p.date.includes(q);
                });

            mainContent.innerHTML = `
                <h2 class="section-heading">Payment Management</h2>
                <div class="panel">
                    <div class="form-row">
                        <input class="input" id="payCid" type="number" placeholder="Customer ID">
                        <input class="input" id="payAmt" type="number" step="0.01" placeholder="Payment Amount">
                        <select class="select" id="payType">
                            <option value="Interest">Interest</option>
                            <option value="Principal">Principal</option>
                        </select>
                        <input class="input" id="payDate" type="date" value="2026-12-09">
                    </div>
                    <div class="form-row">
                        <button class="btn-gold" id="payAdd">Add</button>
                        <button class="btn-gold" id="payUpdate">Update</button>
                        <button class="btn-gold" id="payDelete">Delete</button>
                    </div>
                    <div class="form-row">
                        <input class="input" id="paySearch" type="text" value="${escapeHtml(searchQuery)}" placeholder="Search payment">
                        <button class="btn-gold" id="paySearchBtn">Search</button>
                        <button class="btn-secondary" id="payAllBtn">Show All</button>
                    </div>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><th>Customer ID</th><th>Amount</th><th>Date</th><th>Type</th></tr></thead>
                            <tbody>
                                ${rows.map((p) => `
                                    <tr class="pay-row" data-idx="${p.idx}">
                                        <td>${p.customerId}</td>
                                        <td>${fmtMoney(p.amount)}</td>
                                        <td>${escapeHtml(p.date)}</td>
                                        <td>${escapeHtml(p.type)}</td>
                                    </tr>
                                `).join("")}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;

            document.querySelectorAll(".pay-row").forEach((tr) => {
                tr.addEventListener("click", () => {
                    selectedIndex = Number(tr.dataset.idx);
                    const p = state.payments[selectedIndex];
                    if (!p) return;
                    document.getElementById("payCid").value = p.customerId;
                    document.getElementById("payAmt").value = p.amount;
                    document.getElementById("payType").value = p.type;
                    document.getElementById("payDate").value = p.date;
                });
            });

            document.getElementById("payAdd").addEventListener("click", () => {
                const cid = Number(document.getElementById("payCid").value);
                const amt = Number(document.getElementById("payAmt").value);
                const type = document.getElementById("payType").value;
                const date = document.getElementById("payDate").value;
                if (!state.customers.some((c) => c.customerId === cid)) return showToast("Customer ID not found.");
                if (amt <= 0 || !date) return showToast("Enter valid amount and date.");
                state.payments.unshift({ customerId: cid, amount: amt, date, type });
                showToast("Payment added!");
                draw();
            });

            document.getElementById("payUpdate").addEventListener("click", () => {
                if (selectedIndex < 0 || !state.payments[selectedIndex]) return showToast("Select a payment first.");
                state.payments[selectedIndex] = {
                    customerId: Number(document.getElementById("payCid").value),
                    amount: Number(document.getElementById("payAmt").value),
                    type: document.getElementById("payType").value,
                    date: document.getElementById("payDate").value
                };
                selectedIndex = -1;
                showToast("Payment updated!");
                draw();
            });

            document.getElementById("payDelete").addEventListener("click", () => {
                if (selectedIndex < 0 || !state.payments[selectedIndex]) return showToast("Select a payment first.");
                state.payments.splice(selectedIndex, 1);
                selectedIndex = -1;
                showToast("Payment deleted!");
                draw();
            });

            document.getElementById("paySearchBtn").addEventListener("click", () => {
                searchQuery = document.getElementById("paySearch").value.trim();
                draw();
            });
            document.getElementById("payAllBtn").addEventListener("click", () => {
                searchQuery = "";
                draw();
            });
        };

        draw();
    }

    function renderRFIDManagement() {
        let lookupResult = "Customer details will appear here.";

        const draw = () => {
            mainContent.innerHTML = `
                <h2 class="section-heading">RFID Management (Owner Controlled)</h2>
                <div class="panel">
                    <div class="form-row">
                        <input class="input" id="rCid" type="number" placeholder="Customer ID">
                        <input class="input" id="rUid" type="text" placeholder="RFID UID (e.g. 72 C7 B8 E3)">
                        <button class="btn-gold" id="rRegister">Register / Activate RFID</button>
                        <button class="btn-gold" id="rRevoke">Block / Deactivate RFID</button>
                    </div>
                    <div class="form-row">
                        <input class="input" id="rSearch" type="text" placeholder="Search RFID UID">
                        <button class="btn-gold" id="rFind">Find Customer</button>
                    </div>
                    <div class="report-box">${escapeHtml(lookupResult).replace(/\n/g, "<br>")}</div>
                </div>

                <div class="panel">
                    <h3 style="font-size:16px;">Registered RFID Cards (Demo Preview)</h3>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><th>RFID ID</th><th>Customer ID</th><th>Card UID</th><th>Status</th><th>Reason</th></tr></thead>
                            <tbody>
                                ${state.rfidCards.map((r) => `
                                    <tr>
                                        <td>${r.rfidId}</td>
                                        <td>${r.customerId}</td>
                                        <td>${escapeHtml(r.cardUid)}</td>
                                        <td><span class="${r.status === "ACTIVE" ? "badge-verified" : "badge-denied"}">${escapeHtml(r.status)}</span></td>
                                        <td>${escapeHtml(r.statusReason || "-")}</td>
                                    </tr>
                                `).join("")}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;

            document.getElementById("rRegister").addEventListener("click", () => {
                const cid = Number(document.getElementById("rCid").value);
                const uid = normalizeUidDisplay(document.getElementById("rUid").value);
                if (!cid || !uid) return showToast("Enter Customer ID and RFID UID.");
                if (!state.customers.some((c) => c.customerId === cid)) return showToast("Customer ID not found.");
                const existing = state.rfidCards.find((r) => canonicalUidKey(r.cardUid) === canonicalUidKey(uid));
                if (existing) {
                    existing.customerId = cid;
                    existing.cardUid = uid;
                    existing.status = "ACTIVE";
                    existing.statusReason = null;
                } else {
                    const nextId = state.rfidCards.reduce((m, r) => Math.max(m, r.rfidId), 0) + 1;
                    state.rfidCards.push({ rfidId: nextId, customerId: cid, cardUid: uid, status: "ACTIVE", statusReason: null });
                }
                showToast("RFID registered / activated!");
                draw();
            });

            document.getElementById("rRevoke").addEventListener("click", () => {
                const target = document.getElementById("rUid").value.trim() || document.getElementById("rSearch").value.trim();
                const key = canonicalUidKey(target);
                const card = state.rfidCards.find((r) => canonicalUidKey(r.cardUid) === key);
                if (!card) return showToast("RFID UID not found.");
                card.status = "DEACTIVATED";
                card.statusReason = "DEACTIVATED BY OWNER";
                showToast(`RFID ${card.cardUid} deactivated.`);
                draw();
            });

            document.getElementById("rFind").addEventListener("click", () => {
                const target = document.getElementById("rSearch").value.trim();
                if (!target) return showToast("Enter RFID UID.");
                const res = verifyUid(target);
                if (!res.registered || !res.customer) {
                    lookupResult = "Unknown RFID card.";
                } else {
                    lookupResult = `Customer ID: ${res.customer.customerId}\nName: ${res.customer.customerName}\nPhone: ${res.customer.phone}\nRFID Status: ${res.cardStatus}`;
                }
                draw();
            });
        };

        draw();
    }

    function renderRFIDHistory() {
        const total = state.scanHistory.length;
        const verifiedCount = state.scanHistory.filter((s) => s.accessStatus === "VERIFIED").length;
        const deniedCount = state.scanHistory.filter((s) => s.accessStatus === "DENIED").length;

        const filtered = state.scanHistory.filter((log) => {
            const statusOk = historyStatusFilter === "ALL" || log.accessStatus === historyStatusFilter;
            if (!statusOk) return false;
            if (!historySearchKeyword) return true;
            const q = historySearchKeyword.toLowerCase();
            const qCompact = q.replace(/[\s:\-]+/g, "");
            const uid = (log.rfidUid || "").toLowerCase();
            const uidCompact = uid.replace(/[\s:\-]+/g, "");
            const name = (log.customerName || "").toLowerCase();
            return uid.includes(q) || (qCompact && uidCompact.includes(qCompact)) || name.includes(q);
        });

        mainContent.innerHTML = `
            <h2 class="section-heading">RFID Access History</h2>
            <div class="kpi-grid">
                <div class="kpi-card"><div class="kpi-label">Total Scans</div><div class="kpi-value">${total}</div></div>
                <div class="kpi-card"><div class="kpi-label">Successful Access</div><div class="kpi-value verified">${verifiedCount}</div></div>
                <div class="kpi-card"><div class="kpi-label">Denied Access</div><div class="kpi-value denied">${deniedCount}</div></div>
            </div>

            <div class="panel">
                <div class="form-row">
                    <input class="input" id="histSearch" type="text" style="min-width:240px;" value="${escapeHtml(historySearchKeyword)}" placeholder="Search UID or customer name">
                    <button class="filter-btn ${historyStatusFilter === "ALL" ? "active" : ""}" data-filter="ALL">All</button>
                    <button class="filter-btn ${historyStatusFilter === "VERIFIED" ? "active" : ""}" data-filter="VERIFIED">VERIFIED</button>
                    <button class="filter-btn ${historyStatusFilter === "DENIED" ? "active" : ""}" data-filter="DENIED">DENIED</button>
                    <button class="btn-gold" id="histRefresh">Refresh</button>
                </div>

                <div class="table-wrap">
                    <table>
                        <thead>
                            <tr>
                                <th>Scan ID</th>
                                <th>RFID UID</th>
                                <th>Customer Name</th>
                                <th>Phone</th>
                                <th>Address</th>
                                <th>Access Status</th>
                                <th>Scan Date &amp; Time</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${filtered.length === 0
                                ? `<tr><td colspan="7" class="muted" style="text-align:center;">No matching scan history records.</td></tr>`
                                : filtered.map((log) => `
                                    <tr>
                                        <td>${log.scanId}</td>
                                        <td>${escapeHtml(log.rfidUid)}</td>
                                        <td>${escapeHtml(log.customerName || "-")}</td>
                                        <td>${escapeHtml(log.phone || "-")}</td>
                                        <td>${escapeHtml(log.address || "-")}</td>
                                        <td><span class="${log.accessStatus === "VERIFIED" ? "badge-verified" : "badge-denied"}">${escapeHtml(log.accessStatus)}</span></td>
                                        <td>${escapeHtml(log.scanDatetime)}</td>
                                    </tr>
                                `).join("")}
                        </tbody>
                    </table>
                </div>
            </div>
        `;

        document.getElementById("histSearch").addEventListener("input", (e) => {
            historySearchKeyword = e.target.value.trim();
            renderRFIDHistory();
            const input = document.getElementById("histSearch");
            if (input) {
                input.focus();
                input.setSelectionRange(input.value.length, input.value.length);
            }
        });
        document.querySelectorAll(".filter-btn").forEach((btn) => {
            btn.addEventListener("click", () => {
                historyStatusFilter = btn.dataset.filter;
                renderRFIDHistory();
            });
        });
        document.getElementById("histRefresh").addEventListener("click", () => {
            renderRFIDHistory();
            showToast("Scan history refreshed.");
        });
    }

    function renderReports() {
        const totalLoans = state.pledgedItems.reduce((acc, i) => acc + Number(i.loanAmount || 0), 0);
        const totalPayments = state.payments.reduce((acc, p) => acc + Number(p.amount || 0), 0);

        mainContent.innerHTML = `
            <h2 class="section-heading">NEZU Reports</h2>
            <div class="panel">
                <div class="report-box">
                    <div><strong>Total Customers:</strong> ${state.customers.length}</div>
                    <div><strong>Total Pledged Items:</strong> ${state.pledgedItems.length}</div>
                    <div><strong>Total Loan Value:</strong> ${fmtMoney(totalLoans)}</div>
                    <div><strong>Total Payments Received:</strong> ${fmtMoney(totalPayments)}</div>
                    <div><strong>Total RFID Scan Logs:</strong> ${state.scanHistory.length}</div>
                </div>
            </div>
        `;
    }

    function renderCurrentPage() {
        document.querySelectorAll(".nav-btn").forEach((b) => {
            b.classList.toggle("active", b.dataset.page === currentPage);
        });

        const titles = {
            dashboard: "Dashboard",
            customers: "Customers",
            pledges: "Pledged Items",
            payments: "Payments",
            inventory: "Pledged Items",
            rfid: "RFID Management",
            history: "RFID Access History",
            reports: "Reports"
        };
        pageTitle.textContent = titles[currentPage] || "Dashboard";

        switch (currentPage) {
            case "customers": renderCustomers(); break;
            case "pledges": renderPledges("Pledged Item Management"); break;
            case "payments": renderPayments(); break;
            case "inventory": renderPledges("Asset Inventory"); break;
            case "rfid": renderRFIDManagement(); break;
            case "history": renderRFIDHistory(); break;
            case "reports": renderReports(); break;
            default: renderDashboard(); break;
        }
    }

    // Navigation & Mobile Drawer
    document.querySelectorAll(".nav-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            currentPage = btn.dataset.page;
            sidebar.classList.remove("open");
            renderCurrentPage();
        });
    });

    document.getElementById("menuToggle").addEventListener("click", () => {
        sidebar.classList.add("open");
    });

    document.getElementById("sidebarClose").addEventListener("click", () => {
        sidebar.classList.remove("open");
    });

    document.getElementById("resetDemoBtn").addEventListener("click", () => {
        state = cloneInitial();
        latestScanResult = null;
        historyStatusFilter = "ALL";
        historySearchKeyword = "";
        showToast("Demo data reset.");
        renderCurrentPage();
    });

    renderCurrentPage();
})();
