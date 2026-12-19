# DTRA Quantum

**Sovereign P2P Post-Quantum DAG Ledger, Hardened ML-LSAG v2 Ring Signatures, Smart Contracts v2.1.0, and Zero-Trace Ephemeral Commerce**

[![App Version](https://img.shields.io/badge/App-v33.0-0ea5e9)](#version--status)
[![Contracts](https://img.shields.io/badge/Contracts-v2.1.0-10b981)](#smart-contract-suite-v210)
[![Whitepaper](https://img.shields.io/badge/Whitepaper-v16.3-6366f1)](WHITEPAPER.md)
[![Tests](https://img.shields.io/badge/Unit%20Tests-61%20passing%20(13%20suites)-22c55e)](#build--test)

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
- **Canonical Per-Coin Nullifiers (P0-1):** Consensus recomputes `spendNonce = SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)` — user-supplied nonces are ignored so double-spends on the same output always collide.
- **Separated Ring Types (P0-2):** Strict separation between **`SPEND`** rings (ledger-verifiable unspent outputs of matching asset and denomination bucket) and **`ATTESTATION`** rings (validator/metadata identities).
- **Deterministic Gamma-Age Decoy Sampling (P0-3):** `GAMMA-AGE-V1` (`shape = 19.28`, `rate = 1.61` — explicitly flagged as an *unvalidated Monero prior* pending calibration), ring size **16 min / 32 target**, and `samplerVersion` bound directly into the `DTRA-HASH-RING-FALLBACK-SHA3-V1` canonical binding digest.
- **Denomination Buckets & Value Conservation (P0-4):** Live discrete denomination bucket conservation via `verifyBucketConservation`; ML-LWE commitments and lattice range proofs remain in testnet specification.
- **Default-ON Privacy & Key Vault:** Android Keystore/StrongBox AES-256-GCM identity vault wrapper (with graceful JVM test fallback), `PBKDF2WithHmacSHA256` + AES-256-GCM encrypted export, and view-key delegation strictly **OFF** by default.

### Hardened P2P Mesh & Transport
- **Hardened Dandelion++:** Removes `originPeerId`, uses rotating per-hop `rendezvousTag`, randomized stem lengths (`2..4`) and hop delays, and fixed-bucket packet padding.
- **Stem-Capture Adversary Bound:** Displays the exact first-hop capture probability (`p₁ = k/N`) and union bound labeled explicitly as **`STEM-CAPTURE UPPER_BOUND ≤ 1 - (1 - k/N)^h`** (stem-hop capture only; excludes timing correlation, fluff-phase correlation, and non-uniform graph topologies).
- **Hybrid Tor / I2P SOCKS5 Probing:** Auto-probes local Orbot (`:9050`) and I2P (`:4447`) SOCKS5 endpoints and reports `PENDING_TRANSPORT` honestly when unbound. Outbound `.onion` / `.b32.i2p` dials fail cleanly per-call while **LAN / clear-net TCP sync continues uninterrupted**.
- **RAM-Only Ephemeral PGP Chat:** ML-KEM-768 + ML-DSA-65 P2P messaging held in RAM-only `CharArray` buffers with TTL expiry, burn-after-read, and `FLAG_SECURE` enforcement.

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
| **DtraConfidentialPrivacyV1** | `0.0.1464649-ZKP` | Privacy | Canonical nullifiers, separated `SPEND`/`ATTESTATION` rings, `samplerVersion`-bound hash fallback, bucket conservation |

### Mainnet Threshold Reset & Redeploy
On mainnet (`isMainnetMode = true`), resetting runtime caches (`spentKeyImages`, `seenDatasetDigests`, adaptive gas limits) and redeploying all five `v2.1.0` contracts requires **3-of-4 DISTINCT live P2P device peer PQC signatures** (`DTRA-THRESHOLD-RESET-V2`, deduplicated by `devicePeerId` and network endpoint). A `devicePeerId` vote is only accepted if the signing key is currently established as a live P2P peer; a device's four local validators or multiple profiles on one network endpoint count as **1 vote**. Single-device bypass (`isMainnetMode = false`) is dev/test-only (`DEV_ONLY_UNPROTECTED_RESET`).

---

## Honest Readiness & Gate Status

This project discloses open cryptographic and network gates rather than overclaiming:

| Gate / Mechanism | Current Status |
|---|---|
| Canonical per-coin nullifier & separated `SPEND`/`ATTESTATION` rings | `VERIFIED` (unit-tested) |
| Hash-ring fallback binding (`DTRA-HASH-RING-FALLBACK-SHA3-V1` + `samplerVersion`) | `VERIFIED` (unit-tested) |
| Cross-device 3-of-4 mainnet reset quorum (`DTRA-THRESHOLD-RESET-V2`) | `VERIFIED` (intra-device 4/4 & spoofed IDs rejected) |
| Automatic deletion of tracking info on positive feedback | `VERIFIED` |
| Eligible spend-pool threshold (`2,000` outputs per asset/bucket) | `BOOTSTRAPPING` (honest banner shown until met) |
| Gamma decoy parameters (`19.28` / `1.61`) | `INHERITED_MONERO_PRIOR` (gates: `500` global / `200` per-bucket samples) |
| ML-LWE amount commitments & lattice range proofs | `TESTNET SPEC` (discrete denomination buckets are LIVE) |
| Tor (`:9050`) / I2P (`:4447`) SOCKS5 overlay transport | `PENDING_TRANSPORT` when unbound (LAN/clear-net continues) |
| Passive adversary stem-capture formula | Labeled conservative `UPPER_BOUND` (`1 - (1 - k/N)^h`) |
| External cryptographic review (`ML-LSAG v2`) | `PREPARED — NOT YET SUBMITTED` ([`docs/EXTERNAL_AUDIT_PACKET.md`](docs/EXTERNAL_AUDIT_PACKET.md)) |

---

## Repository Structure

```text
.
├── app/
│   ├── build.gradle.kts                      # Android app config (App v33.0, minSdk 24, targetSdk 37)
│   └── src/
│       ├── main/java/com/example/
│       │   ├── audio/                        # Audio utilities
│       │   ├── cloud/                        # Optional cloud sync helpers
│       │   ├── crypto/                       # PQC, ML-LSAG v2 rings, HashRingFallback, GammaCalibrationTool, Keystore vault
│       │   ├── data/                         # Room database, DAOs, repositories, encrypted export
│       │   ├── dlt/                          # Consensus engine, smart contract engine & 5 v2.1.0 contracts
│       │   ├── notifications/                # Local notifications
│       │   ├── p2p/                          # Sovereign P2P mesh, Dandelion++, Tor/I2P SOCKS5 probe
│       │   ├── ui/                           # Jetpack Compose screens (Upload, Market, Ledger, Wallet, Audit) & ViewModel
│       │   └── MainActivity.kt
│       └── test/java/com/example/            # 13 JUnit / Robolectric test suites (61 tests)
├── contracts/                                # v2.1.0 JSON ABI specs & contracts/README.md
├── docs/
│   └── EXTERNAL_AUDIT_PACKET.md              # External review packet & submission receipt ledger
├── .env.example                              # Public receiving address & optional RPC/on-ramp placeholders
├── WHITEPAPER.md / WHITEPAPER.pdf            # Technical White Paper (v16.3, App v33.0)
├── DTRA_QUANTUM_ARTICLE.md / .pdf            # Technical overview article
├── build-android.sh / build-windows.bat      # Convenience build scripts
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

## Build & Test

**Requirements:** JDK 11+ (matching `compileOptions` Java 11), Android SDK (`compileSdk 37`, `minSdk 24`, `targetSdk 37`).

Run the local JVM / Robolectric unit test suite (13 suites, 61 tests):

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

Build a debug APK:

```bash
./gradlew :app:assembleDebug
```

Test suites under `app/src/test/java/com/example/`:
- `DagRingSignatureTest`
- `DltQuantumTest`
- `DtraPriceOracleTest`
- `DtraTokenRegistryTest`
- `DtraTransactionPolicyTest`
- `EphemeralPgpChatTest`
- `ExampleRobolectricTest`
- `ExampleUnitTest`
- `P2pMeshTest`
- `PlatformStressTest`
- `PrivacyHardeningP0ToP3Test`
- `SmartContractV2AndOneClickLaunchTest`
- `TokenPurchaseManagerTest`

---

## Documentation

- **Technical White Paper (v16.3):** [`WHITEPAPER.md`](WHITEPAPER.md) • [`WHITEPAPER.pdf`](WHITEPAPER.pdf)
- **Technical Article:** [`DTRA_QUANTUM_ARTICLE.md`](DTRA_QUANTUM_ARTICLE.md) • [`DTRA_QUANTUM_ARTICLE.pdf`](DTRA_QUANTUM_ARTICLE.pdf)
- **Smart Contract Specs (v2.1.0):** [`contracts/README.md`](contracts/README.md)
- **External Audit Packet:** [`docs/EXTERNAL_AUDIT_PACKET.md`](docs/EXTERNAL_AUDIT_PACKET.md) *(`PREPARED — NOT YET SUBMITTED`)*

---

## License & Attribution

Copyright © 2026 **Safeth Ministries**. All Rights Reserved.  
Authored by **Rev. Joseph W. Lathus** (`JoeTattooski@gmail.com`).
