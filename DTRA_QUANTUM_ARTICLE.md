# DTRA Quantum v35.0: Exchange Price Oracle API, Orbot Tor Connectivity, Post-Quantum Range Proofs, and Production Release Readiness

**By Rev. Joseph W. Lathus — Safeth Ministries**  
*Protocol Overview & Mainnet Release Report — DTRA Sovereign P2P Mainnet (`dtra-pqc-p2p-mainnet-v1` • `0.0.1464649`)*  
*December 20, 2026 • Android Build v35.0 (`versionCode = 35`, `com.aistudio.dtraquantum.vqxkzm`) • Contracts v2.1.0 • Whitepaper v18.0 • © 2026 Safeth Ministries*

---

## Introduction: Shipping a Sovereign, Exchange-Ready Mainnet Build

Good privacy and ledger engineering doesn't stop at cryptography—every guarantee must hold up in live tests, on real devices behind Orbot/Tor, and when external exchanges query token prices.

**DTRA Quantum v35.0**—built by **Safeth Ministries** for Android 7.0+ (`minSdk = 24`, `targetSdk = 37`) with reproducible **Android (`./build-android.sh`)** and **Windows (`build-windows.bat`)** builds and automated **GitHub Releases** APK/AAB + `SHA256SUMS.txt` publishing—eliminates centralized cloud backends completely (no Firebase, no Firestore, no Google Sign-In). Every device runs **four post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768`) over a PQ-encrypted TCP + LAN NSD + hardened Dandelion++ mesh.

This mainnet release adds and verifies:
1. **Exchange-Readable Price Oracle HTTP API (`PriceOracleApiServer` + `docs/api/v1/prices.json`)**,
2. **Reliable Orbot / Tor & I2P RFC 1928 SOCKS5 Connectivity + Private LAN Bypass (`OrbotHelper` + `DtraP2pMeshEngine`)**,
3. **Zero-Knowledge SIS Range Proofs (`DTRA-PQ-BITRANGE-SIS-V1`) & Mutually Authenticated PQ P2P Sockets (`DTRA-P2P-PQCHAN-V1`)**,
4. **Pinned PQC Treasury Keys, Atomic 1x-Use Genesis Launch, Permanent Address Expandable QR + CameraX Scanner, & Non-Destructive Room Upgrades (`v1..v6`)**, and
5. **Completed In-House Audits (`docs/IN_HOUSE_AUDIT_REPORT.md`, Parity Gate Item #9 `IN-HOUSE DONE`)** alongside **R8-minified production APK/AAB releases**.

---

## 1. Exchange-Readable Price Oracle API (`dtra-price-oracle-v1`)

To let exchanges, aggregators, and external dashboards read live DTRA-DLT USD quotes directly without custom SDK code, **DTRA Quantum v35.0** embeds a lightweight, **read-only HTTP/1.1 JSON server (`PriceOracleApiServer.kt`)** on port **`8787`**, controlled directly from **Market → Live Token Price Oracle → Exchange Price API** (`Start API` / `Stop API` + one-tap `Copy` URL):

| Symbol | Token Name | USD Rate | Model | Contract Address |
|---|---|---|---|---|
| **`SAFETH`** | Safeth Cash | **`$0.10`** | Fixed USD peg (`FIXED_USD_PEG`) | `0.0.1464649-CASH` |
| **`SFT`** | Safeth Token | **`$1.00`** | Fixed USD peg (`FIXED_USD_PEG`) | `0.0.1464649-SFT` |
| **`DTRA`** | DTRA Token | **`$10.00` base** | Dynamic DAG supply/demand (`$1.00–$100.00`) | `0.0.1464649-DTRA-T` |

### Endpoints & Distribution
- **`GET /api/v1/prices`** — Full oracle payload with `prices` map, `tokens` supply/peg details, and `tickers`.
- **`GET /api/v1/prices/{symbol}`** — Single-token quote (`SAFETH`, `SFT`, or `DTRA`, case-insensitive; `404` otherwise).
- **`GET /api/v1/ticker`** — Compact symbol-to-USD ticker map (`{"SAFETH":0.1,"SFT":1.0,"DTRA":10.0}`).
- **`GET /api/v1/health`** — Health status and route discovery; `OPTIONS` returns CORS `204`; write methods return `405 Method Not Allowed`.
- **24/7 Public HTTPS Feed for External Exchanges:** Mobile devices sit behind NAT and sleep, so the repository also ships [`docs/api/v1/prices.json`](docs/api/v1/prices.json) (servable directly over HTTPS via GitHub Pages) and TLS reverse-proxy setup guidance in [`docs/PRICE_ORACLE_API.md`](docs/PRICE_ORACLE_API.md) for continuous dynamic `DTRA` quotes.

---

## 2. Orbot / Tor Connectivity That Works With Mainnet & Wi-Fi Mesh

On Android 11+, package visibility rules and local-LAN routing nuances often cause Tor integrations to either fail silently or break local peer sync. Release **v35.0** fixes both:

1. **Real RFC 1928 SOCKS5 Handshake Probe:** `DtraP2pMeshEngine.probeAndBindLocalOnionProxy()` sends an actual RFC 1928 greeting (`0x05, 0x01, 0x00` expecting `0x05, 0x00`) across `127.0.0.1:9050` (Orbot), `[::1]:9050`, `:9150`, and `127.0.0.1:4447` (I2P), rejecting non-SOCKS5 listeners rather than binding false positives.
2. **Automatic Background & Resume Detection:** A background loop re-probes every `15s` when unbound (`30s` when bound), and `MainActivity` automatically re-probes on `ON_RESUME` when switching back from Orbot.
3. **One-Tap Wake & Connect (`OrbotHelper.kt`):** `<queries>` entries in `AndroidManifest.xml` allow detecting `org.torproject.android` (Orbot) and `net.i2p.android.router` (I2P). Tapping **Connect Orbot / Re-check** in either the **Audit** or **Nodes** screen dispatches Orbot's `START` broadcast, polls for `:9050`, and opens Orbot directly if manual approval is needed.
4. **Private LAN Bypass + DNS-Leak Prevention:** `.onion`, `.b32.i2p`, and public clear-net hosts route through SOCKS5 using **`InetSocketAddress.createUnresolved(...)`** (preventing DNS leaks), while loopback and private RFC1918 Wi-Fi addresses (`10.x`, `172.16–31.x`, `192.168.x`, `169.254.x`, `.local`) stay on direct PQ-encrypted TCP so local mesh sync continues seamlessly even while Tor is active.

---

## 3. Mainnet Security Hardening & In-House Audit Completion

1. **Real Zero-Knowledge Range & Balance Proofs (`PqRangeProofEngine`):** Replaces simulated norms with **`DTRA-PQ-BITRANGE-SIS-V1`** — 64-bit CDS 1-out-of-2 Fiat-Shamir OR-proofs over $R_Q = \mathbb{Z}_Q[X]/(X^{16}+1)$ ($Q = 2^{127}-1$, $K=3$), exact homomorphic bit-tie, and short-norm balance Sigma proofs (`prove=304.9 ms`, `verify=120.1 ms`), unifying all unspent outputs per asset into a single anonymity pool and rejecting legacy simulated proofs unconditionally.
2. **Mutually Authenticated PQ P2P Channel (`P2pSecureChannel`):** Secures all P2P TCP sockets with **`DTRA-P2P-PQCHAN-V1`** — ephemeral `ML-KEM-768` forward secrecy, mutual `ML-DSA` transcript signatures binding `peerId` to signing key, directional `AES-256-GCM` framing with 64-bit monotonic nonces and AAD, and an 8 MiB frame cap. Mainnet 3-of-4 threshold resets accept votes strictly from PQ-authenticated live peers.
3. **Pinned PQC Treasury Admin & 1x-Use Genesis Launch:** Replaces mutable email-alias admin checks with SHA3-256 pinned `ML-DSA` public keys enforced across UI, smart contracts, and consensus replay (`TOKEN_LAUNCH`, `TOKEN_MINT`, `TREASURY_SEND`). The atomic **1x-Use Mainnet Genesis Launch** button pins the genesis key, launches `SAFETH`, `SFT`, and `DTRA`, and deploys all 5 contracts before permanently locking.
4. **Non-Destructive Room Upgrades, QR & R8 Release Hardening:** Replaces destructive Room migration fallback with idempotent `MIGRATION_1_2 .. MIGRATION_5_6`, adds expandable tiny permanent-address QR codes + CameraX scanner, enables R8 release minification, and documents completed in-house verification in [`docs/IN_HOUSE_AUDIT_REPORT.md`](docs/IN_HOUSE_AUDIT_REPORT.md) (**Parity Gate Item #9: `IN-HOUSE DONE`** — transparently noting independent external IACR ePrint / NIST PQC Forum review remains open).

---

## 4. Production Releases, Smart Contracts v2.1.0 & Verified Checks

All five contracts remain synchronized at **v2.1.0** (`DtraProductMarketV1`, `DtraEscrowTrackFeedbackV1`, `DtraCsvSafethSwapV1`, `DtraWalletVaultV1`, `DtraConfidentialPrivacyV1`) and run natively on-device in compiled Kotlin via `DtraSmartContractEngine` without requiring bytecode redeployment on app upgrades.

- **Production GitHub Releases (`.github/workflows/build.yml` + `INSTALL.md`):** Pushing a `v*` tag triggers unit tests, `lintDebug`, R8 release compilation of signed **APK (`8.7 MB`)** + **AAB (`13 MB`)**, `SHA256SUMS.txt` generation, and automatic publishing to **GitHub Releases**.
- **Verified Automated Suite (December 20, 2026):** **80 / 80 unit & Robolectric tests passing (`0` failures, `0` errors, `0` skipped across 17 suites)**, **0 Android Lint errors** (API 24+ verified), and clean R8 APK & AAB builds.

*© 2026 Safeth Ministries. All Rights Reserved.*
