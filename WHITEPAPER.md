# DTRA Quantum: Sovereign P2P Post-Quantum DAG Ledger, Primary SHA3 Hash-Ring, LaBRADOR Lattice Range Proofs, Dynamic Ring Scaling (16–128), Smart Contracts v2.1.0, and Zero-Trace Ephemeral Commerce

**Technical White Paper — Version 19.0 (Protocol v3 • Contracts v2.1.0 • App v47.0)**  
**Author:** Rev. Joseph W. Lathus (`JoeTattooski@gmail.com`)  
**Organization:** Safeth Ministries  
**Copyright:** © 2026 Safeth Ministries. All Rights Reserved.  
**Date:** December 22, 2026  
**Repository Identifier:** `com.aistudio.dtraquantum.vqxkzm` (`dtra-pqc-p2p-mainnet-v1`)  
**Platform Anchor:** `SAFETH Cash (0.0.1464649)` • `SAFETH Token (SFT)` • `DTRA Token (DTRA)`  
**Audit Status:** **In-House Audits Completed** ([`docs/IN_HOUSE_AUDIT_REPORT.md`](docs/IN_HOUSE_AUDIT_REPORT.md)) • External Review Open (**IACR Cryptology ePrint** & **NIST PQC Forum**, [`docs/EXTERNAL_AUDIT_PACKET.md`](docs/EXTERNAL_AUDIT_PACKET.md))

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Vision, Problem Statement, and Design Principles](#2-vision-problem-statement-and-design-principles)
3. [Sovereign P2P System Architecture](#3-sovereign-p2p-system-architecture)
4. [Dual-Layer Cryptographic Architecture: Primary SHA3-256 + ML-LSAG Lattice ZK](#4-dual-layer-cryptographic-architecture-primary-sha3-256--ml-lsag-lattice-zk)
5. [Hardened DAG-Style Ring Signatures, Dynamic Ring Sizing (16–128) & LaBRADOR Lattice Range Proofs](#5-hardened-dag-style-ring-signatures-dynamic-ring-sizing-16128--labrador-lattice-range-proofs)
6. [Hardened Dandelion++ P2P Mesh, Derived Adversary Bounds & Tor/I2P SOCKS5 Binding](#6-hardened-dandelion-p2p-mesh-derived-adversary-bounds--tori2p-socks5-binding)
7. [RAM-Only Ephemeral PGP-Encrypted P2P Messaging (`FLAG_SECURE`)](#7-ram-only-ephemeral-pgp-encrypted-p2p-messaging-flag_secure)
8. [DTRA Smart Contract Suite v2.1.0, One-Click Launch & 3-of-4 PQ Threshold Reset](#8-dtra-smart-contract-suite-v210-one-click-launch--3-of-4-pq-threshold-reset)
9. [Tokenomics, Live Price Oracle, Admin Control Wallet & Default-ON Privacy](#9-tokenomics-live-price-oracle-admin-control-wallet--default-on-privacy)
10. [Real CSV-to-SAFETH Data Contribution & Direct Token Purchase Rails](#10-real-csv-to-safeth-data-contribution--direct-token-purchase-rails)
11. [Anonymous Marketplace, Ephemeral Trade Keys & Protected Image NFTs](#11-anonymous-marketplace-ephemeral-trade-keys--protected-image-nfts)
12. [Tracking-Shielded PGP + HTLC Escrow with Auto-Delete on Positive Feedback](#12-tracking-shielded-pgp--htlc-escrow-with-auto-delete-on-positive-feedback)
13. [Why DTRA Quantum Is More Private Than Monero & Live 10-Point Parity Gate](#13-why-dtra-quantum-is-more-private-than-monero--live-10-point-parity-gate)
14. [Mobile Performance, Cross-Platform Builds & Verified Test Results](#14-mobile-performance-cross-platform-builds--verified-test-results)
15. [Application Modules & Source Code Map](#15-application-modules--source-code-map)
16. [Honest Architectural Disclosures & Threat Model Scope](#16-honest-architectural-disclosures--threat-model-scope)
17. [Roadmap & Independent Verification Plan](#17-roadmap--independent-verification-plan)
18. [Standards, References & Attribution](#18-standards-references--attribution)

---

## 1. Executive Summary

**DTRA Quantum** is a sovereign, peer-to-peer, post-quantum distributed ledger platform built in Kotlin and Jetpack Compose Material Design 3 by **Safeth Ministries** (`com.aistudio.dtraquantum.vqxkzm`, **`versionCode = 47`, `versionName = "47.0"`**, smart contract suite **`v2.1.0`**), with reproducible **Android (`build-android.sh`)** and **Windows (`build-windows.bat`)** build scripts, automated **GitHub Releases** APK/AAB + `SHA256SUMS.txt` publishing, step-by-step installation docs ([`INSTALL.md`](INSTALL.md)), and the live web companion at **`https://hashdelta-project.netlify.app/`**.

**Why DTRA Quantum Is More Private Than Monero:** Where Monero remains tied to classical elliptic-curve cryptography (`Ed25519` / `CLSAG`, vulnerable to future Shor-based retroactive de-anonymization), a fixed 16-member ring size, a currency-only ledger with no native confidential commerce or messaging layer, and wallet-file view-key exposure, DTRA Quantum defends user privacy across **every layer—cryptography, ring construction, network routing, governance, commerce, and messaging**. It pairs **NIST post-quantum cryptography (`ML-DSA-65/87`, `SLH-DSA-128f`, `ML-KEM-768`, `SHA3-256`)** with a **primary first-principles SHA3-256 hash-ring**, **zero-knowledge SIS bit-range & balance proofs (`DTRA-PQ-BITRANGE-SIS-V1`)**, **dynamic ring scaling (16 → 32 → 48 → 64 → 96 → 128)**, **canonical per-coin nullifiers**, **mutually authenticated PQ-encrypted P2P sockets (`DTRA-P2P-PQCHAN-V1`)**, **hardened origin-free Dandelion++ with an explicit `STEM-CAPTURE UPPER_BOUND`**, **Orbot/Tor RFC 1928 SOCKS5 + private LAN bypass**, **cross-device 3-of-4 PQC threshold governance**, **Default-ON anonymous marketplace listings with per-trade ephemeral keys**, **salted tracking commitments that auto-delete on positive feedback**, **`FLAG_SECURE` Image NFTs**, and **RAM-only `ML-KEM-768` + `ML-DSA-65` PGP chat with zero SQLite tables**. See [Section 13.1](#131-why-dtra-quantum-is-more-private-than-monero) for the full threat-vector comparison and honest operational caveats (`PENDING_POOL`, `PENDING_TRANSPORT`, `INHERITED_MONERO_PRIOR`, and external third-party review status).

**Version 19.0 (`App v47.0`) Encrypted Balance Persistence, Cross-Tab Sync & Uninstall Recovery:**

1. **Encrypted Multi-User Balance Database (`DltBalanceEngine` / Room `v8` + SQLCipher):** Adds indexed `wallet_balances` and `balance_ledger_entries` tables (`MIGRATION_7_8`) inside the SQLCipher-encrypted database so balances for every local profile, paired P2P peer, and external `dtra-pq1...` address survive restarts and APK upgrades accurately.
2. **Cross-Tab SAFETH Cash Deduction & Quorum-Safe Settlement (`DltRepository`):** Synchronizes deductions (including pending mempool transfers) consistently across Upload, Wallet, and Admin Control Wallet, publishes reactive validator ownership (`activeOwnerUidFlow` / `activeOwnerLabelFlow`) only after profile validators exist, and sets `queueOnNoQuorum = false` across all 14 quorum-required callers so failed BFT quorum calls never leave phantom pending deductions behind.
3. **Hardened At-Rest Key Vault (`DeviceAtRestVault` & `P2pIdentityManager`):** Persists wrap mode (`ks` / `sw`) with synchronous `.commit()`, supports cross-fallback decryption, quarantines unreadable wrapped SQLCipher key blobs (`wrapped_sqlcipher_pass_quarantine_v1`) instead of deleting keys silently, and uses TEE-backed Android Keystore (avoiding StrongBox invalidation across app updates).
4. **Uninstall / Reinstall Private Key & Balance Recovery (`WalletRecoveryEngine` & `WalletRecoveryCard`):** Exports signed full wallet-and-balance recovery keys (`DTRA-KEY-V1:`), password-protected encrypted keys (`DTRA-ENC-V1:`, `PBKDF2WithHmacSHA256` 120,000 rounds + `AES-256-GCM` over GZIP), and zero-permission SAF `.dtrabak` files, plus legacy `SovereignP2pIdentity` / `EncryptedIdentityBackup` JSON restore—verifying SHA3-256 digests, `ML-DSA-65` signatures, keypair self-tests, and admin-key pinning on import.

**Version 18.0 (`App v35.0`) Mainnet Readiness Milestones:**

1. **Zero-Knowledge SIS Range & Balance Proofs (`PqRangeProofEngine` / `DTRA-PQ-BITRANGE-SIS-V1`):** Replaces simulated balance norms with real 64-bit CDS 1-out-of-2 Fiat-Shamir OR-proofs over $R_Q = \mathbb{Z}_Q[X]/(X^{16}+1)$ ($Q = 2^{127}-1$, $K=3$), exact homomorphic bit-tie, and short-norm balance Sigma proofs (`prove=304.9 ms`, `verify=120.1 ms`), rejecting legacy simulated proofs unconditionally and unifying all unspent outputs per asset into a single pool.
2. **Mutually Authenticated PQ P2P Channel (`P2pSecureChannel` / `DTRA-P2P-PQCHAN-V1`):** Secures all P2P TCP sockets with ephemeral `ML-KEM-768` forward secrecy, mutual `ML-DSA` transcript authentication binding `peerId` to signing key, directional `AES-256-GCM` framing with monotonic 64-bit sequence nonces + AAD, and an 8 MiB frame cap.
3. **Orbot / Tor RFC 1928 SOCKS5 Connectivity + LAN Bypass (`OrbotHelper` & `DtraP2pMeshEngine`):** Performs real RFC 1928 `0x05 0x01 0x00` SOCKS5 handshake probes across `127.0.0.1:9050`, `[::1]:9050`, `:9150`, and I2P `:4447`, auto-reprobes in the background and on `ON_RESUME`, bypasses Tor automatically for private RFC1918 Wi-Fi LAN peers so local mesh sync never stalls, uses unresolved DNS over SOCKS5 to prevent DNS leaks, and exposes one-tap **Connect Orbot / Re-check** buttons on the Audit and Nodes screens.
4. **Exchange Price Oracle HTTP API (`PriceOracleApiServer` & `docs/PRICE_ORACLE_API.md`):** Adds an on-device read-only HTTP/1.1 JSON server on port `8787` (`/api/v1/prices`, `/api/v1/prices/{symbol}`, `/api/v1/ticker`, `/api/v1/health`, CORS-enabled) plus static `docs/api/v1/prices.json` so exchanges can read **`SAFETH` ($0.10)**, **`SFT` ($1.00)**, and dynamic **`DTRA` ($10.00 base)** prices directly.
5. **Pinned PQC Treasury Admin, 1x Mainnet Genesis Launch, Non-Destructive Room Migrations & Permanent QR:** Enforces SHA3-256 pinned `ML-DSA` keys across consensus replay, adds a single **1x-use Genesis Launch** action that pins the genesis key + launches all 3 tokens + deploys all 5 contracts before locking permanently, upgrades Room SQLite/SQLCipher (`v1..v8`) non-destructively, enables release R8 minification, adds expandable tiny QR badges + CameraX QR scanning, and completes the internal in-house audit (`docs/IN_HOUSE_AUDIT_REPORT.md`, Item #9 `IN-HOUSE DONE`).

Every centralized cloud backend—including Firebase, Cloud Firestore, and Google Sign-In—remains completely removed in favor of a **zero-server Sovereign P2P TCP + LAN NSD + hardened Dandelion++ mesh**. Every participating device operates **four active post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768`) over `dtra-pqc-p2p-mainnet-v1`.

Verified build health (**December 22, 2026**): **103 / 103 automated unit & Robolectric tests across 22 suites**, **0 Android Lint errors** (API 24+ verified), and clean compiled Android APK/AAB release packaging.

---

## 2. Vision, Problem Statement, and Design Principles

### 2.1 Challenges Addressed

1. **Quantum "Harvest Now, Decrypt Later" Risk:** Elliptic-curve systems (`secp256k1`, `Ed25519`, pairing SNARKs) face key recovery, forgery, and retrospective ring de-anonymization under Shor's algorithm.
2. **Cloud Relay & Metadata Leakage:** Mobile apps backed by central databases, REST proxies, or OAuth logins expose IP-to-wallet links, social graphs, and trade metadata to operators.
3. **False Privacy Claims & Unproved Bounds:** User-selectable spend nonces break double-spend linkability, unproved heuristic multipliers overstate relay anonymity, claiming Tor without a bound proxy misleads users, and plaintext shipping tracking leaks buyer/seller graphs.
4. **Single-Key Governance & Forensic Persistence:** Single-admin mainnet resets create unilateral trust risk, while stored chat logs or completed shipment tracking numbers preserve linkable surveillance records long after settlement.

### 2.2 DTRA Quantum Design Principles

| Principle | Architectural Implementation |
|---|---|
| **Post-Quantum Native + Primary SHA3** | Every validator, DAG block, ring proof (`ML-LSAG v2`), stealth envelope, escrow approval, and chat message uses NIST PQC (`ML-DSA`, `SLH-DSA`, `ML-KEM`, `SHA3-256`) plus `DTRA-HASH-RING-PRIMARY-SHA3-V1`. |
| **Zero-Server Sovereignty** | Direct TCP sockets, LAN NSD (`_dtra-pqc._tcp.`), `.onion` rendezvous invite URIs, local Keystore-wrapped Identity Vault, Tor/I2P SOCKS5 auto-probe, and hardened Dandelion++. |
| **Verifiable Anonymity Discipline** | Canonical per-coin nullifiers, separated `SPEND`/`ATTESTATION` rings, `GAMMA-AGE-V1` with honest prior status (`>= 500` global / `>= 200` per-bucket calibration gates), `samplerVersion` digest binding, unified LaBRADOR pool (with legacy bucket fallback), and a `2,000`-output pool gate. |
| **Threshold Mainnet Governance** | Contract cache resets/redeploys require **3-of-4 distinct device peer PQC signatures** (`local 4 validators = 1 device`) on mainnet; single-admin reset is restricted strictly to `isMainnetMode = false`. |
| **Default-ON Anonymity & Auto-Purge** | `isPrivacyDefaultOn = true` across transfers/listings; `viewKeyDelegationEnabled = false` by default; all tracking info auto-deletes on positive feedback; private PGP chat stays strictly in RAM. |
| **Intellectual Honesty** | `AuditScreen`'s live 10-point `MoneroParityGate` openly distinguishes `PASS`, `TESTNET_SPEC`, `PENDING_POOL`, `PENDING_TRANSPORT`, and `EXTERNAL_AUDIT`. |

---

## 3. Sovereign P2P System Architecture

DTRA Quantum uses a modular MVVM + Repository architecture on Android (`minSdk = 24`, `targetSdk = 37`, `compileSdk = 37`) with adaptive `NavigationBar` (compact) and `NavigationRail` (medium/expanded) layouts and full edge-to-edge `statusBarsPadding()` + `displayCutoutPadding()` inset handling:

```text
+-----------------------------------------------------------------------------+
|                        JETPACK COMPOSE M3 UI LAYER                          |
|  UploadScreen  |  MarketEscrowScreen  |  LedgerScreen  |  WalletScreen      |
|  AuditScreen (10-Pt Parity Gate) | MessagesScreen (FLAG_SECURE)             |
|  IdentityVaultScreen | NodesScreen | AdminTreasuryControlCard (3/4 PQ)      |
+-----------------------------------------------------------------------------+
                                      |
                           StateFlow / Coroutines
                                      v
+-----------------------------------------------------------------------------+
|                          VIEWMODEL ORCHESTRATION                            |
|                             DltViewModel.kt                                 |
|  P2P Mesh • ML-LSAG v2 • 3/4 PQ Reset • Tracking Purge • RAM Chat • Oracle  |
+-----------------------------------------------------------------------------+
       |                       |                       |                 |
       v                       v                       v                 v
+--------------+    +--------------------+    +----------------+   +----------+
| Sovereign    |    |  Cryptographic &   |    | Consensus &    |   | Smart    |
| P2P Mesh     |    |  Privacy Core      |    | Tokenomics     |   | Contract |
|              |    |                    |    |                |   | Engine   |
| - DtraP2pMesh|    | - QuantumCryptoEng |    | - DltConsensus |   |   v2.1.0 |
|   (SOCKS5)   |    | - DagRingSignature |    |   (audit+purge)|   | - 5 Core |
| - P2pIdentity|    |   (ML-LSAG v2)     |    | - DtraPrice    |   | - 3/4 PQ |
|   (Keystore) |    | - DagPrivacyPrim.  |    |   Oracle       |   |   Reset  |
| - Dandelion++|    | - PgpMessageEngine |    | - TokenRegistry|   | - Defense|
+--------------+    +--------------------+    +----------------+   +----------+
       |                                              |
       +----------------------+-----------------------+
                              v
+-----------------------------------------------------------------------------+
|                LOCAL PERSISTENCE (Room SQLite / SQLCipher v8)               |
|  DltDatabase: validators, blocks, records, marketplace_items, escrows,      |
|               nfts, token_purchases, p2p_peers,                             |
|               wallet_balances, balance_ledger_entries                       |
|  (Zero SQLite/disk chat tables • Tracking wiped on positive feedback)       |
+-----------------------------------------------------------------------------+
```

### Navigation Routes (`MainActivity.kt`, `@Serializable` Navigation Compose)

1. **`UploadRoute` (`UploadScreen`):** Import **real CSV files only** (`Amazon`, `eBay`, `Temu`, `Facebook`) via Android SAF picker, preview `SHA3-256` PII redaction & `SAFETH Cash` rewards, sign into DAG, and inspect P2P mesh status.
2. **`MarketRoute` (`MarketEscrowScreen`):** Dropdown category filtering & custom category creation, Default-ON anonymous listings with **per-trade ephemeral listing keys**, `FLAG_SECURE` Image NFTs, HTLC escrow purchase, tracking commitment updates, positive feedback release (**auto-deleting all tracking data**), or timelock refund.
3. **`LedgerRoute` (`LedgerScreen`):** Inspect DAG consensus rounds, `previousHash`/`otherParentHash` links, `ML-LSAG v2` ring proofs & canonical key images, purged tracking tombstones, Merkle inclusion proofs, and Protected Image NFTs.
4. **`WalletRoute` (`WalletScreen`):** Manage `SAFETH Cash`, `SAFETH Token`, and `DTRA Token` with live USD quotes from `DtraPriceOracle`, **Default-ON privacy toggle**, rotating `dtra-pq1...` tags, `BuyTokensCard` rails (`$Safeth`, BTC, HBAR, ETH, MoonPay), and `AdminTreasuryControlCard` featuring **One-Click Launch All 3 Tokens & 5 Smart Contracts** plus **Threshold Reset & Redeploy 5 SC (3/4 Devices)**.
5. **`MessagesRoute` (`MessagesScreen`):** `FLAG_SECURE` + Recents-blocked RAM-only ephemeral PGP P2P chat (`10s–14d` TTL, hard `14-day` max self-destruct on sender & receiver, **Burn on View**, remote `ChatWipeSignal`, **Panic Wipe All**).
6. **`AuditRoute` (`AuditScreen`):** Mainnet bootstrapping pills (`X/3 TOKENS`, `X/5 CONTRACTS v2.1.0`, `VIEW-KEY OFF`), quick `Launch in Wallet` / `Deploy v2.1.0 SC` / `Pair Peers` buttons, full chain + ring-proof + key-image + purged-tracking verification, stacked non-truncating `ParityMetricRow` telemetry (incl. Tor/I2P SOCKS5 proxy status, `UPPER_BOUND`, & `GAMMA_VALIDATION_STATUS`), exploit probes, and the live **10-point `MoneroParityGate`**.
7. **`IdentityVaultRoute` (`IdentityVaultScreen`):** Manage local Keystore-wrapped profiles, view storage security badge (`TEE Keystore AES-256-...`), toggle opt-in view-key delegation (**default OFF**), copy `.onion` rendezvous `dtra-peer://` invite URIs, and export `PBKDF2WithHmacSHA256` + AES-256-GCM encrypted backups.

---

## 4. Post-Quantum Cryptographic Foundation & Hash-Ring Fallback

Implemented in `app/src/main/java/com/example/crypto/` using BouncyCastle `1.80` (`bcprov-jdk18on`, `bcpkix-jdk18on`) and JCA `AES/GCM/NoPadding`:

| Layer | Standard / Scheme | Role in DTRA Quantum |
|---|---|---|
| **Hashing** | NIST FIPS 202 (`SHA3-256`) | DAG headers, domain-separated Merkle trees (`0x00`/`0x01`), HTLC locks, canonical nullifiers, salted tracking commitments, PII redaction |
| **XOF / KDF** | NIST FIPS 202 (`SHAKE-256`) & `PBKDF2WithHmacSHA256` | Symmetric key derivation, lattice matrix $A$, ring challenges, and 120,000-round encrypted identity backup wrapping |
| **Key Encapsulation** | NIST FIPS 203 (`ML-KEM-768`) | Peer gossip, buyer bundles, smart contract envelopes, stealth outputs, sealed tracking preimages, and ephemeral PGP chat |
| **AEAD Cipher** | NIST SP 800-38D (`AES-256-GCM`) | 12-byte random IV + 128-bit tag for all encapsulated payloads and local Keystore identity vault storage |
| **Primary Signatures** | NIST FIPS 204 (`ML-DSA-65`) | Alpha/Beta validators, threshold reset approvals, PGP escrow approvals, private PGP chat auth, NFTs |
| **High-Sec Signatures** | NIST FIPS 204 (`ML-DSA-87`) | Arbitrator Validator Gamma (`256-bit` PQ category) |
| **Backup Signatures** | NIST FIPS 205 (`SLH-DSA-128f`) | Hash-based Edge Relay Delta (`SHA2-128f`) |
| **DAG Ring Architecture** | `DTRA-HASH-RING-PRIMARY-SHA3-V1` + `ML-LSAG v2` | **Primary Layer:** Unconditionally verifiable NIST FIPS 202 SHA3-256 hash-ring binding; **Algebraic Layer:** Module-lattice zero-knowledge ring proofs over cyclotomic polynomial ring $R_q$ |
| **Range Proofs & Balance** | `DTRA-LABRADOR-RANGE-PROOF-V1` | Module-LWE 64-bit range proofs ($0 \le v < 2^{64}$) and balance conservation norm verification ($\|z\|_\infty \le 32{,}739$); eliminates bucket partitions and unifies anonymity pool |

---

## 5. Hardened DAG-Style Ring Signatures, Dynamic Ring Sizing (16–128) & LaBRADOR Lattice Range Proofs

Implemented in `DagRingSignatureEngine.kt` and `DagPrivacyPrimitives.kt` (full external review spec in `docs/EXTERNAL_AUDIT_PACKET.md`):

### 5.1 Dual-Layer Verification: Primary SHA3-256 + ML-LSAG Lattice ZK

To eliminate dependency on unproven custom lattice assumptions for base security, DTRA Quantum deploys a **dual-layer ring verification architecture**:
1. **Primary Layer (`HashRingPrimary` / `DTRA-HASH-RING-PRIMARY-SHA3-V1`):** A symmetric Merkle commitment computed over `schemeId | samplerVersion | canonicalNullifier | dagAnchor | keyImage | sortedMemberPubKeyDigests`. Any external auditor or verifier can validate ring integrity in pure, unconditional SHA3-256 with zero lattice dependencies.
2. **Algebraic Zero-Knowledge Layer (`ML-LSAG v2`):** Cyclotomic polynomial ring $R_q = \mathbb{Z}_q[X]/(X^{64}+1)$, prime modulus $q = 8{,}380{,}417$, dimensions $M = 2, K = 3$. Public matrix $A$ derives deterministically via `SHAKE-256` from `"DTRA-DAG-ML-LSAG-MATRIX-A-V1"`. Challenge Hamming weight `28`, mask bound `32,767`, signer response norm bound $\|z_j\|_\infty \le 32{,}739$.

### 5.2 Canonical Per-Coin Nullifiers

Signers **cannot** choose arbitrary spend nonces to evade double-spend detection:

```text
spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)
I          := H_p(oneTimeOutputPubKey || assetId) · s_signer   (mod q)
```

- Verifiers recompute `spendNonce` strictly from the declared input (`oneTimeOutputPubKey`) and `assetId`, rejecting any proof whose `spendNonce`, `keyImageSha3`, or primary hash digest differs.
- Consensus maintains a global key-image set and rejects duplicate key images across blocks and instant settlements.

### 5.3 Separated Rings, Dynamic Sizing (16–128) & Gamma Calibration

| Ring Type | Allowed Members | Purpose |
|---|---|---|
| **`RingType.SPEND`** | Only unspent one-time ledger outputs matching `assetId` (`isLedgerOutput = true`) | Hides which coin is spent; independently replayable from ledger state alone |
| **`RingType.ATTESTATION`** | Validator / DAG peer identities | Hides which identity attested to metadata (e.g., listing/escrow record) |

- **Dynamic Ring Sizing ($16 \to 32 \to 64 \to 128$):** Unlike Monero's static 16-member ring, DTRA Quantum dynamically expands target ring size based on eligible spend pool depth:
  - $< 2{,}000$ outputs: Ring size = 16
  - $2{,}000$ outputs: Ring size = 32
  - $4{,}000$ outputs: Ring size = 48
  - $8{,}000$ outputs: Ring size = 64
  - $16{,}000$ outputs: Ring size = 96
  - $\ge 32{,}000$ outputs: Ring size = 128 (providing combinatorial anonymity $\binom{P}{128} \gg \binom{P}{16}$).
- **Deterministic Sampler (`GAMMA-AGE-V1`):** Defaults `GAMMA_SHAPE = 19.28` and `GAMMA_RATE = 1.61` are explicitly flagged **`INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA`**.
- **DTRA-Native Calibration (`GammaCalibrationTool`):** Enforces **`MIN_CALIBRATION_SPENDS_GLOBAL = 500`** and **`MIN_CALIBRATION_SPENDS_PER_BUCKET = 200`** calibration gates.
- **Sampler-Version Envelope Binding:** `samplerVersion` is included in the ring proof envelope (`DagRingProof.samplerVersion`) and cryptographically bound into the primary SHA3 digest, preventing verification forks.

### 5.4 LaBRADOR Lattice Range Proofs & Unified Single Anonymity Pool (SHIPPED LIVE)

Discrete denomination buckets previously divided coins into 7 separate buckets, reducing per-bucket anonymity set size. DTRA Quantum now ships **LaBRADOR (Lattice-Based Range & Arithmetic circuit proofs)** directly in consensus:
- **Zero-Knowledge Range Proof (`DTRA-LABRADOR-RANGE-PROOF-V1`):** Proves that committed output amounts satisfy $0 \le v < 2^{64}$ (64-bit non-negativity) and that value is strictly conserved:
  $$\sum v_{\text{in}} = \sum v_{\text{out}} + \text{fee}$$
- **Fiat-Shamir Challenge & Small-Norm Response:** The challenge hash binds all input and output Module-LWE commitments. Verifiers check that the balance response norm satisfies $\|z\|_\infty \le 32{,}739$.
- **Unified Single Anonymity Pool:** With arbitrary amounts provably hidden and conserved without bucket decomposition, **all unspent outputs of an asset pool into a single unified anonymity set**, eliminating bucket partition leakage and making DTRA Quantum's pool depth mathematically optimal per asset.
- **Smart Contract Verification:** `DtraConfidentialPrivacyContract.verifyLatticeRangeProof` executes range proof verification on-chain, and `verifyBucketConservation` seamlessly delegates to LaBRADOR proofs when provided. Legacy discrete bucket conservation is retained as an operational fallback.

---

## 6. Hardened Dandelion++ P2P Mesh, Derived Adversary Bounds & Tor/I2P SOCKS5 Binding

Implemented across `DtraP2pMeshEngine.kt`, `P2pProtocol.kt`, and `NetworkAdversaryModel`:

- **Eclipse Resistance & Peer Scoring (P1-5):** Tracks `/24` IPv4 subnet buckets (`MIN_DIVERSE_SUBNETS = 4`) and ASN buckets (`MIN_DIVERSE_ASNS = 2`, mapping `.onion` to `AS-TOR-ONION` and `.b32.i2p` to `AS-I2P-MIX`), with peer behavior scoring and automatic blacklisting for non-standard relay deviations.
- **Hardened Dandelion++ Stem Relay & Exact Derived Bound (P1-6 & Item a):**
  - Removed `originPeerId` entirely from `P2pWireEnvelope.DandelionStemRelay`.
  - Uses per-hop rotating `rendezvousTag`, randomized stem length (`2..4` hops), randomized per-hop delay (`120..650 ms`), and fixed-bucket packet padding (`1,024..262,144 B`, trimmed on receipt).
  - **Stem-capture-only union bound (no heuristic multipliers).** Under independent uniform stem selection across $N$ nodes with $k$ passively colluding relays ($p = k/N$) and stem length $h$:
    - **Exact first-hop capture probability:** $p_1 = k/N$
    - **Stem-capture upper bound (labeled `STEM-CAPTURE UPPER_BOUND` in `AuditScreen`):** $\text{UPPER\_BOUND} = 1 - (1 - k/N)^h$
    - Model tag: `STEM_CAPTURE_UPPER_BOUND: 1-(1-k/N)^h (stem-hop capture only; excludes timing, fluff-phase & topology)`.
    - **Explicit exclusions:** Does **not** bound timing correlation (120–650 ms hop delay is a mitigation, not a proven bound), fluff-phase correlation (known Dandelion++ limitation), or non-uniform graph topologies.
- **Zero-IP Invites, Mutually Authenticated PQ Channel, Orbot SOCKS5 & LAN Bypass:**
  - `P2pInviteCodec.encode(...)` emits **`dtra-peer://<v3onion>.onion:<port>?rdv=...`** with zero raw IP address leakage.
  - **`P2pSecureChannel` (`DTRA-P2P-PQCHAN-V1`):** Every inbound/outbound TCP socket performs an ephemeral `ML-KEM-768` handshake with mutual `ML-DSA` transcript authentication and switches to directional `AES-256-GCM` framing with monotonic 64-bit nonces, AAD, and an 8 MiB frame limit.
  - **Orbot / Tor & I2P RFC 1928 SOCKS5 Auto-Probe (`DtraP2pMeshEngine` + `OrbotHelper`):** `probeAndBindLocalOnionProxy()` executes a real **RFC 1928 SOCKS5 greeting handshake (`0x05, 0x01, 0x00` -> `0x05, 0x00`)** across `127.0.0.1:9050` (Orbot), `[::1]:9050`, `:9150`, and `127.0.0.1:4447` (I2P), rejecting non-SOCKS5 listeners. A background loop re-probes every `15s` when unbound (`30s` when bound), and `MainActivity` re-probes automatically on `ON_RESUME`. Android 11+ `<queries>` declarations let `OrbotHelper` detect Orbot (`org.torproject.android`), trigger its `START` broadcast when the user taps **Connect Orbot** (on Audit or Nodes), and open Orbot directly if manual approval is needed.
  - **Private LAN Bypass & DNS-Leak Protection:** `openOutboundSocket(...)` routes `.onion`, `.b32.i2p`, and public clear-net hosts through SOCKS5 using **`InetSocketAddress.createUnresolved(...)`** (preventing local DNS leaks), while private RFC1918 Wi-Fi LAN (`10/8`, `172.16/12`, `192.168/16`, `169.254/16`, `.local`) and loopback addresses stay on direct PQ-encrypted TCP so local mesh sync never breaks when Orbot is active. When no proxy is running, `.onion`/`.b32.i2p` dials fail cleanly per-call while LAN/clear-net TCP peers keep syncing (`PENDING_TRANSPORT` / `NO PROXY`). No embedded Tor/I2P daemon is bundled inside the APK.

---

## 7. RAM-Only Ephemeral PGP-Encrypted P2P Messaging (`FLAG_SECURE`)

Implemented in `PgpMessageEngine.kt` and `MessagesScreen.kt`:

1. **Armored PQC PGP Envelopes:** Plaintext `CharArray` converts to UTF-8 (intermediate bytes zeroed immediately), signs `DTRA-PGP-MSG-V1|...` with **`ML-DSA-65`**, wraps in `-----BEGIN DTRA PGP PRIVATE MESSAGE-----`, and seals with the recipient's **`ML-KEM-768`** public key + `AES-256-GCM`.
2. **Volatile RAM-Only Buffers:** Zero `chat`, `message`, or `pgp_msg` tables exist in Room SQLite v6 (verified by `EphemeralPgpChatTest`), and zero plaintext hits disk or `SharedPreferences`.
3. **Deterministic Destruction & Anti-Screenshot OS Protection:** TTL presets (`10s`, `30s`, `1m`, `5m`, `1h`, `24h`, `7d`, `14d` default) with a strict **`14-day` (`1,209,600,000 ms`) hard maximum ceiling** enforced on both outgoing sealing and incoming envelope verification (plus `DtraConfidentialPrivacyV1` policy attestation), **Burn on View** (`5s`), `Erase Now`, `Wipe Thread`, `Panic Wipe All`, remote P2P `ChatWipeSignal`, active `\u0000` `CharArray` zeroing on teardown/resume, `WindowManager.LayoutParams.FLAG_SECURE` on both `MessagesRoute` and modal dialogs, and `setRecentsScreenshotEnabled(false)` on Android 13+.

---

## 8. DTRA Smart Contract Suite v2.1.0, One-Click Launch & 3-of-4 PQ Threshold Reset

All five portable manifests in `/contracts/` and executable Kotlin contracts in `app/src/main/java/com/example/dlt/contracts/` are synchronized at **v2.1.0**:

| Contract | Address | Category | Verified v2.1.0 Capabilities |
|---|---|---|---|
| **`DtraProductMarketV1`** | `0.0.1464649-MKT` | Marketplace | Default-ON anonymous listings, **per-trade ephemeral listing keys**, dynamic custom categories, `FLAG_SECURE` Product Image NFTs, canonical `ML-LSAG v2` attestation proofs |
| **`DtraEscrowTrackFeedbackV1`** | `0.0.1464649-ESC` | Escrow | 2-of-3 `SHA3-256` HTLC lock, **salted `SHA3-256` tracking commitments** (zero plaintext tracking), **automatic tracking deletion on positive feedback (`>= 4★`)**, dispute hold (`< 4★`), `wipeEphemeralChat` RAM signal, and timelock refund |
| **`DtraCsvSafethSwapV1`** | `0.0.1464649-CSV` | Data Swap | Real exported CSV only (rejects synthetic `SAMPLE_` digests), `SHA3-256` PII redaction, anti-replay digest cache (cleared on reset), `SAFETH Cash` minting |
| **`DtraWalletVaultV1`** | `0.0.1464649-WLT` | Treasury | Multi-token treasury (`SAFETH` unlimited mintable / `$0.10`, `SFT` `21M` cap / `$1.00`, `DTRA` `10M` cap / `$10+` Oracle), denomination bucket metadata, Keystore-wrapped vault, view-key OFF, one-click genesis launch |
| **`DtraConfidentialPrivacyV1`** | `0.0.1464649-ZKP` | Privacy | `verifyDagRingTransfer` (canonical nullifier + `RingType` + SHA3 hash fallback + spent key-image cache), **`verifyBucketConservation`**, `verifyEphemeralPgpSession`, `verifyAnonymousSaleProof`, `executeHomomorphicBlindTransition` |

### Admin Pinning, 1x Mainnet Genesis Launch & 3-of-4 PQC Threshold Reset (Item b)

Inside **Wallet → One-Time Mainnet Genesis Launch & Admin Control Wallet** (`AdminTreasuryControlCard.kt`, `WalletScreen.kt`), treasury authority is governed strictly by **SHA3-256 pinned `ML-DSA` public keys** (`DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3` + Keystore-persisted genesis pins) — mutable local email aliases can never authorize launches, minting, or treasury transfers during UI validation or consensus replay:
- **Atomic 1x-Use Mainnet Genesis Launch (`one_time_genesis_launch_button` / `admin_one_click_launch_all_button`):** Atomically pins the active sovereign `ML-DSA` key as the genesis treasury authority, launches `SAFETH` (`3.14B`), `SFT` (`21M`), and `DTRA` (`10M`), and deploys all 5 smart contracts on the DAG—then permanently locks (`Genesis Launch Complete (1x Used • Locked)`).
- **Threshold Reset & Redeploy 5 SC (3/4 Devices)** (`admin_reset_redeploy_contracts_button`) calls `DtraSmartContractEngine.resetAndRedeployAllContracts(..., isMainnetMode = true)`:
  - Canonical message: `DTRA-THRESHOLD-RESET-V2|round=<roundNumber>|reason=<reason>|peer=<devicePeerId>`.
  - **Cross-device identity, authenticated live-peer & endpoint deduplication:** Every phone runs four local validators (`alpha`, `beta`, `gamma`, `delta`) which collapse to **ONE vote**. Votes are accepted **only** if `devicePeerId` is currently authenticated over a `DTRA-P2P-PQCHAN-V1` P2P session (`meshEngine.getAuthenticatedPeerIds()`), and votes are deduplicated by normalized network endpoint.
  - Throws `SecurityException` on mainnet for single-admin (0 sigs), 2-of-4 distinct devices, 4-of-4 intra-device, multiple profiles on 1 endpoint, unauthenticated peers, or spoofed `devicePeerId` values. Single-device bypass (`isMainnetMode = false`) is dev-only (`DEV_ONLY_UNPROTECTED_RESET`).

### 8.2 Native On-Device Execution & Upgrade Semantics (Zero Redeployment Required on Upgrade)

A fundamental architectural distinction of DTRA Quantum is that smart contracts execute natively on-device as compiled Kotlin code inside `DtraSmartContractEngine` and `DtraContractRegistry`:
1. **Immediate Execution Upon App Update:** Installing this build (`App v47.0`) immediately activates all updated contract logic across all five contracts (`DtraProductMarketV1`, `DtraEscrowTrackFeedbackV1`, `DtraCsvSafethSwapV1`, `DtraWalletVaultV1`, `DtraConfidentialPrivacyV1`). Room SQLite/SQLCipher (`v1..v8`) executes non-destructive migrations (`MIGRATION_1_2` .. `MIGRATION_7_8`) so stored blocks, escrows, NFTs, peers, and multi-user balance tables are preserved accurately across upgrades.
2. **Role of the Threshold Reset Action:** The "Threshold Reset & Redeploy 5 SC (3/4 Devices)" button in the Admin Control Wallet is strictly an administrative maintenance mechanism used only if validators need to wipe runtime caches under 3-of-4 PQ-authenticated peer consensus. It is **not** required for smart contract upgrades.

---

## 9. Tokenomics, Live Price Oracle, Admin Control Wallet & Default-ON Privacy

| Asset | Identifier | Genesis Supply | Cap Policy | Oracle Valuation |
|---|---|---|---|---|
| **Safeth Cash (`SAFETH`)** | `0.0.1464649-CASH` | `3,140,000,000` | Pinned PQC Key Mintable | **$0.10 USD** (Pegged) |
| **Safeth Token (`SFT`)** | `0.0.1464649-SFT` | `21,000,000` | Hard Cap (Non-Mintable) | **$1.00 USD** (Fixed) |
| **DTRA Token (`DTRA`)** | `0.0.1464649-DTRA-T` | `10,000,000` | Hard Cap (Non-Mintable) | **$10.00 USD Base** (`$1.00–$100.00` Dynamic) |

- Every fee-eligible record routes `0.0005 SAFETH` to `TEAM_RESERVE_ADDRESS` (`dtra-pq1safeth0005team`) using integer arithmetic (`BigInteger` / `Long`).
- `DtraPriceOracle` deterministically computes dynamic `DTRA` pricing from `TREASURY_SEND`, `TOKEN_TRANSFER`, and marketplace/escrow velocity across identical peer ledger states.
- `isPrivacyDefaultOn = true` persists locally, attaching `ML-LSAG v2` ring proofs, stealth envelopes, and rotating `dtra-pq1...` outgoing tags unless explicitly toggled off; permanent wallet and invite QR badges expand on click and scan offline via ZXing + CameraX (`QrScannerDialog`, `ExpandableTinyQrCode`).
- Incoming transfers trigger deposit banners (`DepositNotificationHelper`) and cash-register audio alerts (`CashRegisterSoundPlayer`).

### 9.1 Exchange Price Oracle HTTP API (`PriceOracleApiServer.kt` & `docs/PRICE_ORACLE_API.md`)

To allow cryptocurrency exchanges, aggregators, and external dashboards to read live token pricing programmatically without custom SDK code, DTRA Quantum exposes a built-in **read-only HTTP/1.1 JSON API (`dtra-price-oracle-v1`)** on port **`8787`** (started/stopped directly from **Market → Live Token Price Oracle → Exchange Price API**):

| Endpoint | Method | Purpose | Example Output |
|---|---|---|---|
| `/api/v1/prices` | `GET` | Full oracle snapshot (`prices` map, `tokens` specs, `tickers`, circulating/total supply) | `{"prices":{"SAFETH":0.1,"SFT":1.0,"DTRA":10.0}, ...}` |
| `/api/v1/prices/{symbol}` | `GET` | Single-asset quote (`SAFETH`, `SFT`, or `DTRA`, case-insensitive; `404` otherwise) | `{"symbol":"DTRA","pair":"DTRA/USD","priceUsd":10.0, ...}` |
| `/api/v1/ticker` | `GET` | Compact symbol-to-USD map for lightweight polling | `{"baseCurrency":"USD","prices":{"SAFETH":0.1,"SFT":1.0,"DTRA":10.0}}` |
| `/api/v1/health` | `GET` | Service status, schema identifier, and supported symbols/routes | `{"status":"ok","supportedSymbols":["SAFETH","SFT","DTRA"]}` |

- **Strictly Read-Only & Zero Secrets:** Supports `GET`, `HEAD`, and `OPTIONS` (CORS `Access-Control-Allow-Origin: *`, `X-Content-Type-Options: nosniff`, `Cache-Control: public, max-age=15`); returns `405 Method Not Allowed` on writes and never exposes private keys, wallet addresses, or balances.
- **24/7 Public HTTPS Exchange Distribution:** For external exchanges unable to dial a mobile phone behind NAT, the repository also publishes the canonical baseline snapshot at [`docs/api/v1/prices.json`](docs/api/v1/prices.json) (servable via GitHub Pages HTTPS) alongside TLS reverse-proxy guidance in [`docs/PRICE_ORACLE_API.md`](docs/PRICE_ORACLE_API.md) for live dynamic `DTRA` quotes.

### 9.2 Encrypted Multi-User Balance Database & Quorum-Safe Sync (`Room v8` / SQLCipher)

To guarantee exact balance fidelity across APK version upgrades, profile switches, and cross-tab views, `DltDatabase` (`version = 8`, encrypted at rest via SQLCipher) introduces two indexed relational balance tables via non-destructive **`MIGRATION_7_8`**:

- **`wallet_balances`:** Indexed by `ownerUid`, `walletAddress`, and `symbol`; stores the authoritative computed balance snapshot for every local profile, paired P2P peer, and external `dtra-pq1...` address (including pending mempool adjustments).
- **`balance_ledger_entries`:** Indexed by `accountId`, `walletAddress`, `recordId`, and `symbol`; records the full double-entry style credit/debit history derived deterministically from sealed DAG blocks and pending records so every balance change is auditable.

**Deterministic Reconciliation & Cross-Tab Fixes:**
- **`DltBalanceEngine`:** Replays sealed DAG blocks and pending mempool records uniformly using integer `BigInteger` units (ten-thousandths of a `SAFETH` for `0.0005` reserve precision), registering profile addresses, paired peer addresses, and external recipient addresses automatically. Upload, Wallet, and Admin Control Wallet screens all read from the same reconciled balance state so outgoing sends (for example, sending `10 SAFETH Cash` to a paired peer such as Sovereign Node 2) deduct immediately across every tab.
- **Quorum-Failure Phantom-Record Guard (`queueOnNoQuorum = false`):** Previously, when a quorum-required treasury send failed to achieve BFT quorum, `settleInstantRecords` could still insert a pending record that deducted balances locally without sealing. All **14** quorum-required callers in `DltRepository.kt` now pass `queueOnNoQuorum = false`, preventing phantom pending deductions on failed consensus rounds.
- **Reactive Validator Ownership Ordering:** When switching active local profiles inside `ensureSharedNetworkInitialized(...)`, `activeOwnerUidFlow` and `activeOwnerLabelFlow` are now published *after* the profile's four local validators are created or claimed, preventing transient initialization races during profile switches and token onboarding.
- **Plaintext-to-SQLCipher Migration Safety:** `DltDatabase` migrates legacy plaintext SQLite databases into SQLCipher safely inside `runCatching`, force-opening the encrypted database immediately so key/cipher mismatches surface deterministically rather than failing lazily during UI writes.

### 9.3 Key Vault Hardening & Uninstall/Reinstall Full Wallet Recovery

Because Android deletes app-private SQLCipher storage and Keystore keys on uninstall, DTRA Quantum v19.0 pairs hardened at-rest key management with a verifiable, zero-permission **Uninstall / Reinstall Private Key & Balance Recovery** system (`WalletRecoveryEngine.kt` + `WalletRecoveryCard.kt` on both **Wallet** and **Identity Vault** screens):

1. **At-Rest Key Vault Hardening (`DeviceAtRestVault.kt` & `P2pIdentityManager.kt`):**
   - Explicitly tracks the active wrap mode (`vault_wrap_mode_v1`: `ks` for TEE AndroidKeyStore vs. `sw` for software AES-256-GCM) with synchronous `.commit()` writes and cross-mode decryption fallback.
   - Avoids StrongBox key invalidation quirks across OS/app updates by preferring TEE-backed AndroidKeyStore.
   - **Quarantines instead of deleting:** If a wrapped SQLCipher passphrase blob ever fails to decrypt, it is moved to `wrapped_sqlcipher_pass_quarantine_v1` rather than silently erased, preserving recoverability.
2. **Signed & Encrypted Recovery Formats (`WalletRecoveryEngine.kt`):**
   - **`DTRA-KEY-V1:`** — GZIP-compressed full recovery bundle containing the user's PQ identity keys, optional validator key DTOs (`RecoveryValidatorKeyDto`), ledger records/blocks, and balances, protected by a `SHA3-256` integrity digest and `ML-DSA-65` signature.
   - **`DTRA-ENC-V1:`** — Same compressed signed bundle wrapped with **`PBKDF2WithHmacSHA256` (`120,000` iterations)** + **`AES-256-GCM`** when a user passphrase is supplied.
   - **`.dtrabak` Backup Files (Zero Storage Permissions):** Exported and imported through Android's Storage Access Framework (`CreateDocument` / `OpenDocument`) with zero broad storage permissions required.
   - **Legacy Compatibility:** `decodeRecoveryInput(...)` also restores legacy `EncryptedIdentityBackup` and `SovereignP2pIdentity` JSON payloads seamlessly.
3. **Import Verification & Safe Chain Restoration (`DltRepository.restoreFromRecoveryBundle`):**
   - Runs a live `ML-DSA-65` sign/verify keypair self-test, verifies `SHA3-256` bundle integrity and signature (rejecting tampered keys or wrong passphrases unconditionally), and validates pinned admin keys (`importRestoredIdentity(..., verifiedAdminPinSha3)`).
   - **Fresh Install vs. Active Ledger:** On a fresh auto-seeded reinstall (`isFreshAutoSeededChain`), the restored chain safely replaces the empty placeholder genesis state so old balances, admin authority, and paired peer records return immediately; on an already-active device ledger, recovery merges non-destructively while preserving other local profiles.

---

## 10. Real CSV-to-SAFETH Data Contribution & Direct Token Purchase Rails

- **Real CSV Only (`UploadScreen.kt`, `CsvDataProcessor.kt`):** Sample-data shortcuts are removed. Users pick genuine exported CSVs (`Amazon`, `eBay`, `Temu`, `Facebook`) via Android's zero-permission document picker. PII columns are hashed on device to `sha3:<10-hex-chars>`, awarding `(rowCount * 1,250) + (max(1, dataBytes / 128) * 10)` micro-SAFETH.
- **Purchase Rails (`BuyTokensCard.kt`, `TokenPurchaseManager.kt`):** Live oracle quotes across **Cash App (`$Safeth`)**, **BTC**, **HBAR**, **ETH**, and **MoonPay** card checkout.

---

## 11. Anonymous Marketplace, Ephemeral Trade Keys & Protected Image NFTs

- **Dropdown Category Filter & Custom Categories (`MarketEscrowScreen.kt`):** Compact Material 3 dropdowns allow filtering or adding custom categories on the fly across peers.
- **Per-Trade Ephemeral Listing Identities (P2-9):** When `isAnonymous = true` (default ON), `DltRepository` generates a fresh ephemeral PGP keypair per listing and masks the seller with `anonymousZkSellerAddress(itemId)` plus an `ephemeralListingKeyId`.
- **Protected Image NFTs (`ImageNftVault.kt`, `ProtectedImageNftDialog.kt`):** Stored in app-private `filesDir/nft_images/`, blurred (`14px` pixelation shield) on cards, and displayed full resolution only under `WindowManager.LayoutParams.FLAG_SECURE`.

---

## 12. Tracking-Shielded PGP + HTLC Escrow with Auto-Delete on Positive Feedback

Every trade runs a 2-of-3 **Hash Time-Locked Contract (`HTLC`)** governed by `PgpEscrowEngine.kt`, `DtraEscrowFeedbackContract.kt`, and `DltRepository.kt`:

```text
[AVAILABLE] --(Buyer locks SAFETH + SHA3-256 hashLock)--> [FUNDED_LOCKED]
     ^                                                          |    \
     +---(Timelock Refund -> [REFUNDED])------------------------+     \ (Seller commits salted
                                                                |      SHA3-256 tracking_hash;
[RELEASED_SETTLED] <--(Buyer 4-5★ + Armored ML-DSA-65 PGP       v      no plaintext on chain/P2P)
  • Listing -> SOLD    + HTLC Preimage reveal)         [DELIVERED_AWAITING_PGP]
  • NFT -> Buyer                                                |
  • ALL TRACKING AUTO-DELETED                          (Buyer 1-3★ negative)
    (Room + Contract + P2P + Ledger)                            v
                                                           [DISPUTED] (Tracking & funds held)
```

Upon positive feedback (`isPositive = true`, `4–5★` + verified `ML-DSA-65` PGP approval):
1. **Local Room Escrow Row:** `trackingCarrier = ""`, `trackingNumber = ""`, `trackingStatus = "DELETED_ON_POSITIVE_FEEDBACK"`, `deliveredAtMillis = 0L`.
2. **Smart Contract Runtime Cache:** `DtraEscrowFeedbackContract` removes `escrowId` from `committedTrackingHashes` and returns `TRACKING_DELETED` (disputes retain tracking).
3. **Ledger Tracking Records:** Pending unsealed `ESCROW_TRACKING` records (`blockIndex = -1`) are deleted directly; sealed `ESCROW_TRACKING` records (`blockIndex >= 0`) are purged (`carrier=;tracking_hash=;status=DELETED_ON_POSITIVE_FEEDBACK`, `sanitizedColumns = ""`, `encryptedPayload = null`).
4. **Authorized Audit Integrity:** `DltConsensusEngine.auditChain(...)` validates purged tracking records **only** when backed by a signed `ESCROW_RELEASE` record containing `tracking=DELETED_ON_POSITIVE_FEEDBACK`.
5. **P2P Wire Propagation:** `P2pEscrowDto.fromDomain(...)` strips all tracking fields on `RELEASED_SETTLED` escrows, and receiving peers call `purgeEscrowTrackingRecords(escDto.id)` on snapshot merge.

---

## 13. Why DTRA Quantum Is More Private Than Monero & Live 10-Point Parity Gate

### 13.1 Why DTRA Quantum Is More Private Than Monero

This section summarizes—for repository readers, auditors, and contributors—why **DTRA Quantum is architecturally more private than Monero (XMR)** across seven distinct privacy and threat-model layers, paired with an honest accounting of Monero's remaining operational advantages today.

1. **Quantum-Safe Privacy Against "Harvest Now, Decrypt Later":**  
   Monero relies on classical elliptic-curve cryptography (`Ed25519` / `CLSAG`). Any recorded Monero transaction history can be retrospectively de-anonymized once fault-tolerant quantum computers run Shor's algorithm to recover private spend keys and link real signers inside historical rings. DTRA Quantum uses **NIST post-quantum primitives end-to-end**: `ML-DSA-65/87` (FIPS 204), `SLH-DSA-128f` (FIPS 205), `ML-KEM-768` (FIPS 203), `SHA3-256` / `SHAKE-256` (FIPS 202), and `AES-256-GCM` (SP 800-38D)—protecting both **present** and **future** transaction privacy.

2. **Dynamic Ring Scaling (16 → 128) Instead of a Fixed 16-Member Ring:**  
   Monero hardcodes a fixed consensus ring size of `16`, capping per-spend ambiguity even as the UTXO set reaches ~10^8 outputs. DTRA Quantum starts at `16` and **automatically scales ring size upward with eligible pool depth** (`2,000 → 32`, `4,000 → 48`, `8,000 → 64`, `16,000 → 96`, `32,000+ → 128`). At scale, choosing 128 members from pool `P` expands combinatorial ambiguity dramatically beyond `C(P, 16)`.

3. **First-Principles Auditable Primary Hash-Ring + Strict Ring Separation:**  
   DTRA Quantum binds ring membership, canonical per-coin nullifiers (`SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)`), and `samplerVersion` inside **`DTRA-HASH-RING-PRIMARY-SHA3-V1`**, making double-spend linkability and membership verification independently auditable in pure FIPS 202 `SHA3-256` alongside the `ML-LSAG v2` lattice layer. Furthermore, `RingType.SPEND` (verifiable unspent ledger outputs) is strictly separated from `RingType.ATTESTATION` (validator/metadata identities), blocking cross-type ring poisoning.

4. **Unified Amount Privacy Pool (No Denomination Bucket Fragmentation):**  
   Monero achieves hidden amounts and a single pool via Pedersen commitments and Bulletproofs+ today. DTRA Quantum replaces fragmented denomination buckets with **`DTRA-LABRADOR-RANGE-PROOF-V1`** (`LatticeRangeProofEngine` + `DtraConfidentialPrivacyContract`), pooling all unspent outputs of an asset into a **single unified anonymity pool** (`denominationBucket = 0L`) so amount hiding never splits the decoy set into smaller buckets. *(See Section 16 item 7 for the honest reference-implementation disclosure prior to external audit.)*

5. **Metadata-Hardened Propagation & Explicit Adversary Bounds:**  
   DTRA Quantum removes `originPeerId` from `DandelionStemRelay`, rotates `rendezvousTag` per hop, randomizes stem length (`2..4`) and hop delay (`120..650 ms`), applies fixed-bucket packet padding (`1–256 KB`), emits **zero-IP `.onion` invite URIs**, and auto-probes local Tor (`:9050`) / I2P (`:4447`) SOCKS5 proxies with clean hybrid degradation. Crucially, instead of vague anonymity claims, `AuditScreen` reports the exact **`STEM-CAPTURE UPPER_BOUND <= 1 - (1 - k/N)^h`** and explicitly notes it covers **stem-hop capture only** (excluding timing correlation, fluff-phase correlation, and non-uniform graph topology).

6. **End-to-End Commerce & Messaging Privacy Monero Does Not Have:**  
   Monero is a currency layer only; real-world buyers and sellers routinely lose privacy to external marketplaces, reused trade addresses, retained shipping tracking numbers, and logged chat apps. DTRA Quantum integrates the entire private commerce lifecycle natively on-device:
   - **Default-ON anonymous marketplace listings** (`isPrivacyDefaultOn = true`) with **per-trade ephemeral listing keys** (no long-term seller linkability).
   - **2-of-3 `SHA3-256` HTLC escrow** with **salted tracking commitments** (zero plaintext tracking on ledger or P2P) and **automatic tracking deletion on positive feedback** across Room, smart contract cache, ledger records, and P2P sync DTOs.
   - **Protected Image NFTs** blurred at rest and restricted to full view under `FLAG_SECURE`.
   - **RAM-only `ML-KEM-768` + `ML-DSA-65` PGP P2P chat** with `14-day` max hard self-destruct TTL (`10s–14d`), Burn-on-View, remote `ChatWipeSignal`, `CharArray` zero-fill, `FLAG_SECURE` + Recents screenshot blocking, and **zero SQLite chat tables**.

7. **Stronger Default Key Hygiene, Governance & Live Self-Auditing:**  
   View-key delegation is **strictly OFF by default** (`viewKeyDelegationEnabled = false`), local profiles sit inside an Android Keystore/StrongBox `AES-256-GCM` vault with `PBKDF2WithHmacSHA256` backups, mainnet contract resets require a **cross-device 3-of-4 PQC quorum** deduplicated by `devicePeerId`, live P2P session, and normalized network endpoint (`4 local validators = 1 device`), and every device ships the live **10-point `MoneroParityGate`** inside `AuditScreen`.

> **Honest Scope Note (Where Monero Remains Ahead Operationally Today):**  
> Being more private **by architecture and total privacy surface** does not erase operational maturity facts. On a fresh genesis network today, Monero still leads in **(a) realized UTXO pool depth** (`~10^8` live outputs vs. DTRA's `< 2,000`/asset `PENDING_POOL`), **(b) years of public third-party cryptanalysis** of `CLSAG`/`Bulletproofs+`/`Dandelion++` (vs. DTRA's `EXTERNAL_AUDIT` packet tracked for **IACR Cryptology ePrint Archive** & **NIST PQC Forum**), **(c) empirically calibrated Gamma parameters** (vs. DTRA's `INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA` awaiting `>= 500` global / `>= 200` per-bucket testnet spends), and **(d) proxy deployment** (DTRA probes external Tor/I2P rather than bundling an embedded daemon, honestly reporting `PENDING_TRANSPORT` when unbound). We keep all four gates visible on-device rather than hiding them.

### 13.2 Head-to-Head: DTRA Quantum vs. Monero (XMR)

A rigorous comparison highlights **where DTRA Quantum is more private and structurally stronger than Monero today**, where both align, and where Monero retains an operational maturity advantage that DTRA discloses honestly rather than hiding:

| Security / Privacy Dimension | Monero (XMR) | DTRA Quantum (v35.0 / Contracts v2.1.0) | Verdict |
|---|---|---|---|
| **Quantum Resistance (Signatures & KEM)** | Classical `Ed25519` / `CLSAG` (broken by Shor's algorithm; retroactive harvest risk) | **NIST FIPS 204 `ML-DSA-65/87`, FIPS 205 `SLH-DSA-128f`, FIPS 203 `ML-KEM-768`, FIPS 202 `SHA3-256`** | **DTRA Stronger** |
| **Primary Hash-Ring Layer & Version Binding** | Not applicable (classical curve only) | **`DTRA-HASH-RING-PRIMARY-SHA3-V1`** primary first-principles SHA3-256 verification layer + `samplerVersion` binding | **DTRA Stronger** |
| **Ring Size (Min / Target)** | Fixed `16` (consensus) | **Dynamic `16` to `128`** scaling with pool depth ($2{,}000 \to 32, 4{,}000 \to 48, 8{,}000 \to 64, 32{,}000 \to 128$) | **DTRA Stronger** |
| **Ring Type Separation** | Spendable UTXOs only (currency-only ledger) | Strict **`SPEND`** (verifiable ledger outputs) vs. **`ATTESTATION`** (validator/metadata identities) separation | **DTRA Stronger** |
| **Canonical Per-Coin Nullifiers** | Deterministic Ed25519 key image | Consensus-recomputed **`SHA3-256("DTRA-NULLIFIER-V1" \|\| oneTimeOutputPubKey \|\| assetId)`**; user nonces ignored | **Parity (PQ-Native)** |
| **Amount Privacy & Unified Pool** | Pedersen commitments + Bulletproofs+ (live, hides arbitrary amounts, single pool) | **SIS 64-bit CDS OR-proofs + balance Sigma (`DTRA-PQ-BITRANGE-SIS-V1`)**, **single unified pool per asset** *(in-house tested; external review open)* | **PQ Zero-Knowledge (In-House Audited)** |
| **Decoy Age Sampling** | Gamma (`19.28` / `1.61`), empirically studied on XMR | `GAMMA-AGE-V1` + **`samplerVersion` digest binding** + dual calibration gates (**`500` global / `200` per-bucket**) | **Stronger Spec; Prior Pending Data** |
| **Network Propagation & Adversary Bound** | Dandelion++ (origin-free stem/uff) | Mutually authenticated PQ P2P (`DTRA-P2P-PQCHAN-V1`), hardened Dandelion++, padding `1–256 KB` + **`UPPER_BOUND ≤ 1 - (1 - k/N)^h`** | **DTRA Stronger (Explicit Bound)** |
| **Overlay Transport & Invites** | Optional Tor/I2P via `--tx-proxy` | Zero-IP `.onion` invites + RFC 1928 Orbot (`:9050`/`[::1]`:9050/`:9150`) & I2P (`:4447`) probe + LAN bypass + DNS-leak-safe SOCKS5 | **Parity (Honest Probe + LAN Bypass)** |
| **Reset / Upgrade Governance** | Hardfork / community consensus | **Cross-device 3-of-4 PQ-authenticated quorum (`DTRA-THRESHOLD-RESET-V2`)** + pinned PQC treasury keys + 1x genesis launch | **DTRA Stronger** |
| **Zero-Trace Marketplace & Escrow** | Currency layer only (external third-party markets leak metadata) | Native **Default-ON anonymous listings**, per-trade ephemeral keys, **2-of-3 HTLC escrow**, salted `SHA3-256` tracking commitments, **auto-delete on positive feedback**, `FLAG_SECURE` NFTs | **DTRA Stronger** |
| **Ephemeral Private Messaging** | None built in | Native **RAM-only `ML-KEM-768` + `ML-DSA-65` PGP chat** (`CharArray` zero-fill, TTL/burn-after-read, `FLAG_SECURE`, zero SQLite tables) | **DTRA Stronger** |
| **Key Vault & Uninstall Recovery** | Encrypted wallet file; view keys often shared with light servers | **TEE Keystore `AES-256-GCM` vault** (wrap-mode + quarantine), **`DTRA-KEY-V1` / `DTRA-ENC-V1` (120k PBKDF2)** `.dtrabak` full recovery, view-key **OFF** | **DTRA Stronger** |
| **Live On-Device Parity Auditing** | External explorers / third-party docs | Built-in **10-point `MoneroParityGate`** + completed in-house audit (`docs/IN_HOUSE_AUDIT_REPORT.md`) + `AuditScreen` | **DTRA Stronger** |
| **Pool Depth (Operational Today)** | **~10^8 UTXOs** | Fresh genesis (`< 2,000` outputs/asset, amber bootstrapping banner, strictly honest `PENDING_POOL`) | **Monero Ahead Today (Operational)** |
| **External Cryptanalysis History** | **Years of public CLSAG, Bulletproofs+ & Dandelion++ review** | **In-house audits completed** (`IN-HOUSE DONE`); independent external IACR ePrint / NIST PQC Forum review still open | **Monero Ahead Today (External Longevity)** |

**Bottom Line:** On **cryptographic architecture** (post-quantum primitives, primary SHA3-256 hash ring, PQ channel transport, `DTRA-PQ-BITRANGE-SIS-V1` unified range proofs, dynamic ring scaling up to 128, pinned PQC treasury keys, live-peer endpoint-deduplicated 3-of-4 quorum, explicit stem-capture adversary bounds, Keystore/view-key defaults) and **end-to-end privacy surface** (built-in anonymous marketplace, auto-deleting tracking escrow, and RAM-only PGP chat), **DTRA Quantum is more private and structurally stronger than Monero**. Operationally, Monero remains ahead today on **realized pool depth** (~$10^8$ UTXOs vs. fresh genesis `< 2,000`/asset), **independent external cryptanalysis longevity**, and **empirical Gamma calibration data**.

### 13.3 Live 10-Point Monero Parity Gate (On-Device Status)

Exact runtime mapping from `MoneroParityGate.evaluate(...)` in `DagPrivacyPrimitives.kt`:

| # | Gate Criterion | Status on Fresh Genesis Node | Upgrade Condition / Notes |
|---|---|---|---|
| 1 | Canonical per-coin nullifier | **`PASS`** | Recomputed & globally deduplicated; user nonce cannot evade double-spend |
| 2 | Separated spend vs attestation rings | **`TESTNET_SPEC`** | Ledger outputs only; dynamic scaling 16–128; `500` global / `200` per-bucket calibration gates; `samplerVersion` in ring envelope |
| 3 | Amount privacy (`DTRA-PQ-BITRANGE-SIS-V1` & unified pool) | **`PASS`** | Real 64-bit CDS OR-proofs & balance Sigma verification LIVE; legacy simulated version rejected; unified single pool per asset |
| 4 | Live anonymity pool threshold | **`PENDING_POOL`** | Amber bootstrapping banner until `>= 2,000` eligible outputs per asset (strictly honest gate) |
| 5 | Stem-capture `UPPER_BOUND` & eclipse guard | **`PENDING_POOL`** | `STEM-CAPTURE UPPER_BOUND ≤ 1 - (1 - k/N)^h` (stem-only; excl. timing/fluff/topology); `PASS` when `>= 4` `/24` subnets |
| 6 | Tor/I2P SOCKS5 transport binding | **`PENDING_TRANSPORT`** (`NO PROXY`) → **`PASS`** when Orbot/I2P bound | RFC 1928 handshake probe (`:9050`/`[::1]:9050`/`:9150`/`:4447`), background/resume re-probe, LAN bypass, one-tap Connect Orbot |
| 7 | Salted tracking + auto-delete on positive feedback | **`PASS`** | Plaintext tracking never enters ledger/P2P; auto-deleted upon positive feedback |
| 8 | Per-trade ephemeral marketplace keys | **`PASS`** | Fresh ephemeral keypair per anonymous listing; long-term peer IDs stripped |
| 9 | In-house audits completed | **`IN-HOUSE DONE`** (`EXTERNAL_AUDIT`) | `docs/IN_HOUSE_AUDIT_REPORT.md` completed (0 lint errors, all suite green); independent IACR ePrint / NIST PQC Forum review still open |
| 10 | Keystore vault, cross-device 3/4 quorum & view-key OFF | **`PASS`** *(when Keystore/TEE & OFF)* | AES-256-GCM vault, cross-device 3/4 PQ-authenticated quorum (`local 4 = 1 device`, endpoint-deduplicated), view-key OFF |

---

## 14. Mobile Performance, Cross-Platform Builds & Verified Test Results

### 14.1 PQC Algorithm Benchmarks (BouncyCastle `1.80`, Robolectric SDK 36)

| Algorithm | Standard | PQ Safe | Public Key | Sig / CT | KeyGen (ms) | Sign / Encap (ms) | Verify / Decap (ms) |
|---|---|---|---|---|---|---|---|
| `ECDSA P-256` *(Baseline only)* | FIPS 186-4 | No | `91 B` | `71 B` | `6.61` | `2.45` | `0.12` |
| `ML-DSA-44` | FIPS 204 | Yes | `1,312 B` | `2,420 B` | `0.22` | `3.55` | `0.75` |
| **`ML-DSA-65`** *(Primary)* | FIPS 204 | Yes | `1,952 B` | `3,309 B` | `0.34` | `1.47` | `0.96` |
| **`ML-DSA-87`** *(Arbitrator)* | FIPS 204 | Yes | `2,592 B` | `4,627 B` | `0.61` | `3.15` | `1.23` |
| **`ML-KEM-768`** *(KEM)* | FIPS 203 | Yes | `1,184 B` | `1,088 B` | `0.24` | `0.21` | `0.38` |
| **`SLH-DSA-128f`** *(Backup)* | FIPS 205 | Yes | `32 B` | `17,088 B` | `3.37` | `93.59` | `4.25` |

### 14.2 Cross-Platform Builds, GitHub Releases & Installation

- **Supported Target:** Native Android `7.0+` (`minSdk = 24`, `targetSdk = 37`); installation steps live in [`INSTALL.md`](INSTALL.md).
- **Android / Linux / macOS (`./build-android.sh [debug|release]`):** Builds debug APK or R8-minified signed **APK** + **AAB** + `SHA256SUMS.txt`.
- **Windows (`build-windows.bat [debug|release]`):** PowerShell keystore restoration + Windows Gradle debug/release builds.
- **GitHub Actions (`.github/workflows/build.yml`):** Dual-runner CI (`ubuntu-latest` + `windows-latest`) running unit tests, `lintDebug`, R8 release packaging, and automatic **GitHub Releases** publishing on `v*` tags.

### 14.3 Verified Automated Test Suite Breakdown (**103 / 103 Tests** Across 22 Suites)

Suite counts verified against `@Test` annotations in `app/src/test/java/com/example/*.kt` (**103 / 103 passing** in `./gradlew :app:testDebugUnitTest`, **December 22, 2026**):

| Test Suite | Tests | Passed | Coverage Summary |
|---|---|---|---|
| `DagRingSignatureTest` | `1` | `1` | `>= 16` decoy ring, canonical nullifier invariance, `ML-LSAG v2` sign/verify, Key Image double-spend, stealth scan |
| `DltQuantumTest` | `7` | `7` | `ML-DSA`, `SLH-DSA`, `ML-KEM-768`, CSV PII redaction, contract registry, PGP/HTLC verification, Image NFT vault |
| `DtraPriceOracleTest` | `3` | `3` | `$0.10` / `$1.00` pegs, dynamic DTRA upward demand & surplus valuation |
| `DtraTokenRegistryTest` | `10` | `10` | `SAFETH`, `SFT` (`21M`), `DTRA` (`10M`) caps, pinned PQC & minter auth, treasury sends & conservation |
| `DtraTransactionPolicyTest` | `5` | `5` | CSPRNG `dtra-pq1...` rotation, `0.0005 SAFETH` BigInteger reserve math |
| `EndToEndSystemVerificationTest` | `5` | `5` | Full multi-component PQC ledger, escrow, smart contract, and balance flow verification |
| `EphemeralPgpChatTest` | `5` | `5` | `ML-KEM-768 + ML-DSA-65` PGP seal/open, TTL expiry, `CharArray` zero-fill, zero chat tables, live TCP + wipe |
| `ExampleRobolectricTest` | `1` | `1` | Android app context & string resources |
| `ExampleUnitTest` | `1` | `1` | JVM baseline smoke check |
| `GenesisPersistenceRestartTest` | `4` | `4` | Cross-restart SQLCipher persistence, SAFETH send deduction, pending-empty check on failed quorum |
| `HashDeltaDtraTest` | `4` | `4` | Company/user token onboarding, live balance reads across restart, HashDelta Netlify integration |
| `MainnetHardeningSecurityTest` | `5` | `5` | `DTRA-PQ-BITRANGE-SIS-V1` proof/tamper rejection, pinned admin enforcement, PQ channel auth, Room migrations |
| `MainnetPrivacyUpgradesTest` | `4` | `4` | Mainnet privacy hardening checks across range proofs, stealth envelopes, and relay metadata |
| `OrbotSocks5ProxyTest` | `4` | `4` | RFC 1928 SOCKS5 handshake acceptance, non-SOCKS5 rejection, private LAN/loopback proxy bypass rules |
| `P2pMeshTest` | `1` | `1` | `.onion` invite URI (no raw IP leak), LAN rendezvous, dual-peer loopback PQ TCP & Dandelion++ Room sync |
| `PlatformStressTest` | `5` | `5` | 16-node cluster, 24 KEM handshakes, 70 burst calls, 20 exploit waves, 20-round/100-record audit, ZK escrow |
| `PriceOracleApiServerTest` | `3` | `3` | HTTP `/api/v1/prices`, `/{symbol}`, `/ticker`, `/health`, CORS `OPTIONS`, `404` / read-only `405` |
| `PrivacyHardeningP0ToP3Test` | `14` | `14` | Nullifier/sampler mismatch rejection, gamma replay, bucket conservation, stem bound, 3/4 quorum, parity gate |
| `QrCodeUtilsTest` | `4` | `4` | Permanent `dtra-pq1...` & `dtra-peer://` QR encoding/decoding & validation |
| `SmartContractV2AndOneClickLaunchTest` | `6` | `6` | All 5 v2.1.0 contracts, one-click launch, anonymous market listings, optional ring proof rejection |
| `TokenPurchaseManagerTest` | `9` | `9` | Cash App `$Safeth`, BTC/HBAR/ETH public chain matching, MoonPay rails |
| `WalletUninstallRecoveryTest` | `2` | `2` | Encrypted `DTRA-ENC-V1` full wipe/reinstall recovery, wrong-pass & tamper rejection, legacy JSON restore |
| **Total** | **`103`** | **`103`** | **100% Pass** — clean compilation and R8-ready release packaging |

---

## 15. Application Modules & Source Code Map

```text
/
├── README.md                                  # Repository overview, API & release guide
├── INSTALL.md                                 # End-user & maintainer Android install instructions
├── WHITEPAPER.md                              # Technical White Paper v19.0 (App v47.0)
├── WHITEPAPER.pdf                             # Synchronized PDF White Paper (mirrored to netlify-site/docs/)
├── DTRA_QUANTUM_ARTICLE.md                    # Protocol Overview Article
├── DTRA_QUANTUM_ARTICLE.pdf                   # Synchronized PDF Article
├── docs/
│   ├── IN_HOUSE_AUDIT_REPORT.md               # Completed in-house audit report (0 lint errors)
│   ├── PRICE_ORACLE_API.md                    # Exchange Price Oracle HTTP API documentation
│   ├── api/v1/prices.json                     # Static baseline JSON price feed ($0.10 / $1.00 / $10.00)
│   └── EXTERNAL_AUDIT_PACKET.md               # External IACR ePrint & NIST PQC Forum packet (open)
├── build-android.sh / build-windows.bat       # Debug & signed release Android builds
├── .github/workflows/build.yml                # Dual-OS CI + GitHub Releases APK/AAB publisher
├── contracts/                                 # v2.1.0 smart contract JSON specs & README
│   ├── README.md
│   ├── DtraProductMarketV1.json               # 0.0.1464649-MKT
│   ├── DtraEscrowTrackFeedbackV1.json         # 0.0.1464649-ESC (auto-delete tracking)
│   ├── DtraCsvSafethSwapV1.json               # 0.0.1464649-CSV
│   ├── DtraWalletVaultV1.json                 # 0.0.1464649-WLT
│   └── DtraConfidentialPrivacyV1.json         # 0.0.1464649-ZKP
└── app/src/
    ├── main/java/com/example/
    │   ├── MainActivity.kt                    # Adaptive nav, inset safety, ON_RESUME Orbot probe, FLAG_SECURE
    │   ├── p2p/
    │   │   ├── P2pSecureChannel.kt            # DTRA-P2P-PQCHAN-V1 (ML-KEM-768 + ML-DSA + AES-256-GCM)
    │   │   ├── DtraP2pMeshEngine.kt           # TCP, NSD, RFC 1928 Orbot/I2P probe + LAN bypass, Dandelion++
    │   │   ├── OrbotHelper.kt                 # Zero-permission Tor/I2P detection & Orbot START wake-up
    │   │   ├── P2pIdentityManager.kt          # Keystore AES-GCM vault, PQC admin key pinning, restored import
    │   │   ├── WalletRecoveryEngine.kt        # DTRA-KEY-V1 / DTRA-ENC-V1 (120k PBKDF2) + .dtrabak recovery
    │   │   └── P2pProtocol.kt                 # Onion invites, tracking-stripped escrow DTOs
    │   ├── crypto/
    │   │   ├── DeviceAtRestVault.kt           # SQLCipher key wrap-mode (ks/sw), cross-fallback & quarantine
    │   │   ├── QuantumCryptoEngine.kt         # ML-KEM-768, ML-DSA-65/87, SLH-DSA-128f, SHA3/SHAKE
    │   │   ├── PqRangeProofEngine.kt          # DTRA-PQ-BITRANGE-SIS-V1 64-bit OR-proof + balance Sigma
    │   │   ├── DagRingSignatureEngine.kt      # Canonical nullifiers, dynamic 16–128 rings, GAMMA-AGE-V1
    │   │   ├── DagPrivacyPrimitives.kt        # HashRingPrimary, LatticeRangeProofEngine, ParityGate
    │   │   ├── PgpMessageEngine.kt            # Armored ML-DSA-65 + ML-KEM-768 RAM-only chat
    │   │   ├── PgpEscrowEngine.kt             # Armored PGP + HTLC verification
    │   │   ├── QrCodeUtils.kt                 # Offline ZXing permanent address & P2P QR generation/parsing
    │   │   ├── MerkleTree.kt                  # Domain-separated SHA3-256 Merkle trees
    │   │   └── ImageNftVault.kt               # Private vault & pixelation shield
    │   ├── dlt/
    │   │   ├── DltModels.kt                   # Core models incl. EscrowTransaction.isTrackingDeleted
    │   │   ├── DltConsensusEngine.kt          # DAG consensus, audit, authorized purged-tracking check
    │   │   ├── DtraPriceOracle.kt             # Deterministic USD quotes (SAFETH $0.10, SFT $1.00, DTRA $10+)
    │   │   ├── PriceOracleApiServer.kt        # Read-only HTTP/1.1 JSON API (:8787) for exchanges
    │   │   ├── DtraSmartContractEngine.kt     # v2.1.0 runtime, 3/4 PQ-authenticated threshold reset quorum
    │   │   └── contracts/                     # 5 v2.1.0 contracts + DtraContractRegistry
    │   ├── data/
    │   │   ├── DltDatabase.kt / DltDao.kt     # SQLCipher Room v8 + MIGRATION_1_2..7_8 + purge queries
    │   │   ├── DltEntities.kt                 # Incl. wallet_balances & balance_ledger_entries
    │   │   ├── DltBalanceEngine.kt            # Deterministic multi-user balance & ledger reconciliation
    │   │   └── DltRepository.kt               # P2P merge, quorum-safe writes, full recovery export/import
    │   └── ui/
    │       ├── DltViewModel.kt                # StateFlow orchestration, 1x genesis, recovery, Price API
    │       ├── screens/                       # Upload, MarketEscrow, Ledger, Wallet, Audit, Nodes, Messages, IdentityVault
    │       └── components/                    # WalletRecoveryCard, ExpandableTinyQrCode, QrScannerDialog, AdminTreasuryControlCard, BuyTokensCard
    └── test/java/com/example/                 # 22 test suites (103/103 passing)
```

---

## 16. Honest Architectural Disclosures & Threat Model Scope

1. **Dual-Layer Primary SHA3-256 + ML-LSAG v2 Lattice ZK:** The primary verification layer rests unconditionally on NIST FIPS 202 SHA3-256 (`DTRA-HASH-RING-PRIMARY-SHA3-V1`). The module-lattice ring over $R_q$ ($N = 64$, $q = 8{,}380{,}417$) provides post-quantum zero-knowledge and linkability. In-house audits are complete (`docs/IN_HOUSE_AUDIT_REPORT.md`); independent external review via **IACR Cryptology ePrint Archive** and **NIST PQC Forum** remains open (`docs/EXTERNAL_AUDIT_PACKET.md`).
2. **External Orbot / I2P Daemon & LAN Bypass:** The APK probes external local SOCKS5 proxies (`127.0.0.1:9050`, `[::1]:9050`, `:9150`, `:4447`) via RFC 1928 handshake and wakes Orbot on request, while bypassing the proxy for local Wi-Fi LAN peers so local mesh sync continues cleanly. Without an active proxy, Parity Gate Item #6 honestly reports **`PENDING_TRANSPORT` (`NO PROXY`)**.
3. **Unvalidated Gamma Prior:** `GAMMA-AGE-V1` constants (`19.28` / `1.61`) are inherited from Monero and remain labeled `INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA` until re-fitted on `>= 500` global / `>= 200` per-bucket real DTRA testnet spends.
4. **Stem-Capture Bound Assumptions:** `STEM-CAPTURE UPPER_BOUND ≤ 1 - (1 - k/N)^h` covers **stem-hop capture only** under independent uniform stem selection; it does **not** bound timing correlation (120–650 ms hop delay is a mitigation, not a proven bound), fluff-phase correlation, or non-uniform graph topologies.
5. **Real-World Pool & Network Diversity:** Fresh genesis nodes accurately display `PENDING_POOL` (`< 2,000` spend outputs; `< 4` `/24` subnets).
6. **Hardware Keystore, Uninstall Scope & JVM CI:** Physical Android devices use TEE-backed Android Keystore AES-256-GCM (avoiding StrongBox invalidation quirks across updates), while non-Keystore JVM test hosts fall back gracefully to software AES-256-GCM (`sw` wrap mode). Because Android removes app-private databases and Keystore keys upon uninstall, users must export a `DTRA-KEY-V1` / `DTRA-ENC-V1` recovery key or `.dtrabak` backup before uninstalling to restore balances and keys on reinstall.
7. **Compact SIS Range Proof Parameters (`PqRangeProofEngine`):** `DTRA-PQ-BITRANGE-SIS-V1` executes real 64-bit CDS 1-out-of-2 OR-proofs and balance Sigma proofs (`$Q = 2^{127}-1, N=16, K=3$`) rather than simulated norms, using compact ring dimensions for mobile speed (~305 ms prove / ~120 ms verify) and awaiting external cryptographic peer review.
8. **Exchange Price API Availability:** Port `8787` on a mobile device reaches LAN/VPN/tunnel callers while the app is open; always-on public HTTPS consumption by external exchanges requires either GitHub Pages serving [`docs/api/v1/prices.json`](docs/api/v1/prices.json) or an always-on TLS reverse proxy in front of a dedicated node.
9. **Least-Privilege Permissions:** Only `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `POST_NOTIFICATIONS`, and optional `CAMERA` (`android:required="false"`) are declared; broad storage permissions are omitted in favor of zero-permission Android pickers.

---

## 17. Roadmap & Independent Verification Plan

1. **Named Audit Submissions (IACR ePrint & NIST PQC Forum):** Submit `docs/EXTERNAL_AUDIT_PACKET.md` with deterministic on-chain ledger receipt anchor `AUDIT_SUBMISSION_ANCHOR`.
2. **DTRA-Native Gamma Calibration:** Collect `>= 500` global / `>= 200` per-bucket real testnet inter-spend round ages and publish re-fitted parameters from `GammaCalibrationTool`.
3. **LaBRADOR Lattice Range Proofs (Shipped in v17.0):** 64-bit decomposition, balance response norm verification, unified single pool, and smart contract verification implemented.
4. **Dynamic Ring Size Expansion (Shipped in v17.0):** Automated scaling from 16 up to 128 as eligible spend pool grows.
5. **Bundled / Persistent Overlay Routing & Mixnet:** Integrate embedded Tor/I2P or Loopix/Nym-style stratified Poisson-delay mix routing so Item #6 transitions reliably to `PASS` without requiring external Orbot/I2P setup.
6. **Signed Carrier Oracles:** Pair salted `SHA3-256` tracking commitments with signed carrier delivery attestations (zero tracking numbers exposed).

---

## 18. Standards, References & Attribution

- **NIST FIPS 202:** *SHA-3 Standard (`SHA3-256`, `SHAKE-256`)*.
- **NIST FIPS 203:** *Module-Lattice-Based Key-Encapsulation Mechanism Standard (`ML-KEM-768`)*.
- **NIST FIPS 204:** *Module-Lattice-Based Digital Signature Standard (`ML-DSA-44`, `ML-DSA-65`, `ML-DSA-87`)*.
- **NIST FIPS 205:** *Stateless Hash-Based Digital Signature Standard (`SLH-DSA-128f`)*.
- **NIST SP 800-38D:** *Galois/Counter Mode (`AES-256-GCM`)*.
- **BouncyCastle Crypto API (`1.80`):** Java/Kotlin NIST PQC provider (`bcprov-jdk18on`, `bcpkix-jdk18on`).
- **Dandelion++:** Bojja Venkatakrishnan et al., *Lightweight Anonymity for Cryptocurrency P2P Networks*.
- **Android Platform Security:** Android Keystore / StrongBox, `WindowManager.LayoutParams.FLAG_SECURE`, `NsdManager`, zero-permission Photo/Document Pickers, and `FileProvider`.

---

**Authorship & Copyright Notice**  
Prepared for repository publication and technical review by **Rev. Joseph W. Lathus** (`JoeTattooski@gmail.com`), **Safeth Ministries**.  
**© 2026 Safeth Ministries. All Rights Reserved.**
