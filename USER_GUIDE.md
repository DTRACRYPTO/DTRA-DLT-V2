# DTRA Quantum User Guide: Simple & Detailed Operating Instructions
**Application Version:** 35.0 • **Protocol:** v3 • **Contracts:** v2.1.0  
**Copyright:** © 2026 Safeth Ministries • DTRA Quantum DLT  

---

## Table of Contents
1. [Overview & Screen Navigation](#1-overview--screen-navigation)
2. [Identity Vault, Sovereign Keys & App Lock Setup](#2-identity-vault-sovereign-keys--app-lock-setup)
3. [P2P Mesh, Tor (Orbot) & Mainnet Privacy Controls](#3-p2p-mesh-tor-orbot--mainnet-privacy-controls)
4. [Wallet Operations & Direct Token Purchases](#4-wallet-operations--direct-token-purchases)
5. [Marketplace, Escrow Protection & Product Image NFTs](#5-marketplace-escrow-protection--product-image-nfts)
6. [Live Price Oracle, Public Website & JSON API](#6-live-price-oracle-public-website--json-api)
7. [Ephemeral Private Chat (RAM-Only PGP Messaging)](#7-ephemeral-private-chat-ram-only-pgp-messaging)
8. [Upload Tab: Earning Contribution Credits](#8-upload-tab-earning-contribution-credits)
9. [Ledger Tab: Blocks, Merkle Proofs & Dataset Packaging](#9-ledger-tab-blocks-merkle-proofs--dataset-packaging)
10. [Audit Tab: Chain Verification, Ring Pool Bootstrapping & Benchmarks](#10-audit-tab-chain-verification-ring-pool-bootstrapping--benchmarks)
11. [Pre-Mainnet Checklist & Troubleshooting](#11-pre-mainnet-checklist--troubleshooting)

---

## 1. Overview & Screen Navigation

DTRA Quantum is a sovereign, post-quantum distributed ledger and peer-to-peer communication app. It runs a local 4-node Byzantine Fault Tolerant (BFT) cluster directly on your Android device without relying on centralized servers, accounts, or third-party clouds.

### Screen Layout
- **Top Status Bar (Visible on every tab):**
  - **Left Header:** Displays your active peer display alias, the number of connected peers, and online validator nodes (`4/4 Nodes`).
  - **Chat Bubble Icon:** Opens **Ephemeral PGP Private Chat** (end-to-end encrypted messaging stored strictly in volatile RAM).
  - **Account Gear Icon:** Opens the **Sovereign Identity Vault** where you manage your cryptographic keys, backups, and identity profiles.
- **Main Navigation Tabs (Bottom Bar on phones, Left Navigation Rail on tablets):**
  1. **Upload:** Anonymize and contribute CSV data files to earn SAFETH contribution credits.
  2. **Market:** Browse physical/digital goods, buy via Bitcoin-style HTLC escrow, inspect screenshot-protected Product NFTs, and view live token prices.
  3. **Ledger:** Explore confirmed DAG consensus rounds, verify mathematical SHA3-256 Merkle proofs, mint NFTs, and package encrypted datasets for buyers.
  4. **Wallet:** Inspect token balances (SAFETH Cash, SAFETH Token, DTRA Token), manage rotating privacy addresses, send funds, and buy tokens directly.
  5. **Audit:** Audit all chain hashes, inspect the 10-point privacy checklist, bootstrap the anonymity pool, test tamper detection, and manage P2P validator nodes.

---

## 2. Identity Vault, Sovereign Keys & App Lock Setup

Your cryptographic identity is generated entirely on your device using NIST post-quantum algorithms (ML-DSA-65 signatures, ML-KEM-768 key encapsulation) and OpenPGP.

### Step 2.1: Save Your Offline Identity Backup
1. Tap the **Account Gear Icon** in the top bar to open the **Sovereign Identity Vault**.
2. Tap **Copy Sovereign Identity Backup JSON**.
3. Paste and store this JSON string in a secure, offline password manager or encrypted drive.
   > **Critical:** Your private keys never leave your phone. If your device is lost or wiped without this backup, your funds and validator identity cannot be recovered by anyone.
4. Set a friendly **Display Alias** (e.g., `Alice-Node`) and tap **Save Alias**.
5. *(Genesis Creator Only):* If you are initializing the genesis block for your organization or community, tap **Pin as Genesis Admin Key (One-Time)** to bind treasury control to your hardware key.

### Step 2.2: Configure App Lock, Biometrics & Duress Wipe PIN
1. Open the **Audit** tab from the bottom bar.
2. Tap the **Validators** filter chip at the top of the screen.
3. Scroll down to the **Mainnet Privacy & Vault Hardening** card.
4. Tap **Set PIN & Duress**.
5. Fill in the fields:
   - **Primary Unlock PIN:** Enter a 4 to 12 digit PIN used for daily unlocks.
   - **Optional Duress Wipe PIN:** Enter a separate 4 to 12 digit PIN (must be different from your primary PIN).
   - **Allow Biometric Unlock:** Toggle ON if you wish to unlock with fingerprint or face recognition.
6. Tap **Save Lock**.

#### How the Duress Wipe PIN Works
If you are under physical duress or forced to unlock your device:
- Entering your **Duress PIN** immediately unlocks into a normal-looking, functional app state without triggering any suspicious alarms.
- Behind the scenes, the app instantly:
  1. Zeroizes and wipes all ephemeral RAM chat messages.
  2. Clears local simulation buffers.
  3. Halts the local Price Oracle API server.
  4. Forces **Strict Tor-Only Mode** and suppresses local LAN discovery broadcasts.

---

## 3. P2P Mesh, Tor (Orbot) & Mainnet Privacy Controls

DTRA Quantum forms direct peer-to-peer TCP connections over local Wi-Fi or the Tor onion network.

### Step 3.1: Connect to Tor (Orbot)
1. Go to **Audit** → **Validators**.
2. Find the **Tor / Orbot & I2P Proxy** card.
3. Tap **Connect Orbot** (or **Re-check**):
   - If Orbot is running on your phone with SOCKS5 on port `9050` (or `9150`), the status changes to green **BOUND**.
   - If Orbot is not installed, the app will automatically open the Google Play Store page for Orbot so you can install it, start Tor, and return.

### Step 3.2: Privacy Switches (in Audit → Validators)
- **Strict Tor-Only Kill Switch (Default: OFF):**
  - **When ON:** All direct clearnet and local LAN TCP connections are completely blocked. External HTTPS requests (spot-quotes and blockchain verifications) are forced through Tor SOCKS5 and will fail closed if Orbot is offline.
  - **When OFF:** The app operates in hybrid mode—Tor `.onion` peers route via Tor, while local Wi-Fi peers sync directly over high-speed local TCP.
- **Suppress LAN mDNS Broadcasts:**
  - Turn **ON** when connected to untrusted public Wi-Fi networks (cafes, airports) to prevent your device from advertising `_dtra-pqc._tcp.` services.
- **Dandelion++ Cover Traffic (Default: ON):**
  - Automatically emits jittered, fixed-size decoy envelopes over the P2P mesh to prevent traffic analysis and metadata sniffing.

### Step 3.3: Pairing with Another Device
1. On **Phone A:** Go to **Audit** → **Validators**. Tap the tiny QR code under **My P2P Invite QR** to enlarge it, or tap **Copy My dtra-peer:// Invite**.
2. On **Phone B:** Go to **Audit** → **Validators**:
   - Tap the **QR Scanner Icon** next to *Connect Peer*, scan Phone A's screen, and tap **Connect Peer**; OR
   - Paste Phone A's `dtra-peer://...` link into the input box and tap **Connect Peer**.
3. Once connected, the top bar will update your peer count and begin syncing blocks automatically.

---

## 4. Wallet Operations & Direct Token Purchases

Open the **Wallet** tab from the bottom bar.

### Step 4.1: Understanding Your Balances & Addresses
- **SAFETH Cash:** Micro-payment currency pegged at $0.10 USD.
- **SAFETH Token (SFT):** Utility token pegged at $1.00 USD.
- **DTRA Token:** Governance and network token starting at $10.00+ USD.
- **Permanent Address:** Your long-term `dtra-pq1...` address, ideal for known contacts.
- **Rotating Privacy Address:** A fresh one-time receiving address. Tap **Rotate** anytime to generate a new address. Funds sent to old rotating addresses remain credited to your balance.

### Step 4.2: Sending Tokens Privately
1. Keep the **Privacy Default-ON (DAG Ring + ML-KEM-768)** switch enabled (default). This uses ML-LSAG ring signatures with decoy ledger outputs and encrypted memos.
2. Select your token (**SAFETH**, **SFT**, or **DTRA**).
3. Paste the recipient's `dtra-pq1...` address, tap a connected peer chip, or tap the QR scanner icon.
4. Enter the amount and an optional memo.
5. Tap **Send**. A standard 0.0001 network reserve fee is deducted automatically.

### Step 4.3: Buying Tokens Directly
1. Scroll to the **Buy Tokens Directly** card in the **Wallet** tab.
2. **Step 1:** Select the token you wish to purchase (`SAFETH Cash`, `SAFETH Token`, or `DTRA Token`).
3. **Step 2:** Select your preferred payment rail:
   - **Cash App ($Safeth):** Enter your USD amount. Tap **Pay via Cash App** to open Cash App pre-filled. **You must copy the Order Memo (`DTRA-...`) and paste it into the Cash App note** so the payment matches your order.
   - **Bitcoin (BTC):** Copy the treasury BTC address and the exact Order Memo. Send the required BTC from your wallet, then paste your 64-character transaction hash into the verification field to settle on-chain.
   - **Hedera (HBAR):** Copy the Hedera Account ID and Order Memo, transfer via your Hedera wallet, and submit your transaction ID (`0.0.x@seconds.nanos`).
   - **Ethereum (ETH):** Copy the ETH treasury address and Order Memo, transfer from your Web3 wallet, and paste the transaction hash.
   - **Debit/Credit Card:** Tap the card option to launch the secure checkout flow.

---

## 5. Marketplace, Escrow Protection & Product Image NFTs

Open the **Market** tab from the bottom bar.

### Step 5.1: Buying an Item with Escrow
1. Under the **Browse** sub-tab, locate the listing you want.
2. Tap **Buy with Escrow**.
3. Your payment is locked in a cryptographic Hash Time-Locked Contract (HTLC) held by the validator consensus—the seller does not receive your funds yet.
4. Switch to the **Escrows** sub-tab:
   - You can track the status: `FUNDED_LOCKED` → `IN_TRANSIT` → `DELIVERED_AWAITING_PGP`.
   - *Privacy:* Shipping tracking numbers are salted with SHA3-256 and encrypted for the buyer only.
5. Once your package arrives:
   - Tap **Positive Feedback** (rate 1–5 stars and leave an optional review).
   - This automatically settles payment to the seller, transfers ownership of the item's **Product Image NFT** to your wallet, and **permanently purges all shipping tracking data from the ledger**.
   - If there is a problem, submit negative feedback or request a **Refund** during dispute review.

### Step 5.2: Selling an Item
1. Open the **Sell** sub-tab inside **Market**.
2. Add product imagery using:
   - **Take Photo:** Captures via camera directly into encrypted vault storage.
   - **Upload Photo:** Selects an existing photo via Android Photo Picker.
   - **Generate Product Card:** Creates an official watermarked cryptographic card.
3. Enter the **Title**, **Category**, **Description**, and **Price in SAFETH**.
4. *(Recommended):* Check **Anonymous Listing** to discard long-term node IDs and use a fresh one-time ephemeral identity for the listing.
5. Tap **Create Listing**. The item is minted as an anti-screenshot Product NFT and broadcast to all connected peers.

---

## 6. Live Price Oracle, Public Website & JSON API

At the top of the **Market** tab, you will find the **Live Token Price Oracle** card.

### Step 6.1: Viewing the Website & HTML Preview
- **Preview Site:** Opens the DTRA Quantum storefront interface directly inside the app.
- **Open in Browser:** Launches the local HTTP server and opens `http://127.0.0.1:8787/site` in your default web browser.

### Step 6.2: Using the Price API
- Tap **Start API** to start the local REST endpoint on port `8787`.
- Available endpoints:
  - `GET /api/v1/prices` — Full pricing JSON payload with supply, demand regime, and peg status.
  - `GET /ticker` — Compact plaintext price summary.
  - `GET /health` — Node uptime and consensus round status.
  - `GET /site` — Complete standalone HTML site.
- **Price Update Schedule:**
  - `SAFETH Cash` and `SAFETH Token` update once every **24 hours**.
  - `DTRA Token` updates every **2 hours** based on live DAG supply and demand volume.
- **LAN Exposure Switch:**
  - By default, the API binds strictly to `127.0.0.1` (loopback only) so no other devices on your local Wi-Fi can connect.
  - Toggle **Expose Price API to LAN** ON only if you want other computers on your local Wi-Fi network to query your node's API.

---

## 7. Ephemeral Private Chat (RAM-Only PGP Messaging)

Access chat anytime by tapping the **Chat Bubble Icon** in the top bar.

### Step 7.1: Sending Self-Destructing Messages
1. Select an existing peer from the list, or tap **Add Peer URI** to enter a peer link.
2. Choose your **Self-Destruct Timer (TTL)** (e.g., 30 seconds, 5 minutes, 1 hour, or 24 hours).
3. *(Optional):* Toggle **Burn After Read** ON so the message self-destructs immediately once opened.
4. Type your message and tap **Send**.
   - Your keyboard is automatically locked into **Incognito Mode** (`IME_FLAG_NO_PERSONALIZED_LEARNING`) so your keystrokes are never saved by your keyboard app.
   - All messages exist **strictly in volatile device RAM**. They are never written to SQLite, shared preferences, or device storage.
   - Screen recording and screenshot capture are blocked by the OS (`FLAG_SECURE`).

### Step 7.2: Wiping Conversations
- Tap **Wipe Thread** to send a cryptographic erasure signal to the peer and wipe the conversation locally.
- Tap **Panic Wipe** at the top right to instantly overwrite every chat buffer in RAM with zeros.

---

## 8. Upload Tab: Earning Contribution Credits

Open the **Upload** tab from the bottom bar.

1. Select your platform preset (Amazon, Uber, Spotify, Netflix, YouTube, etc.).
2. Tap **Pick Real CSV File** to import an exported data file, or tap **Load Sample CSV**.
3. The parser sanitizes and strips all personally identifiable columns (names, phone numbers, credit cards, emails) locally before hashing.
4. Review the sanitized summary, row count, and estimated SAFETH contribution credits.
5. Select a validator node from the dropdown.
6. Tap **Sign (PQC) & Settle Instantly** (or tap submit to mempool and **Seal DAG Consensus Round**) to record the contribution on the ledger and receive SAFETH credits.

---

## 9. Ledger Tab: Blocks, Merkle Proofs & Dataset Packaging

Open the **Ledger** tab from the bottom bar.

### Step 9.1: DAG Consensus Rounds
- Browse confirmed rounds and blocks sealed by the BFT validator quorum.
- Tap **Verify SHA3-256 Merkle Proof** on any record to view its complete Merkle branch and verify mathematically that the record has not been altered since block creation.
- Tap **Send Instant SAFETH Micropayment** for quick, one-click peer payments.

### Step 9.2: Dataset Packaging & Buyer Bundles
- Under the dataset section, tap **Sell & Encrypt for Buyer (ML-KEM-768)** to encrypt anonymized data contributions for a specific buyer's public key.

### Step 9.3: PQC NFTs Sub-Tab
- View screenshot-protected Product NFTs.
- Tap **View Protected Image NFT (FLAG_SECURE)** to display the decrypted image with a dynamic ownership watermark under hardware screenshot protection.
- Tap **Transfer NFT** to transfer ownership of an item to another `dtra-pq1...` address.

---

## 10. Audit Tab: Chain Verification, Ring Pool Bootstrapping & Benchmarks

Open the **Audit** tab from the bottom bar.

### Step 10.1: Cryptographic Chain Audit
- Tap **Run Full Audit** to verify:
  1. Block hash integrity across all rounds.
  2. Merkle roots for all transactions.
  3. ML-DSA-65 post-quantum quorum signatures.
  4. Global DAG Ring key-image uniqueness (double-spend protection).

### Step 10.2: Bootstrapping the Anonymity Pool
- Under the **DAG Ring Anonymity & Parity Gate** card, observe your **Eligible Spend Pool Outputs**.
- If your node is fresh and shows `PENDING_POOL` (under 2,000 outputs):
  - Tap **Bootstrap Ring Pool (+25 Canonical Outputs)**.
  - This seals real, canonical `ML-LSAG + SHA3-256` ring-proved transfer records into the ledger to legitimately increase pool depth and advance Gamma calibration without fabricating metrics.

### Step 10.3: Tamper Detection Lab
- The card displays sample sealed ledger records.
- Tap **Tamper** on a record to simulate byte corruption in the local SQLite database.
- Tap **Run Full Audit** to watch the auditor immediately detect and flag the tamper.
- Tap **Restore** to repair the record.

### Step 10.4: On-Device PQC Benchmarks
- Tap **Run On-Device PQC Benchmarks** to measure exact execution times (in milliseconds) for NIST ML-KEM-768 key encapsulation/decapsulation and ML-DSA-65 signing/verification on your device hardware.

---

## 11. Pre-Mainnet Checklist & Troubleshooting

### Pre-Mainnet Security Checklist
- [ ] Export and securely store your **Identity Backup JSON** from the Identity Vault.
- [ ] Set your **Primary PIN** and **Duress Wipe PIN** in **Audit → Validators**.
- [ ] Install **Orbot**, connect proxy (`BOUND`), and turn ON **Strict Tor-Only Mode** if operating on untrusted networks.
- [ ] Verify that **Expose Price API to LAN** remains **OFF** unless intentionally broadcasting to local Wi-Fi devices.
- [ ] Confirm that **View-Key Delegation** remains **OFF** in your Identity Vault unless a read-only auditor is explicitly required.

### Frequently Asked Questions & Troubleshooting

| Issue | Cause | Solution |
| :--- | :--- | :--- |
| **Orbot shows "NO PROXY" or "UNBOUND"** | Orbot is not running or SOCKS5 port is not 9050. | Open Orbot, tap the big Start button, ensure VPN or SOCKS mode is active, then return to DTRA Quantum and tap **Connect Orbot / Re-check**. |
| **External quotes or HTTPS requests fail** | Strict Tor-Only Kill Switch is ON while Tor is unbound. | Either start Orbot so traffic can route through Tor, or temporarily turn off the Strict Tor-Only switch in Audit → Validators. |
| **Cannot connect to peer on same Wi-Fi** | Local mDNS broadcasts are suppressed or phones are on different subnets. | Turn OFF "Suppress LAN mDNS Broadcasts" in Audit → Validators, or connect directly using Phone A's `dtra-peer://...` invite string. |
| **Forgot Primary Unlock PIN** | App Lock prevents unauthorized entry. | If biometrics are enabled, authenticate with your fingerprint or face. Otherwise, clear app storage and restore your wallet from your offline **Identity Backup JSON**. |
| **Price API URL unreachable from another device** | Server is bound to loopback `127.0.0.1` by default. | In Market, flip **Expose Price API to LAN** to ON. Use the IP address shown (e.g., `http://192.168.1.x:8787/api/v1/prices`). |
