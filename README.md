# DTRA Quantum

**Sovereign P2P Post-Quantum DAG Ledger, Primary SHA3 Hash-Ring, LaBRADOR Lattice Range Proofs, Dynamic Ring Scaling (16–128), Smart Contracts v2.1.0, and Zero-Trace Ephemeral Commerce**

[![App Version](https://img.shields.io/badge/App-v35.0-0ea5e9)](#version--status)
[![Contracts](https://img.shields.io/badge/Contracts-v2.1.0-10b981)](#smart-contract-suite-v210)
[![Whitepaper](https://img.shields.io/badge/Whitepaper-v18.0-6366f1)](WHITEPAPER.md)
[![User Guide](https://img.shields.io/badge/User%20Guide-Complete-0ea5e9)](USER_GUIDE.md)
[![Tests](https://img.shields.io/badge/Unit%20Tests-92%20passing%20(19%20suites)-22c55e)](#build--test)

> **Organization:** Safeth Ministries  
> **Author:** Rev. Joseph W. Lathus (`JoeTattooski@gmail.com`)  
> **Application ID:** `com.aistudio.dtraquantum.vqxkzm`  
> **Network Scope:** `dtra-pqc-p2p-mainnet-v1`  
> **Copyright:** © 2026 Safeth Ministries. All Rights Reserved.

---

## Overview

**DTRA Quantum** is a native Android (Kotlin + Jetpack Compose + Material 3) sovereign peer-to-peer distributed ledger workbench built around post-quantum cryptography, privacy-by-default transactions, and ephemeral zero-trace messaging.

Every device runs a local 4-validator DAG node set alongside an encrypted sovereign identity vault, LAN/TCP P2P mesh sync, hardened Dandelion++ propagation, a five-contract smart contract runtime, and an on-device Audit & Parity Gate screen that surfaces honest live status for every privacy and readiness claim.

---

## Key Features

### Post-Quantum Cryptography & Hardened Ring Privacy
- **NIST PQC Primitives:** FIPS 204 **ML-DSA-65 / ML-DSA-87**, FIPS 205 **SLH-DSA-128F**, FIPS 203 **ML-KEM-768**, and FIPS 202 **SHA3-256**.
- **Primary SHA3-256 Hash-Ring Architecture:** Anonymity and double-spend linkability rest on unconditionally verifiable NIST FIPS 202 SHA3-256 (`DTRA-HASH-RING-PRIMARY-SHA3-V1`), auditable in pure SHA3-256 without loading lattice code; cyclotomic polynomial ring `ML-LSAG v2` acts as the post-quantum lattice algebraic zero-knowledge layer.
- **LaBRADOR Lattice Range Proofs & Unified Pool (SHIPPED LIVE):** Module-LWE 64-bit zero-knowledge range proofs ($0 \le v < 2^{64}$) and balance conservation norm verification ($\|z\|_\infty \le 32{,}739$). Eliminates discrete denomination bucket partitioning and unifies all unspent outputs of an asset into a **single unified anonymity pool**.
- **Dynamic Ring Sizing (16 to 128):** Scales target ring size dynamically with pool depth ($< 2{,}000 \to 16, 2{,}000 \to 32, 4{,}000 \to 48, 8{,}000 \to 64, 16{,}000 \to 96, \ge 32{,}000 \to 128$), strictly surpassing Monero's fixed 16.
- **Canonical Per-Coin Nullifiers:** Consensus recomputes `spendNonce = SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)` — user-supplied nonces are ignored so double-spends on the same output always collide.
- **Separated Ring Types:** Strict separation between **`SPEND`** rings (ledger-verifiable unspent outputs) and **`ATTESTATION`** rings (validator/metadata identities).
- **Deterministic Gamma-Age Decoy Sampling:** `GAMMA-AGE-V1` (`shape = 19.28`, `rate = 1.61` — explicitly flagged as an *unvalidated Monero prior* pending calibration), and `samplerVersion` bound directly into the ring envelope and primary hash digest.
- **Default-ON Privacy & Key Vault:** Android Keystore/StrongBox AES-256-GCM identity vault wrapper (with graceful JVM test fallback), `PBKDF2WithHmacSHA256` + AES-256-GCM encrypted export, and view-key delegation strictly **OFF** by default.

### Hardened P2P Mesh & Transport
- **Hardened Dandelion++:** Removes `originPeerId`, uses rotating per-hop `rendezvousTag`, randomized stem lengths (`2..4`) and hop delays, and fixed-bucket packet padding.
- **Stem-Capture Adversary Bound:** Displays the exact first-hop capture probability (`p₁ = k/N`) and union bound labeled explicitly as **`STEM-CAPTURE UPPER_BOUND ≤ 1 - (1 - k/N)^h`** (stem-hop capture only; excludes timing correlation, fluff-phase correlation, and non-uniform graph topologies).
- **Hybrid Tor / I2P SOCKS5 Probing:** Auto-probes local Orbot (`:9050`) and I2P (`:4447`) SOCKS5 endpoints and reports `PENDING_TRANSPORT` honestly when unbound. Outbound `.onion` / `.b32.i2p` dials fail cleanly per-call while **LAN / clear-net TCP sync continues uninterrupted**.
- **RAM-Only Ephemeral PGP Chat:** ML-KEM-768 + ML-DSA-65 P2P messaging held in RAM-only `CharArray` buffers with a strict 14-day maximum self-destruct TTL, burn-after-read, and `FLAG_SECURE` + Recents screenshot blocking.

### Marketplace, Escrow & Automatic Tracking Deletion
- **Default-ON Anonymous Listings:** Per-trade ephemeral listing keys, custom merchant categories, and `FLAG_SECURE` Product Image NFTs.
- **Privacy-Preserving Escrow:** 2-of-3 HTLC escrow using salted **SHA3-256 tracking commitments** (`tracking_hash=...`) and ML-KEM-768 preimage sealing — no plaintext tracking numbers on ledger blocks or P2P snapshots.
- **Auto-Delete on Positive Feedback:** Positive feedback confirmation automatically deletes all tracking information and signals RAM-only ephemeral chat wipe on release.

### Multi-Token Treasury, Price Oracle & Direct Purchase Rails
- **Tokens:** `SAFETH` Cash (`$0.10` anchor), `SFT` (`$1.00` anchor), and `DTRA` (`$10+` Oracle anchor) with denomination bucket metadata and admin one-click genesis launch.
- **Real CSV-to-SAFETH Exchange:** Processes real exported CSV files only, with SHA3-256 PII redaction and anti-replay digest blocking.
- **Direct Purchase Rails:** Public receiving addresses for BTC, HBAR, ETH, Cash App (`$Safeth`), or optional hosted PCI-compliant fiat on-ramp checkout configured via environment secrets.

---

## Smart Contract Suite (v2.1.0)

Contracts run natively inside the Android app via `DtraContractRegistry` and `DtraSmartContractEngine`. Full ABI manifests live in [`contracts/`](contracts/README.md).

| Contract | Address | Category | Highlights |
|---|---|---|---|
| **DtraProductMarketV1** | `0.0.1464649-MKT` | Marketplace | Default-ON anonymity, ephemeral listing keys, custom categories, `FLAG_SECURE` Image NFTs |
| **DtraEscrowTrackFeedbackV1** | `0.0.1464649-ESC` | Escrow | Salted SHA3-256 tracking commitments, auto-delete all tracking data on positive feedback, RAM chat wipe |
| **DtraCsvSafethSwapV1** | `0.0.1464649-CSV` | Exchange | Real CSV only, SHA3 PII redaction, anti-replay digests, SAFETH minting |
| **DtraWalletVaultV1** | `0.0.1464649-WLT` | Treasury | Multi-token treasury, denomination buckets, oracle anchors, one-click genesis launch |
| **DtraConfidentialPrivacyV1** | `0.0.1464649-ZKP` | Privacy | `verifyLatticeRangeProof` (LaBRADOR 64-bit non-negativity & balance check), canonical nullifiers, dynamic ring scaling up to 128, primary SHA3 hash ring |

### Mainnet Threshold Reset & Redeploy
On mainnet (`isMainnetMode = true`), resetting runtime caches (`spentKeyImages`, `seenDatasetDigests`, adaptive gas limits) and redeploying all five `v2.1.0` contracts requires **3-of-4 DISTINCT live P2P device peer PQC signatures** (`DTRA-THRESHOLD-RESET-V2`, deduplicated by `devicePeerId` and network endpoint). A `devicePeerId` vote is only accepted if the signing key is currently established as a live P2P peer; a device's four local validators or multiple profiles on one network endpoint count as **1 vote**. Single-device bypass (`isMainnetMode = false`) is dev/test-only (`DEV_ONLY_UNPROTECTED_RESET`).

---

## Honest Readiness & Gate Status

This project discloses open cryptographic and network gates rather than overclaiming:

| Gate / Mechanism | Current Status |
|---|---|
| Canonical per-coin nullifier & separated `SPEND`/`ATTESTATION` rings | `VERIFIED` (unit-tested) |
| Primary SHA3-256 hash ring (`DTRA-HASH-RING-PRIMARY-SHA3-V1` + `samplerVersion`) | `VERIFIED` (unit-tested) |
| LaBRADOR lattice range proofs & unified single pool | `LIVE (PASS)` (Item 3 in Parity Gate) |
| Dynamic ring size scaling (16 to 128) | `VERIFIED` (unit-tested) |
| Cross-device 3-of-4 mainnet reset quorum (`DTRA-THRESHOLD-RESET-V2`) | `VERIFIED` (intra-device 4/4 & spoofed IDs rejected) |
| Automatic deletion of tracking info on positive feedback | `VERIFIED` |
| Eligible spend-pool threshold (`2,000` outputs per asset) | `BOOTSTRAPPING` (honest `PENDING_POOL` banner shown until met) |
| Gamma decoy parameters (`19.28` / `1.61`) | `INHERITED_MONERO_PRIOR` (gates: `500` global / `200` per-bucket samples) |
| Tor (`:9050`) / I2P (`:4447`) SOCKS5 overlay transport | `PENDING_TRANSPORT` when unbound (LAN/clear-net continues) |
| Passive adversary stem-capture formula | Labeled conservative `STEM-CAPTURE UPPER_BOUND` (`1 - (1 - k/N)^h`) |
| In-house audit & external cryptographic review | `IN-HOUSE DONE` ([`docs/IN_HOUSE_AUDIT_REPORT.md`](docs/IN_HOUSE_AUDIT_REPORT.md)); external review open (IACR ePrint / NIST PQC Forum; [`docs/EXTERNAL_AUDIT_PACKET.md`](docs/EXTERNAL_AUDIT_PACKET.md)) |

---

## Repository Structure

```text
.
├── app/
│   ├── build.gradle.kts                      # Android app config (App v35.0, minSdk 24, targetSdk 37)
│   └── src/
│       ├── main/java/com/example/
│       │   ├── audio/                        # Audio utilities
│       │   ├── cloud/                        # Optional cloud sync helpers
│       │   ├── crypto/                       # PQC, ML-LSAG v2 rings, HashRingPrimary, PqRangeProofEngine, Keystore vault
│       │   ├── data/                         # Room database, DAOs, repositories, encrypted export
│       │   ├── dlt/                          # Consensus engine, smart contract engine & 5 v2.1.0 contracts
│       │   ├── notifications/                # Local notifications
│       │   ├── p2p/                          # Sovereign P2P mesh, P2pSecureChannel, Dandelion++, Tor/I2P SOCKS5 probe
│       │   ├── ui/                           # Jetpack Compose screens (Upload, Market, Ledger, Wallet, Audit) & ViewModel
│       │   └── MainActivity.kt
│       └── test/java/com/example/            # 17 JUnit / Robolectric test suites (80 tests)
├── contracts/                                # v2.1.0 JSON ABI specs & contracts/README.md
├── docs/
│   ├── IN_HOUSE_AUDIT_REPORT.md              # Completed in-house audit report (74/74 tests, 0 lint errors)
│   └── EXTERNAL_AUDIT_PACKET.md              # External review packet & submission receipt ledger
├── .env.example                              # Public receiving address & optional RPC/on-ramp placeholders
├── WHITEPAPER.md / WHITEPAPER.pdf            # Technical White Paper (v18.0, App v35.0)
├── DTRA_QUANTUM_ARTICLE.md / .pdf            # Technical overview article (v35.0)
├── USER_GUIDE.md / USER_GUIDE.pdf            # End-user operating manual & privacy guide (v35.0)
├── build-android.sh / build-windows.bat      # Convenience debug & release Android build scripts
└── settings.gradle.kts
```

---

## Configuration

Optional payment-rail placeholders are defined in [`.env.example`](.env.example). Configure values securely via environment variables / the **Secrets panel in AI Studio** (never commit private keys, seed phrases, or `local.properties`):

- `SAFETH_TREASURY_BTC_ADDRESS` — public BTC receiving address (`UNCONFIGURED` by default)
- `SAFETH_TREASURY_HBAR_ACCOUNT_ID` — public Hedera account ID (`UNCONFIGURED` by default)
- `SAFETH_TREASURY_ETH_ADDRESS` — public Ethereum receiving address (`UNCONFIGURED` by default)
- `ETH_RPC_URL` — optional HTTPS Ethereum JSON-RPC endpoint for transaction verification
- `FIAT_ONRAMP_CHECKOUT_URL` — optional hosted PCI-compliant fiat on-ramp URL (raw card numbers are never collected inside the app)

---

## Production Releases & Installing

**Supported Platform:** **Android 7.0+ (`minSdk 24`, `targetSdk 37`) only.** Native iOS, Windows, macOS, and Linux desktop installers are not yet available.

### Installing (End Users)
See the full step-by-step guide in [`INSTALL.md`](INSTALL.md), or:
1. Open the repository's **GitHub Releases** page and download `DTRA-Quantum-v<version>-release.apk` (and `SHA256SUMS.txt`).
2. *(Optional)* Verify integrity: `sha256sum -c SHA256SUMS.txt`.
3. Install the APK on your Android device.

### Publishing a Signed Release (Maintainers)
Configure these three **GitHub Actions repository secrets** (matching `keyAlias = "upload"` in `app/build.gradle.kts`):
- `KEYSTORE_BASE64` — base64-encoded contents of your release upload keystore (`my-upload-key.jks`, alias `upload`)
- `STORE_PASSWORD` — keystore password
- `KEY_PASSWORD` — key password

Then push a version tag:
```bash
git tag v35.0
git push origin v35.0
```
The workflow in [`.github/workflows/build.yml`](.github/workflows/build.yml) runs unit tests, Android Lint, builds the R8-minified signed **APK** and **AAB**, generates `SHA256SUMS.txt`, uploads the R8 mapping file as a separate CI artifact, and publishes the release automatically to GitHub Releases.

---

## Build & Test

**Requirements:** JDK 21 (recommended; Java 11 bytecode target), Android SDK (`compileSdk 37`, `minSdk 24`, `targetSdk 37`).

Run the local JVM / Robolectric unit test suite (19 suites, 92 tests):

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

Build a debug APK:

```bash
./gradlew :app:assembleDebug
# or: ./build-android.sh   (Linux/macOS)
# or: build-windows.bat    (Windows)
```

Build signed release APK + AAB locally (with `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` exported):

```bash
./build-android.sh release
# or: build-windows.bat release
```

Test suites under `app/src/test/java/com/example/`:
- `DagRingSignatureTest`
- `DltQuantumTest`
- `DtraPriceOracleTest`
- `DtraTokenRegistryTest`
- `DtraTransactionPolicyTest`
- `EndToEndSystemVerificationTest`
- `EphemeralPgpChatTest`
- `ExampleRobolectricTest`
- `ExampleUnitTest`
- `MainnetHardeningSecurityTest`
- `MainnetPrivacyUpgradesTest`
- `OrbotSocks5ProxyTest`
- `P2pMeshTest`
- `PlatformStressTest`
- `PriceOracleApiServerTest`
- `PrivacyHardeningP0ToP3Test`
- `QrCodeUtilsTest`
- `SmartContractV2AndOneClickLaunchTest`
- `TokenPurchaseManagerTest`

---

## Documentation

- **End-User Operating Guide:** [`USER_GUIDE.md`](USER_GUIDE.md) • [`USER_GUIDE.pdf`](USER_GUIDE.pdf)
- **Install Guide:** [`INSTALL.md`](INSTALL.md)
- **Price Oracle API (for Exchanges):** [`docs/PRICE_ORACLE_API.md`](docs/PRICE_ORACLE_API.md) • [`docs/api/v1/prices.json`](docs/api/v1/prices.json)
- **Technical White Paper (v18.0):** [`WHITEPAPER.md`](WHITEPAPER.md) • [`WHITEPAPER.pdf`](WHITEPAPER.pdf)
- **Technical Article:** [`DTRA_QUANTUM_ARTICLE.md`](DTRA_QUANTUM_ARTICLE.md) • [`DTRA_QUANTUM_ARTICLE.pdf`](DTRA_QUANTUM_ARTICLE.pdf)
- **Smart Contract Specs (v2.1.0):** [`contracts/README.md`](contracts/README.md)
- **In-House Audit Report:** [`docs/IN_HOUSE_AUDIT_REPORT.md`](docs/IN_HOUSE_AUDIT_REPORT.md) *(`IN-HOUSE DONE`)*
- **External Audit Packet:** [`docs/EXTERNAL_AUDIT_PACKET.md`](docs/EXTERNAL_AUDIT_PACKET.md) *(`OPEN / NOT YET SUBMITTED`)*

---

## License & Attribution

Copyright © 2026 **Safeth Ministries**. All Rights Reserved.  
Authored by **Rev. Joseph W. Lathus** (`JoeTattooski@gmail.com`).
