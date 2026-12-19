# DTRA Quantum: Sovereign P2P Post-Quantum DAG Ledger, Hardened ML-LSAG v2 Ring Signatures, Smart Contracts v2.1.0, and Zero-Trace Ephemeral Commerce

**Technical White Paper — Version 15.0 (Protocol v3 • Contracts v2.1.0 • App v30.0)**  
**Author:** Rev. Joseph W. Lathus (`JoeTattooski@gmail.com`)  
**Organization:** Safeth Ministries  
**Copyright:** © 2026 Safeth Ministries. All Rights Reserved.  
**Date:** December 19, 2026  
**Repository Identifier:** `com.aistudio.dtraquantum.vqxkzm` (`dtra-pqc-p2p-mainnet-v1`)  
**Platform Anchor:** `SAFETH Cash (0.0.1464649)` • `SAFETH Token (SFT)` • `DTRA Token (DTRA)`

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Vision, Problem Statement, and Design Principles](#2-vision-problem-statement-and-design-principles)
3. [Sovereign P2P System Architecture](#3-sovereign-p2p-system-architecture)
4. [Post-Quantum Cryptographic Foundation & Hash-Ring Fallback](#4-post-quantum-cryptographic-foundation--hash-ring-fallback)
5. [Hardened DAG-Style ML-LSAG v2 Ring Signatures, Nullifiers & Denomination Buckets](#5-hardened-dag-style-ml-lsag-v2-ring-signatures-nullifiers--denomination-buckets)
6. [Hardened Dandelion++ P2P Mesh, Eclipse Defenses & Onion Rendezvous Invites](#6-hardened-dandelion-p2p-mesh-eclipse-defenses--onion-rendezvous-invites)
7. [RAM-Only Ephemeral PGP-Encrypted P2P Messaging (`FLAG_SECURE`)](#7-ram-only-ephemeral-pgp-encrypted-p2p-messaging-flag_secure)
8. [DTRA Smart Contract Suite v2.1.0, One-Click Launch & Reset/Redeploy](#8-dtra-smart-contract-suite-v210-one-click-launch--resetredeploy)
9. [Tokenomics, Live Price Oracle, Admin Control Wallet & Default-ON Privacy](#9-tokenomics-live-price-oracle-admin-control-wallet--default-on-privacy)
10. [Real CSV-to-SAFETH Data Contribution & Direct Token Purchase Rails](#10-real-csv-to-safeth-data-contribution--direct-token-purchase-rails)
11. [Anonymous Marketplace, Ephemeral Trade Keys & Protected Image NFTs](#11-anonymous-marketplace-ephemeral-trade-keys--protected-image-nfts)
12. [Tracking-Shielded PGP + HTLC Escrow with Auto-Delete on Positive Feedback](#12-tracking-shielded-pgp--htlc-escrow-with-auto-delete-on-positive-feedback)
13. [Live 10-Point Monero Parity Gate & Honest Comparative Analysis](#13-live-10-point-monero-parity-gate--honest-comparative-analysis)
14. [Mobile Performance, Audits, Cross-Platform Builds & Test Results](#14-mobile-performance-audits-cross-platform-builds--test-results)
15. [Application Modules & Source Code Map](#15-application-modules--source-code-map)
16. [Honest Architectural Disclosures & Threat Model Scope](#16-honest-architectural-disclosures--threat-model-scope)
17. [Roadmap & Independent Verification Plan](#17-roadmap--independent-verification-plan)
18. [Standards, References & Attribution](#18-standards-references--attribution)

---

## 1. Executive Summary

**DTRA Quantum** is a sovereign, peer-to-peer, post-quantum distributed ledger platform built in Kotlin and Jetpack Compose Material Design 3 by **Safeth Ministries** (`com.aistudio.dtraquantum.vqxkzm`, **`versionCode = 30`, `versionName = "30.0"`**, smart contract suite **`v2.1.0`**), with reproducible **Android (`build-android.sh`)** and **Windows (`build-windows.bat`)** build pipelines and dual-OS GitHub Actions CI.

In **Version 15.0**, DTRA Quantum documents the completed **P0–P3 privacy hardening pass**, **v2.1.0 smart contracts** with **one-click launch and Reset & Redeploy controls** inside the Admin Control Wallet, and **automatic deletion of all shipment tracking data upon positive feedback**. Every centralized cloud backend—including Firebase, Cloud Firestore, and Google Sign-In—remains completely removed in favor of a **zero-server Sovereign P2P TCP + LAN NSD + hardened Dandelion++ mesh**.

Every participating device operates **four active post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768` key encapsulation) synchronized directly peer-to-peer across `dtra-pqc-p2p-mainnet-v1`.

Key engineering milestones verified in the current build (**December 19, 2026**):

- **P0-1 Canonical Per-Coin Nullifiers (`DagRingSignatureEngine`):** Replaces user-controlled spend nonces with a consensus-enforced canonical function: `spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)`. Verifiers recompute and reject any mismatched nonce or duplicate key image globally in DAG state.
- **P0-2 Separated `SPEND` vs. `ATTESTATION` Rings:** Spend rings accept strictly committed, unspent ledger outputs matching asset ID and denomination bucket (never mixing validator or live peer identities). An honest bootstrapping banner surfaces whenever the eligible pool is below **`MIN_SPEND_POOL_THRESHOLD = 2,000`**.
- **P0-3 Deterministic Gamma/Age-Matched Decoy Sampler (`GAMMA-AGE-V1`):** Published deterministic sampler (`GAMMA_SHAPE = 19.28`, `GAMMA_RATE = 1.61`), byte-for-byte replay verification (`replayVerifySpendRing`), and raised ring sizes (**`16` minimum, `32` target**).
- **P0-4 Denomination Bucket Conservation & Hash-Ring Fallback:** Enforces discrete bucket conservation live via `DenominationBuckets` and smart contract `verifyBucketConservation` while staging ML-LWE lattice range proofs; pairs every ring proof with a conservative **`DTRA-HASH-RING-FALLBACK-SHA3-V1`** digest.
- **P1-5/6/7 Hardened Dandelion++ & Zero-IP Invites:** Removes `originPeerId` from `DandelionStemRelay`, rotates per-hop `rendezvousTag`, randomizes stem hops (`2..4`) and hop delays (`120..650 ms`), pads packets to fixed `1,024 B` buckets, tracks `/24` subnet (`>= 4`) and ASN (`>= 2`) diversity with peer scoring/blacklisting, publishes a `PassiveAdversaryBound` epsilon formula, and encodes shareable invite URIs as **`dtra-peer://<v3onion>.onion:<port>?rdv=...`** with zero raw IP exposure.
- **P2-8/9 Tracking Shielding & Automatic Deletion on Positive Feedback:** Commits `SHA3-256` salted tracking hashes (`tracking_hash=...`) and seals preimages via `ML-KEM-768` so plaintext tracking numbers never hit ledger blocks or P2P wire snapshots. Upon **positive feedback (4–5★ + PGP approval)**, all tracking metadata (`carrier`, `trackingNumber`, `trackingHashSha3`, `encryptedTrackingEnvelopeJson`, `deliveredAtMillis`, contract cache, pending records, and sealed record payloads) is **automatically purged everywhere**, while keeping chain audits valid only when backed by a signed `ESCROW_RELEASE` attestation. Anonymous listings generate **per-trade ephemeral keypairs**.
- **P3-11 Keystore-Wrapped Identity Vault & 10-Point `MoneroParityGate`:** Wraps local identity secrets with Android Keystore AES-256-GCM (StrongBox → TEE → JVM fallback), exports backups encrypted with **`PBKDF2WithHmacSHA256` (120,000 iterations) + AES-256-GCM**, defaults view-key delegation strictly **OFF**, and displays a live 10-point parity checklist in `AuditScreen`.
- **Smart Contract Suite v2.1.0 & Admin Reset/Redeploy:** All five contracts (`0.0.1464649-MKT`, `-ESC`, `-CSV`, `-WLT`, `-ZKP`) reflect P0–P3 guarantees and expose both **One-Click Launch All 3 Tokens & 5 Smart Contracts** and **Reset & Redeploy 5 Contracts (v2.1.0)** inside **Wallet → Admin Control Wallet**.
- **RAM-Only Ephemeral PGP Messaging (`FLAG_SECURE`):** Volatile `CharArray`-backed buffers zeroed with `\u0000` on TTL expiry (`10s–15m`), **Burn on View** (`5s`), remote `ChatWipeSignal`, or panic wipe—zero Room chat tables or disk traces.
- **60 / 60 Automated Unit & Robolectric Tests Passing (`0` failures, `0` errors, `0` skipped)** across **13 suites** plus clean `compile_applet` Android APK build.

---

## 2. Vision, Problem Statement, and Design Principles

### 2.1 Challenges Addressed

1. **Quantum "Harvest Now, Decrypt Later" Risk:** Elliptic-curve systems (`secp256k1`, `Ed25519`, pairing SNARKs) face key recovery, forgery, and retrospective ring de-anonymization under Shor's algorithm.
2. **Cloud Relay & Metadata Leakage:** Mobile apps backed by central databases, REST proxies, or OAuth logins expose IP-to-wallet links, social graphs, and trade metadata to operators.
3. **False Privacy Guarantees & Weak Nullifiers:** User-selectable spend nonces break double-spend linkability, mixing identities into spend rings ruins auditability, and plaintext shipping tracking leaks buyer/seller graphs.
4. **Forensic Persistence in Trade Chat & Completed Orders:** Storing chat messages or completed shipment tracking numbers on device or on-chain preserves linkable surveillance records long after settlement.

### 2.2 DTRA Quantum Design Principles

| Principle | Architectural Implementation |
|---|---|
| **Post-Quantum Native + Fallback** | Every validator, DAG block, ring proof (`ML-LSAG v2`), stealth envelope, escrow approval, and chat message uses NIST PQC (`ML-DSA`, `SLH-DSA`, `ML-KEM`, `SHA3-256`) plus `DTRA-HASH-RING-FALLBACK-SHA3-V1`. |
| **Zero-Server Sovereignty** | Direct TCP sockets, LAN NSD (`_dtra-pqc._tcp.`), onion rendezvous invite URIs, local Keystore-wrapped Identity Vault, and hardened Dandelion++ remove cloud servers completely. |
| **Verifiable Anonymity Discipline** | Canonical per-coin nullifiers, separated `SPEND`/`ATTESTATION` rings, deterministic `GAMMA-AGE-V1` decoy sampling, denomination buckets, and an honest `2,000`-output pool gate. |
| **Default-ON Anonymity & Auto-Purge** | `isPrivacyDefaultOn = true` across transfers/listings; `viewKeyDelegationEnabled = false` by default; all tracking info auto-deletes on positive feedback; private PGP chat stays strictly in RAM. |
| **Algorithmic Diversity** | Consensus combines lattice (`ML-DSA-65/87`) and hash-based (`SLH-DSA-128f`) validators so a single cryptanalytic break cannot forge finality. |
| **Intellectual Honesty** | `AuditScreen`'s 10-point `MoneroParityGate` separates `PASS`, `PENDING_POOL`, and `EXTERNAL_AUDIT` status openly. |

---

## 3. Sovereign P2P System Architecture

DTRA Quantum uses a modular MVVM + Repository architecture on Android (`minSdk = 24`, `targetSdk = 37`, `compileSdk = 37`) with adaptive `NavigationBar` (compact) and `NavigationRail` (medium/expanded) layouts:

```text
+-----------------------------------------------------------------------------+
|                        JETPACK COMPOSE M3 UI LAYER                          |
|  UploadScreen  |  MarketEscrowScreen  |  LedgerScreen  |  WalletScreen      |
|  AuditScreen   |  MessagesScreen (FLAG_SECURE) | IdentityVaultScreen        |
|  NodesScreen   |  AdminTreasuryControlCard (1-Click Launch + Reset v2.1.0)  |
+-----------------------------------------------------------------------------+
                                      |
                           StateFlow / Coroutines
                                      v
+-----------------------------------------------------------------------------+
|                          VIEWMODEL ORCHESTRATION                            |
|                             DltViewModel.kt                                 |
|  P2P Mesh • ML-LSAG v2 • Tracking Auto-Purge • RAM Chat TTL • Price Oracle  |
+-----------------------------------------------------------------------------+
       |                       |                       |                 |
       v                       v                       v                 v
+--------------+    +--------------------+    +----------------+   +----------+
| Sovereign    |    |  Cryptographic &   |    | Consensus &    |   | Smart    |
| P2P Mesh     |    |  Privacy Core      |    | Tokenomics     |   | Contract |
|              |    |                    |    |                |   | Engine   |
| - DtraP2pMesh|    | - QuantumCryptoEng |    | - DltConsensus |   |   v2.1.0 |
|   Engine     |    | - DagRingSignature |    |   (audit+purge)|   | - 5 Core |
| - P2pIdentity|    |   Engine (ML-LSAG) |    | - DtraPrice    |   | - Custom |
|   Manager    |    | - DagPrivacy       |    |   Oracle       |   | - Reset/ |
|   (Keystore) |    |   Primitives       |    | - TokenRegistry|   |   Redepl |
| - Dandelion++|    | - PgpMessageEngine |    | - TxPolicy     |   | - Defense|
+--------------+    +--------------------+    +----------------+   +----------+
       |                                              |
       +----------------------+-----------------------+
                              v
+-----------------------------------------------------------------------------+
|                     LOCAL PERSISTENCE (Room SQLite v6)                      |
|  DltDatabase: validators, blocks, records, marketplace_items, escrows,      |
|               nfts, token_purchases, p2p_peers                              |
|  (Zero SQLite/disk chat tables • Tracking wiped on positive feedback)       |
+-----------------------------------------------------------------------------+
```

### Navigation Routes (`MainActivity.kt`, `@Serializable` Navigation Compose)

1. **`UploadRoute` (`UploadScreen`):** Import **real CSV files only** (`Amazon`, `eBay`, `Temu`, `Facebook`) via Android SAF picker, preview `SHA3-256` PII redaction & `SAFETH Cash` rewards, sign into DAG, and inspect P2P mesh status.
2. **`MarketRoute` (`MarketEscrowScreen`):** Dropdown category filtering & custom category creation, Default-ON anonymous listings with **per-trade ephemeral listing keys**, `FLAG_SECURE` Image NFTs, HTLC escrow purchase, tracking commitment updates, positive feedback release (**auto-deleting all tracking data**), or timelock refund.
3. **`LedgerRoute` (`LedgerScreen`):** Inspect DAG consensus rounds, `previousHash`/`otherParentHash` links, `ML-LSAG v2` ring proofs & canonical key images, purged tracking tombstones, Merkle inclusion proofs, and Protected Image NFTs.
4. **`WalletRoute` (`WalletScreen`):** Manage `SAFETH Cash`, `SAFETH Token`, and `DTRA Token` with live USD quotes from `DtraPriceOracle`, **Default-ON privacy toggle**, rotating `dtra-pq1...` tags, `BuyTokensCard` rails (`$Safeth`, BTC, HBAR, ETH, MoonPay), and `AdminTreasuryControlCard` featuring **One-Click Launch All 3 Tokens & 5 Smart Contracts** plus **Reset & Redeploy 5 Contracts (v2.1.0)**.
5. **`MessagesRoute` (`MessagesScreen`):** `FLAG_SECURE`-protected RAM-only ephemeral PGP P2P chat (`10s–15m` TTL, **Burn on View**, remote `ChatWipeSignal`, **Panic Wipe All**).
6. **`AuditRoute` (`AuditScreen`):** Full chain + ring-signature + key-image + tracking-erasure verification, tamper injection/restoration, `ML-KEM-768` handshakes, PQC benchmarks, exploit probes, and the live **10-point `MoneroParityGate`** (including an amber bootstrapping banner when spend outputs `< 2,000`).
7. **`IdentityVaultRoute` (`IdentityVaultScreen`):** Manage local Keystore-wrapped profiles, view storage security badge, toggle opt-in view-key delegation (**default OFF**), copy `.onion` rendezvous `dtra-peer://` invite URIs, and export `PBKDF2WithHmacSHA256` + AES-256-GCM encrypted backups.

---

## 4. Post-Quantum Cryptographic Foundation & Hash-Ring Fallback

Implemented in `app/src/main/java/com/example/crypto/` using BouncyCastle `1.80` (`bcprov-jdk18on`, `bcpkix-jdk18on`) and JCA `AES/GCM/NoPadding`:

| Layer | Standard / Scheme | Role in DTRA Quantum |
|---|---|---|
| **Hashing** | NIST FIPS 202 (`SHA3-256`) | DAG headers, domain-separated Merkle trees (`0x00`/`0x01`), HTLC locks, canonical nullifiers, salted tracking commitments, PII redaction |
| **XOF / KDF** | NIST FIPS 202 (`SHAKE-256`) & `PBKDF2WithHmacSHA256` | Symmetric key derivation, lattice matrix $A$, ring challenges, and 120,000-round encrypted identity backup wrapping |
| **Key Encapsulation** | NIST FIPS 203 (`ML-KEM-768`) | Peer gossip, buyer bundles, smart contract envelopes, stealth outputs, sealed tracking preimages, and ephemeral PGP chat |
| **AEAD Cipher** | NIST SP 800-38D (`AES-256-GCM`) | 12-byte random IV + 128-bit tag for all encapsulated payloads and local Keystore identity vault storage |
| **Primary Signatures** | NIST FIPS 204 (`ML-DSA-65`) | Alpha/Beta validators, PGP escrow approvals, private PGP chat auth, NFTs |
| **High-Sec Signatures** | NIST FIPS 204 (`ML-DSA-87`) | Arbitrator Validator Gamma (`256-bit` PQ category) |
| **Backup Signatures** | NIST FIPS 205 (`SLH-DSA-128f`) | Hash-based Edge Relay Delta (`SHA2-128f`) |
| **DAG Ring + Fallback** | `ML-LSAG v2` + `DTRA-HASH-RING-FALLBACK-SHA3-V1` | Module-lattice ring proofs paired with conservative SHA3-256 commitment binding across canonical nullifier, DAG anchor, ring member keys, and key image |

---

## 5. Hardened DAG-Style ML-LSAG v2 Ring Signatures, Nullifiers & Denomination Buckets

Implemented in `DagRingSignatureEngine.kt` and `DagPrivacyPrimitives.kt`, every P0 correctness issue identified in the prior security review is fixed directly in executable code:

### 5.1 Algebraic Parameters Over Cyclotomic Ring $R_q$

- **Polynomial Ring:** $R_q = \mathbb{Z}_q[X]/(X^{64}+1)$, prime modulus $q = 8{,}380{,}417$, dimensions $M = 2$, $K = 3$.
- **Zero Trusted Setup:** Public matrix $A$ derives deterministically via `SHAKE-256` from `"DTRA-DAG-ML-LSAG-MATRIX-A-V1"`.
- **Statistical ZK Rejection Sampling:** Challenge Hamming weight `28`, mask bound `32,767`, signer response norm $\|z_\pi\|_\infty \le 32{,}739$.

### 5.2 Canonical Per-Coin Nullifiers (P0-1)

Signers **cannot** pick arbitrary spend nonces to evade double-spend detection:

```text
spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)
I          := H_p(spendNonce) · s   (mod q)
```

- Verifiers recompute `spendNonce` strictly from the declared input (`oneTimeOutputPubKey`) and `assetId`, rejecting any proof whose `spendNonce`, `keyImageSha3`, or `hashFallbackDigestHex` differs.
- Consensus maintains a global key-image set and rejects duplicate key images across blocks and instant settlements.
- **Result:** distinct coins produce unlinkable nullifiers; attempting to spend the same coin twice always produces the identical key image and is blocked immediately.

### 5.3 Separated `SPEND` vs. `ATTESTATION` Rings & Gamma Replay Sampler (P0-2 & P0-3)

| Ring Type | Allowed Members | Purpose |
|---|---|---|
| **`RingType.SPEND`** | Only unspent one-time ledger outputs matching `assetId` and `denominationBucket` (`isLedgerOutput = true`) | Hides which coin is spent; independently replayable from ledger state alone |
| **`RingType.ATTESTATION`** | Validator / DAG peer identities | Hides which identity attested to metadata (e.g., listing/escrow record) |

- **Ring Size:** Raised to **`DEFAULT_MIN_RING_SIZE = 16`** minimum, **`TARGET_RING_SIZE = 32`** target.
- **Deterministic Sampler (`GAMMA-AGE-V1`):** Uses `GAMMA_SHAPE = 19.28` and `GAMMA_RATE = 1.61` seeded strictly from `ledgerStateRootSha3`, `assetId`, `denominationBucket`, and `targetRingSize`. Any auditor calls `replayVerifySpendRing(ringMembers, assetId, denominationBucket, minRingSize)` to verify homogeneity and replay compliance.
- **Honest Pool Gate:** `MIN_SPEND_POOL_THRESHOLD = 2,000` eligible outputs per asset/bucket. Until reached, `AuditScreen` displays an amber bootstrapping banner rather than overclaiming mainnet anonymity.

### 5.4 Denomination Bucket Value Conservation (P0-4)

- **Live Interim Shipped:** `DenominationBuckets` decomposes transfer values into discrete decimal buckets (`1`, `10`, `100`, `1,000`, `10,000`, ...). Both consensus logic and smart contract `DtraConfidentialPrivacyV1.verifyBucketConservation` enforce non-negative counts and exact conservation `sum(inputs) = sum(outputs) + sum(fees)`.
- **Target Upgrade (Roadmap):** Module-LWE commitments paired with lattice range proofs (LaBRADOR / Lattice Bulletproofs) to hide arbitrary amounts once externally peer-reviewed.

---

## 6. Hardened Dandelion++ P2P Mesh, Eclipse Defenses & Onion Rendezvous Invites

Implemented across `DtraP2pMeshEngine.kt`, `P2pProtocol.kt`, and `NetworkAdversaryModel`:

- **Eclipse Resistance & Peer Scoring (P1-5):** Tracks `/24` IPv4 subnet buckets (`MIN_DIVERSE_SUBNETS = 4`) and ASN buckets (`MIN_DIVERSE_ASNS = 2`, mapping `.onion` to `AS-TOR-ONION`), plus peer behavior scoring and automatic blacklisting for non-standard relay deviations.
- **Hardened Dandelion++ Stem Relay (P1-6):**
  - Removed `originPeerId` entirely from `P2pWireEnvelope.DandelionStemRelay`.
  - Uses per-hop rotating `rendezvousTag`, randomized stem length (`2..4` hops), randomized per-hop delay (`120..650 ms`), and fixed-bucket packet padding (`1,024 B`, trimmed on receipt) to counter timing and packet-size correlation.
  - Publishes an explicit analytical passive adversary upper bound:
    `epsilon <= min(1.0, p + (1 - p) * (1 - (1 - p)^(stemHops - 1)) * 0.25)` where `p = k / N` is the colluding relay fraction.
- **Onion Rendezvous Invites (P1-7):** `P2pInviteCodec.encode(...)` emits **`dtra-peer://<v3onion>.onion:<port>?rdv=...`** with zero raw IP address leakage. LAN discovery remains scoped locally via `registerLanRendezvous(...)` and Android `NsdManager`.

---

## 7. RAM-Only Ephemeral PGP-Encrypted P2P Messaging (`FLAG_SECURE`)

Implemented in `PgpMessageEngine.kt` and `MessagesScreen.kt`:

1. **Armored PQC PGP Envelopes:** Plaintext `CharArray` converts to UTF-8 (intermediate bytes zeroed immediately), signs `DTRA-PGP-MSG-V1|...` with **`ML-DSA-65`**, wraps in `-----BEGIN DTRA PGP PRIVATE MESSAGE-----`, and seals with the recipient's **`ML-KEM-768`** public key + `AES-256-GCM`.
2. **Volatile RAM-Only Buffers:** Zero `chat`, `message`, or `pgp_msg` tables exist in Room SQLite v6 (verified by `EphemeralPgpChatTest`), and zero plaintext hits disk or `SharedPreferences`.
3. **Deterministic Destruction & OS Protection:** TTL presets (`10s`, `30s`, `1m`, `5m`, `15m`), **Burn on View** (`5s`), `Erase Now`, `Wipe Thread`, `Panic Wipe All`, remote P2P `ChatWipeSignal`, active `\u0000` `CharArray` zeroing on teardown, and `WindowManager.LayoutParams.FLAG_SECURE` on `MessagesRoute`.

---

## 8. DTRA Smart Contract Suite v2.1.0, One-Click Launch & Reset/Redeploy

All five portable manifests in `/contracts/` and executable contracts in `app/src/main/java/com/example/dlt/contracts/` are upgraded to **v2.1.0**:

| Contract | Address | Category | v2.1.0 Capabilities |
|---|---|---|---|
| **`DtraProductMarketV1`** | `0.0.1464649-MKT` | Marketplace | Default-ON anonymous listings, **per-trade ephemeral listing keys**, dynamic custom categories, `FLAG_SECURE` Product Image NFTs, canonical `ML-LSAG v2` attestation proofs |
| **`DtraEscrowTrackFeedbackV1`** | `0.0.1464649-ESC` | Escrow | 2-of-3 `SHA3-256` HTLC lock, **salted `SHA3-256` tracking commitments** (zero plaintext tracking), **automatic tracking deletion on positive feedback**, `wipeEphemeralChat` RAM signal, `< 4★` dispute hold, and timelock refund |
| **`DtraCsvSafethSwapV1`** | `0.0.1464649-CSV` | Data Swap | Real exported CSV only, `SHA3-256` PII redaction, anti-replay digest cache (cleared on reset), `SAFETH Cash` minting |
| **`DtraWalletVaultV1`** | `0.0.1464649-WLT` | Treasury | Multi-token treasury (`SAFETH`, `SFT`, `DTRA`), denomination bucket metadata, Keystore-wrapped vault, view-key OFF, one-click genesis launch |
| **`DtraConfidentialPrivacyV1`** | `0.0.1464649-ZKP` | Privacy | `verifyDagRingTransfer` (canonical nullifier + `RingType` + SHA3 hash fallback + spent key-image cache), **`verifyBucketConservation`**, `verifyEphemeralPgpSession` |

### Admin One-Click Launch & Reset/Redeploy Controls

Inside **Wallet → Admin Control Wallet** (`AdminTreasuryControlCard.kt`, restricted to `JoeTattooski@gmail.com`):
- **One-Click Launch All 3 Tokens & 5 Smart Contracts** (`admin_one_click_launch_all_button`) launches `SAFETH`, `SFT`, and `DTRA` genesis supplies plus all 5 contracts onto the P2P DAG in a single action.
- **Individual Deploy Buttons** allow launching tokens or deploying the 5 contracts separately.
- **Reset & Redeploy 5 Contracts (v2.1.0)** (`admin_reset_redeploy_contracts_button`) calls `DtraSmartContractEngine.resetAndRedeployAllContracts(...)`, clearing `spentKeyImages`, `seenDatasetDigests`, committed tracking hashes, quarantined patterns, and threat counters (`threatScore = 5`, `currentNonce = 1`) before cleanly redeploying all 5 v2.1.0 contracts on a fresh consensus round.

---

## 9. Tokenomics, Live Price Oracle, Admin Control Wallet & Default-ON Privacy

| Asset | Identifier | Genesis Supply | Cap Policy | Oracle Valuation |
|---|---|---|---|---|
| **Safeth Cash (`SAFETH`)** | `0.0.1464649` | `3,140,000,000` | Admin Mintable (`JoeTattooski@gmail.com`) | **$0.10 USD** (Pegged) |
| **Safeth Token (`SFT`)** | `DtraWalletVaultV1` | `21,000,000` | Hard Cap (Non-Mintable) | **$1.00 USD** (Fixed) |
| **DTRA Token (`DTRA`)** | `DtraWalletVaultV1` | `10,000,000` | Hard Cap (Non-Mintable) | **$10.00 USD Base** (`$1.00–$100.00` Dynamic) |

- Every fee-eligible record routes `0.0005 SAFETH` to `TEAM_RESERVE_ADDRESS` (`dtra-pq1safeth0005team`) using integer arithmetic (`BigInteger` / `Long`).
- `DtraPriceOracle` deterministically computes dynamic `DTRA` pricing from `TREASURY_SEND`, `TOKEN_TRANSFER`, and marketplace/escrow velocity across identical peer ledger states.
- `isPrivacyDefaultOn = true` persists locally, automatically attaching `ML-LSAG` ring proofs, stealth envelopes, and rotating `dtra-pq1...` outgoing tags unless explicitly toggled off.
- Incoming transfers trigger deposit banners (`DepositNotificationHelper`) and cash-register audio alerts (`CashRegisterSoundPlayer`).

---

## 10. Real CSV-to-SAFETH Data Contribution & Direct Token Purchase Rails

- **Real CSV Only (`UploadScreen.kt`, `CsvDataProcessor.kt`):** Sample-data shortcuts are removed. Users pick genuine exported CSVs (`Amazon`, `eBay`, `Temu`, `Facebook`) via Android's zero-permission document picker. PII columns (`email`, `phone`, `address`, `street`, `zip`, `name`, `buyer`, `customer`, `card`, `ip`, `ssn`, `account`) are hashed on device to `sha3:<10-hex-chars>`, awarding `(rowCount * 1,250) + (max(1, dataBytes / 128) * 10)` micro-SAFETH.
- **Purchase Rails (`BuyTokensCard.kt`, `TokenPurchaseManager.kt`):** Live oracle quotes across **Cash App (`$Safeth`)**, **BTC**, **HBAR**, **ETH**, and **MoonPay** card checkout.

---

## 11. Anonymous Marketplace, Ephemeral Trade Keys & Protected Image NFTs

- **Dropdown Category Filter & Custom Categories (`MarketEscrowScreen.kt`):** Compact Material 3 dropdowns allow filtering or adding custom categories on the fly across peers.
- **Per-Trade Ephemeral Listing Identities (P2-9):** When `isAnonymous = true` (default ON), `DltRepository` generates a fresh ephemeral PGP keypair per listing and masks the seller with a deterministic `anonymousZkSellerAddress(itemId)` plus an `ephemeralListingKeyId`, preventing cross-listing seller correlation.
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

### How Automatic Tracking Deletion Works

Upon positive feedback (`isPositive = true`, `4–5★` + verified `ML-DSA-65` PGP approval):
1. **Local Room Escrow Row:** `trackingCarrier = ""`, `trackingNumber = ""`, `trackingStatus = "DELETED_ON_POSITIVE_FEEDBACK"`, `deliveredAtMillis = 0L`.
2. **Smart Contract Runtime Cache:** `DtraEscrowFeedbackContract` removes `escrowId` from `committedTrackingHashes` and returns `TRACKING_DELETED` (negative feedback disputes retain tracking).
3. **Ledger Tracking Records:** Pending unsealed `ESCROW_TRACKING` records (`blockIndex = -1`) are deleted directly; sealed `ESCROW_TRACKING` records (`blockIndex >= 0`) are purged (`subject = "Tracking Deleted (Positive Feedback)"`, `payload = "escrow=$escrowId;carrier=;tracking_hash=;status=DELETED_ON_POSITIVE_FEEDBACK"`, `sanitizedColumns = ""`, `encryptedPayload = null`).
4. **Verifiable Chain Audit:** `DltConsensusEngine.auditChain(...)` validates purged tracking records **only** when backed by a valid, PQC-signed `ESCROW_RELEASE` record containing `tracking=DELETED_ON_POSITIVE_FEEDBACK`—preventing unauthorized tracking erasure on open/disputed orders while keeping Merkle roots intact.
5. **P2P Wire Propagation:** `P2pEscrowDto.fromDomain(...)` strips all tracking fields (`carrier`, `number`, `hash`, `envelope`, `deliveredAtMillis`) on `RELEASED_SETTLED` escrows, and receiving peers automatically run `purgeEscrowTrackingRecords(escDto.id)` during snapshot merge.
6. **UI Display:** `MarketEscrowScreen` shows `"Auto-deleted on positive feedback"` and never pre-fills placeholder tracking numbers after deletion.

---

## 13. Live 10-Point Monero Parity Gate & Honest Comparative Analysis

`AuditScreen` evaluates `MoneroParityGate.evaluate(...)` live in real time:

| # | Gate Criterion | Current Build Status | Notes |
|---|---|---|---|
| 1 | Canonical per-coin nullifier (no user nonce) | **`PASS`** | Recomputed & globally deduplicated in consensus |
| 2 | Separated `SPEND` vs `ATTESTATION` rings | **`PASS`** | Ledger outputs only in spend rings; min 16 / target 32 |
| 3 | Deterministic gamma/age decoy sampler | **`PASS`** | `GAMMA-AGE-V1` (`shape=19.28`, `rate=1.61`) + replay verifier |
| 4 | Committed anonymity pool (`>= 2,000` outputs) | **`PENDING_POOL`** | Amber banner displayed until live ledger pool reaches 2,000 |
| 5 | Value conservation (denomination buckets) | **`PASS`** | Live interim conservation enforced; lattice range proofs staged |
| 6 | Hardened Dandelion++ & adversary bound | **`PASS` / `PENDING_POOL`** | No `originPeerId`, padded `1,024 B` packets; requires `>= 4` `/24` subnets |
| 7 | Zero-IP invite URIs (`.onion` rendezvous) | **`PASS`** | `dtra-peer://<v3onion>.onion:<port>?rdv=...` |
| 8 | Tracking shielding & auto-delete on positive feedback | **`PASS`** | Salted `SHA3-256` hash while active; purged completely on positive release |
| 9 | Independent third-party academic cryptanalysis | **`EXTERNAL_AUDIT`** | Required prior to institutional mainnet capital deployment |
| 10 | Keystore vault, view-key OFF & encrypted backup | **`PASS`** | AES-256-GCM Keystore wrapper, `PBKDF2` 120k export, view-key OFF |

---

## 14. Mobile Performance, Audits, Cross-Platform Builds & Test Results

### 14.1 PQC Algorithm Benchmarks (BouncyCastle `1.80`, Robolectric SDK 36)

| Algorithm | Standard | PQ Safe | Public Key | Sig / CT | KeyGen (ms) | Sign / Encap (ms) | Verify / Decap (ms) |
|---|---|---|---|---|---|---|---|
| `ECDSA P-256` *(Baseline only)* | FIPS 186-4 | No | `91 B` | `71 B` | `6.61` | `2.45` | `0.12` |
| `ML-DSA-44` | FIPS 204 | Yes | `1,312 B` | `2,420 B` | `0.22` | `3.55` | `0.75` |
| **`ML-DSA-65`** *(Primary)* | FIPS 204 | Yes | `1,952 B` | `3,309 B` | `0.34` | `1.47` | `0.96` |
| **`ML-DSA-87`** *(Arbitrator)* | FIPS 204 | Yes | `2,592 B` | `4,627 B` | `0.61` | `3.15` | `1.23` |
| **`ML-KEM-768`** *(KEM)* | FIPS 203 | Yes | `1,184 B` | `1,088 B` | `0.24` | `0.21` | `0.38` |
| **`SLH-DSA-128f`** *(Backup)* | FIPS 205 | Yes | `32 B` | `17,088 B` | `3.37` | `93.59` | `4.25` |

### 14.2 Cross-Platform Reproducible Builds & CI

- **Android / Linux / macOS (`./build-android.sh`):** Restores `debug.keystore`, runs `:app:testDebugUnitTest :app:assembleDebug --no-daemon`, outputs `.build-outputs/app-debug.apk`.
- **Windows (`build-windows.bat`):** PowerShell keystore restoration + `gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
- **GitHub Actions (`.github/workflows/build.yml`):** Dual-runner CI (`ubuntu-latest` + `windows-latest`).

### 14.3 Verified Automated Test Suite Breakdown (**60 / 60 Passed**, `0` Failed, `0` Errors, `0` Skipped)

Verified directly from `app/build/test-results/testDebugUnitTest/TEST-*.xml` on **December 19, 2026**:

| Test Suite | Tests | Passed | Runtime | Coverage Summary |
|---|---|---|---|---|
| `DagRingSignatureTest` | `1` | `1` | `0.071 s` | `>= 16` decoy ring, canonical nullifier invariance, `ML-LSAG v2` sign/verify, Key Image double-spend check, `ML-KEM-768` stealth scan |
| `PrivacyHardeningP0ToP3Test` | `8` | `8` | `6.039 s` | Spoofed nonce & hash fallback rejection, gamma replay determinism, bucket conservation contract, adversary bound/padding/onion invites, tracking commitment & zero plaintext, **auto-deletion on positive feedback + authorized audit check**, Keystore encrypted vault & 10-point parity gate, **v2.1.0 contract reset & redeploy** |
| `SmartContractV2AndOneClickLaunchTest` | `6` | `6` | `1.527 s` | All 5 v2.1.0 contracts, one-click launch, anonymous market listings, optional ring proof rejection |
| `EphemeralPgpChatTest` | `3` | `3` | `0.234 s` | `ML-KEM-768 + ML-DSA-65` PGP seal/open, TTL expiry, `CharArray` zero-fill, zero Room chat tables, live TCP chat + `ChatWipeSignal` |
| `P2pMeshTest` | `1` | `1` | `1.386 s` | `.onion` invite URI (no raw IP leak), LAN rendezvous, dual-peer loopback TCP handshake & Dandelion++ Room sync |
| `PlatformStressTest` | `5` | `5` | `15.184 s` | 16-node cluster, 24 KEM handshakes, 70 burst calls, 20 exploit waves, 20-round/100-record audit, E2E ZK listing & escrow |
| `DltQuantumTest` | `7` | `7` | `1.729 s` | `ML-DSA`, `SLH-DSA`, `ML-KEM-768`, CSV PII redaction, contract registry, PGP/HTLC verification, Image NFT vault |
| `DtraTokenRegistryTest` | `10` | `10` | `0.704 s` | `SAFETH`, `SFT` (`21M`), `DTRA` (`10M`) caps, minter authorization, treasury sends & conservation |
| `DtraPriceOracleTest` | `3` | `3` | `0.012 s` | `$0.10` / `$1.00` pegs, dynamic DTRA upward demand & surplus valuation |
| `DtraTransactionPolicyTest` | `5` | `5` | `0.188 s` | CSPRNG `dtra-pq1...` rotation, `0.0005 SAFETH` BigInteger reserve math |
| `TokenPurchaseManagerTest` | `9` | `9` | `0.117 s` | Cash App `$Safeth`, BTC/HBAR/ETH public chain matching, MoonPay rails |
| `ExampleRobolectricTest` | `1` | `1` | `0.029 s` | Android app context & string resources |
| `ExampleUnitTest` | `1` | `1` | `0.000 s` | JVM baseline smoke check |
| **Total** | **`60`** | **`60`** | **100% Pass** | Full Android APK compilation verified via `compile_applet` |

---

## 15. Application Modules & Source Code Map

```text
/
├── WHITEPAPER.md                              # Technical White Paper v15.0 (current build)
├── WHITEPAPER.pdf                             # Synchronized PDF White Paper
├── DTRA_QUANTUM_ARTICLE.md                    # Protocol Deep-Dive Article (current build)
├── DTRA_QUANTUM_ARTICLE.pdf                   # Synchronized PDF Article
├── build-android.sh / build-windows.bat       # Reproducible Android & Windows builds
├── .github/workflows/build.yml                # Dual-OS GitHub Actions CI
├── contracts/                                 # v2.1.0 smart contract JSON specs & README
│   ├── README.md
│   ├── DtraProductMarketV1.json               # 0.0.1464649-MKT
│   ├── DtraEscrowTrackFeedbackV1.json         # 0.0.1464649-ESC (auto-delete tracking)
│   ├── DtraCsvSafethSwapV1.json               # 0.0.1464649-CSV
│   ├── DtraWalletVaultV1.json                 # 0.0.1464649-WLT
│   └── DtraConfidentialPrivacyV1.json         # 0.0.1464649-ZKP
└── app/src/
    ├── main/java/com/example/
    │   ├── MainActivity.kt                    # Adaptive nav, FLAG_SECURE, Reset/Redeploy wiring
    │   ├── p2p/
    │   │   ├── DtraP2pMeshEngine.kt           # TCP, NSD, hardened Dandelion++, subnet/ASN scoring
    │   │   ├── P2pIdentityManager.kt          # Keystore AES-GCM vault, PBKDF2 backup, view-key OFF
    │   │   └── P2pProtocol.kt                 # Onion invites, tracking-stripped escrow DTOs
    │   ├── crypto/
    │   │   ├── QuantumCryptoEngine.kt         # ML-KEM-768, ML-DSA-65/87, SLH-DSA-128f, SHA3/SHAKE
    │   │   ├── DagRingSignatureEngine.kt      # Canonical nullifiers, SPEND/ATTESTATION, GAMMA-AGE-V1
    │   │   ├── DagPrivacyPrimitives.kt        # Buckets, HashRingFallback, TrackingCommitment, ParityGate
    │   │   ├── PgpMessageEngine.kt            # Armored ML-DSA-65 + ML-KEM-768 RAM-only chat
    │   │   ├── PgpEscrowEngine.kt             # Armored PGP + HTLC verification
    │   │   ├── MerkleTree.kt                  # Domain-separated SHA3-256 Merkle trees
    │   │   └── ImageNftVault.kt               # Private vault & pixelation shield
    │   ├── dlt/
    │   │   ├── DltModels.kt                   # Core models incl. EscrowTransaction.isTrackingDeleted
    │   │   ├── DltConsensusEngine.kt          # DAG consensus, audit, authorized purged-tracking check
    │   │   ├── DtraSmartContractEngine.kt     # v2.1.0 runtime, defense engine & resetAndRedeployAll
    │   │   └── contracts/                     # 5 v2.1.0 contracts + DtraContractRegistry
    │   ├── data/
    │   │   ├── DltDatabase.kt / DltDao.kt     # Room v6 + pending/sealed tracking purge queries
    │   │   └── DltRepository.kt               # P2P merge, auto-delete tracking on positive feedback
    │   └── ui/
    │       ├── DltViewModel.kt                # StateFlow orchestration & resetAndRedeploySmartContracts
    │       ├── screens/                       # Upload, MarketEscrow, Ledger, Wallet, Audit, Nodes, Messages, IdentityVault
    │       └── components/                    # AdminTreasuryControlCard (1-Click + Reset v2.1.0), BuyTokensCard, etc.
    └── test/java/com/example/                 # 13 test suites (60/60 passing)
```

---

## 16. Honest Architectural Disclosures & Threat Model Scope

1. **Custom `ML-LSAG v2` Lattice Parameters:** Built for mobile efficiency over $R_q$ ($N = 64$, $q = 8{,}380{,}417$). While backed by canonical nullifiers, gamma replay verification, and `DTRA-HASH-RING-FALLBACK-SHA3-V1`, it still requires **independent third-party lattice cryptanalysis** before institutional high-value deployment.
2. **Real-World Anonymity Pool & Network Diversity:** Software gates (`2,000` eligible spend outputs; `>= 4` `/24` subnets; `>= 2` ASNs) accurately report `PENDING_POOL` on small test clusters. Real-world crowd privacy grows strictly with active independent network participants.
3. **Interim Bucket Conservation vs. Full Lattice Range Proofs:** Amount privacy currently uses discrete denomination buckets; full ML-LWE commitment + lattice range proofs remain staged on the roadmap.
4. **Mixnet & Full Carrier Oracle Integration:** Optional Loopix/Nym-style stratified mixnet transport and cryptographically signed external carrier delivery oracles are planned follow-on upgrades.
5. **JVM vs. Device Hardware Keystore:** On physical Android devices, `P2pIdentityManager` wraps secrets via StrongBox or TEE-backed Android Keystore AES-256-GCM; non-Keystore JVM unit test hosts fall back gracefully to software AES-256-GCM so automated CI remains deterministic.
6. **Least-Privilege Permissions:** Only `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, and `POST_NOTIFICATIONS` are requested; broad storage permissions are omitted in favor of zero-permission Android pickers.

---

## 17. Roadmap & Independent Verification Plan

1. **External Academic Cryptanalysis:** Independent review of `DagRingSignatureEngine` ($R_q$ margins, rejection-sampling constant-time properties), `DtraP2pMeshEngine`, and `PgpMessageEngine`.
2. **Lattice Range Proofs:** Ship ML-LWE commitments + LaBRADOR-style / Lattice Bulletproofs range proofs with public parameter sets and replay test vectors.
3. **Stratified Mixnet Layer:** Add optional Loopix/Nym-style Poisson-delay mix routing for marketplace and ephemeral PGP messaging.
4. **Signed Carrier Oracles & Key Rotation:** Pair salted `SHA3-256` tracking commitments with signed carrier delivery attestations (zero tracking numbers exposed).
5. **STUN / TURN / QUIC & Tor/I2P Daemon Binding:** Bind `.onion`/I2P invite URIs directly to embedded Tor/I2P transports for cross-carrier NAT traversal.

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
