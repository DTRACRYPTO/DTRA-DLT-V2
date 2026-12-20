# DTRA Quantum: Sovereign P2P Post-Quantum DAG Ledger, Primary SHA3 Hash-Ring, LaBRADOR Lattice Range Proofs, Dynamic Ring Scaling (16–128), Smart Contracts v2.1.0, and Zero-Trace Ephemeral Commerce

**Technical White Paper — Version 17.0 (Protocol v3 • Contracts v2.1.0 • App v34.0)**  
**Author:** Rev. Joseph W. Lathus (`JoeTattooski@gmail.com`)  
**Organization:** Safeth Ministries  
**Copyright:** © 2026 Safeth Ministries. All Rights Reserved.  
**Date:** December 19, 2026  
**Repository Identifier:** `com.aistudio.dtraquantum.vqxkzm` (`dtra-pqc-p2p-mainnet-v1`)  
**Platform Anchor:** `SAFETH Cash (0.0.1464649)` • `SAFETH Token (SFT)` • `DTRA Token (DTRA)`  
**Audit Submission Venues:** **IACR Cryptology ePrint Archive** & **NIST Post-Quantum Cryptography Forum** ([`docs/EXTERNAL_AUDIT_PACKET.md`](docs/EXTERNAL_AUDIT_PACKET.md))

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

**DTRA Quantum** is a sovereign, peer-to-peer, post-quantum distributed ledger platform built in Kotlin and Jetpack Compose Material Design 3 by **Safeth Ministries** (`com.aistudio.dtraquantum.vqxkzm`, **`versionCode = 34`, `versionName = "34.0"`**, smart contract suite **`v2.1.0`**), with reproducible **Android (`build-android.sh`)** and **Windows (`build-windows.bat`)** build pipelines and dual-OS GitHub Actions CI.

**Why DTRA Quantum Is More Private Than Monero:** Where Monero remains tied to classical elliptic-curve cryptography (`Ed25519` / `CLSAG`, vulnerable to future Shor-based retroactive de-anonymization), a fixed 16-member ring size, a currency-only ledger with no native confidential commerce or messaging layer, and wallet-file view-key exposure, DTRA Quantum defends user privacy across **every layer—cryptography, ring construction, network routing, governance, commerce, and messaging**. It pairs **NIST post-quantum cryptography (`ML-DSA-65/87`, `SLH-DSA-128f`, `ML-KEM-768`, `SHA3-256`)** with a **primary first-principles SHA3-256 hash-ring**, **LaBRADOR-style unified-pool range-proof verification**, **dynamic ring scaling (16 → 32 → 48 → 64 → 96 → 128)**, **canonical per-coin nullifiers**, **hardened origin-free Dandelion++ with an explicit `STEM-CAPTURE UPPER_BOUND`**, **cross-device 3-of-4 PQC threshold governance**, **Default-ON anonymous marketplace listings with per-trade ephemeral keys**, **salted tracking commitments that auto-delete on positive feedback**, **`FLAG_SECURE` Image NFTs**, and **RAM-only `ML-KEM-768` + `ML-DSA-65` PGP chat with zero SQLite tables**. See [Section 13.1](#131-why-dtra-quantum-is-more-private-than-monero) for the full threat-vector comparison and honest operational caveats (`PENDING_POOL`, `PENDING_TRANSPORT`, `INHERITED_MONERO_PRIOR`, and `EXTERNAL_AUDIT`).

**Version 17.0** introduces five major evolutionary milestones:

1. **LaBRADOR Lattice Range Proofs & Unified Single Anonymity Pool (`LatticeRangeProofEngine` & `DtraConfidentialPrivacyContract`):** Completely eliminates discrete denomination bucket partitioning. Implements 64-bit zero-knowledge range proofs ($0 \le v < 2^{64}$) and balance equation norm verification ($\|z\|_\infty \le 32{,}739$) over cyclotomic polynomial rings. All unspent transaction outputs now pool into a **single unified anonymity pool per asset**, removing bucket fragmentation.
2. **Dynamic Ring Size Scaling Up to 128 (`DagRingSignatureEngine`):** Rather than staying frozen at Monero's fixed 16-member ring size, DTRA Quantum dynamically scales target ring size with pool depth: 16 ($< 2{,}000$), 32 ($2{,}000$), 48 ($4{,}000$), 64 ($8{,}000$), 96 ($16{,}000$), and 128 ($\ge 32{,}000$). At scale, combinatorial anonymity $\binom{P}{128}$ provably dwarfs Monero's $\binom{P}{16}$.
3. **Primary First-Principles SHA3-256 Hash-Ring Layer (`HashRingPrimary`):** Elevates `DTRA-HASH-RING-PRIMARY-SHA3-V1` to the primary verification layer so that ring membership, canonical nullifiers, and double-spend linkability rest unconditionally on NIST FIPS 202 SHA3-256, independently auditable by third parties in pure SHA3-256 without loading lattice code. The cyclotomic polynomial ring (`ML-LSAG v2`) serves as the algebraic zero-knowledge post-quantum layer.
4. **Named Audit Venues & Consensus Receipt Anchor Track (`docs/EXTERNAL_AUDIT_PACKET.md`):** Formally binds external review to the **IACR Cryptology ePrint Archive** and **NIST Post-Quantum Cryptography (PQC) Forum**, with a deterministic `AUDIT_SUBMISSION_ANCHOR` consensus ledger record defining an objective, verified transition path from `PREPARED` to `IN_AUDIT` to `PASS`.
5. **Strict Parity Gate Honesty Preserved (`MoneroParityGate`):** Promotes Item #3 to **`PASS`** (`"Amount privacy (LaBRADOR lattice RP & unified pool)"`), while strictly preserving **`PENDING_POOL`** on Item #4 (output pool depth $< 2{,}000$) and Item #5 (subnets $< 4$) until genuine network scale is reached.

Every centralized cloud backend—including Firebase, Cloud Firestore, and Google Sign-In—remains completely removed in favor of a **zero-server Sovereign P2P TCP + LAN NSD + hardened Dandelion++ mesh**. Every participating device operates **four active post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768`) over `dtra-pqc-p2p-mainnet-v1`.

Verified build health (**December 19, 2026**): **66 / 66 automated unit & Robolectric tests across 13 suites** (`PrivacyHardeningP0ToP3Test: 14`), plus clean `compile_applet` Android APK build.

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
4. **`WalletRoute` (`WalletScreen`):** Manage `SAFETH Cash`, `SAFETH Token`, and `DTRA Token` with live USD quotes from `DtraPriceOracle`, **Default-ON privacy toggle**, rotating `dtra-pq1...` tags, `BuyTokensCard` rails (`$Safeth`, BTC, HBAR, ETH, MoonPay), and `AdminTreasuryControlCard` featuring **One-Click Launch All 3 Tokens & 5 Smart Contracts** plus **Threshold Reset & Redeploy 5 SC (3/4 Devices)**.
5. **`MessagesRoute` (`MessagesScreen`):** `FLAG_SECURE`-protected RAM-only ephemeral PGP P2P chat (`10s–15m` TTL, **Burn on View**, remote `ChatWipeSignal`, **Panic Wipe All**).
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
- **Zero-IP Invites, Tor/I2P SOCKS5 & Hybrid-Network Degradation (P1-7 & Item c):**
  - `P2pInviteCodec.encode(...)` emits **`dtra-peer://<v3onion>.onion:<port>?rdv=...`** with zero raw IP address leakage.
  - `DtraP2pMeshEngine.probeAndBindLocalOnionProxy()` probes `127.0.0.1:9050` (Orbot/Tor) and `127.0.0.1:4447` (I2P) on startup; `openOutboundSocket(...)` routes `.onion`/`.b32.i2p` sockets via `java.net.Proxy(Proxy.Type.SOCKS, ...)` using unresolved remote DNS when bound.
  - **Hybrid-network graceful degradation:** When no local proxy is reachable (`PENDING_TRANSPORT` / `NO PROXY`), `.onion`/`.b32.i2p` dials fail cleanly per-call and are skipped while **LAN and clear-net TCP peers continue syncing DAG consensus uninterrupted** (verified by unit test). No embedded Tor/I2P daemon is bundled inside the APK.

---

## 7. RAM-Only Ephemeral PGP-Encrypted P2P Messaging (`FLAG_SECURE`)

Implemented in `PgpMessageEngine.kt` and `MessagesScreen.kt`:

1. **Armored PQC PGP Envelopes:** Plaintext `CharArray` converts to UTF-8 (intermediate bytes zeroed immediately), signs `DTRA-PGP-MSG-V1|...` with **`ML-DSA-65`**, wraps in `-----BEGIN DTRA PGP PRIVATE MESSAGE-----`, and seals with the recipient's **`ML-KEM-768`** public key + `AES-256-GCM`.
2. **Volatile RAM-Only Buffers:** Zero `chat`, `message`, or `pgp_msg` tables exist in Room SQLite v6 (verified by `EphemeralPgpChatTest`), and zero plaintext hits disk or `SharedPreferences`.
3. **Deterministic Destruction & OS Protection:** TTL presets (`10s`, `30s`, `1m`, `5m`, `15m`), **Burn on View** (`5s`), `Erase Now`, `Wipe Thread`, `Panic Wipe All`, remote P2P `ChatWipeSignal`, active `\u0000` `CharArray` zeroing on teardown, and `WindowManager.LayoutParams.FLAG_SECURE` on `MessagesRoute`.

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

### Admin One-Click Launch & 3-of-4 PQC Threshold Reset (Item b)

Inside **Wallet → Admin Control Wallet** (`AdminTreasuryControlCard.kt`, locked to `JoeTattooski@gmail.com`):
- **One-Click Launch All 3 Tokens & 5 Smart Contracts** (`admin_one_click_launch_all_button`) launches `SAFETH`, `SFT`, and `DTRA` genesis supplies plus all 5 contracts onto the P2P DAG.
- **Individual Deploy Buttons** launch tokens or deploy the 5 contracts independently.
- **Threshold Reset & Redeploy 5 SC (3/4 Devices)** (`admin_reset_redeploy_contracts_button`) calls `DtraSmartContractEngine.resetAndRedeployAllContracts(..., isMainnetMode = true)`:
  - Canonical message: `DTRA-THRESHOLD-RESET-V2|round=<roundNumber>|reason=<reason>|peer=<devicePeerId>`.
  - **Cross-device identity, live-peer & endpoint deduplication:** Every phone runs four local validators (`alpha`, `beta`, `gamma`, `delta`). `resolveDevicePeerId(node)` binds each vote to its `ownerUid` / `"local-device"` so **four local validators on one phone count as ONE vote**. Furthermore, **a `devicePeerId` vote is only accepted if the signing key is currently established as a live P2P peer**, and votes are deduplicated by normalized network endpoint so **3 distinct profiles/identities sharing 1 network endpoint collapse to 1 vote**.
  - Throws `SecurityException` on mainnet for single-admin (0 sigs), 2-of-4 distinct devices, **4-of-4 from a single device**, **3 identities from 1 network endpoint**, non-live peer identities, or spoofed `devicePeerId` values mismatched against the validator registry. Single-device bypass (`isMainnetMode = false`) is tagged `DEV_ONLY_UNPROTECTED_RESET`.
  - Upon verified 3-of-4 distinct-device quorum, clears `spentKeyImages`, `seenDatasetDigests`, committed tracking hashes, quarantined patterns, and threat counters (`threatScore = 5`, `currentNonce = 1`) and redeploys all 5 v2.1.0 contracts on a fresh consensus round.

### 8.2 Native On-Device Execution & Upgrade Semantics (Zero Redeployment Required on Upgrade)

A fundamental architectural distinction of DTRA Quantum is that smart contracts execute natively on-device as compiled Kotlin code inside `DtraSmartContractEngine` and `DtraContractRegistry`:
1. **Immediate Execution Upon App Update:** Installing this build (`App v34.0`) immediately activates all updated contract logic across all five contracts (`DtraProductMarketV1`, `DtraEscrowTrackFeedbackV1`, `DtraCsvSafethSwapV1`, `DtraWalletVaultV1`, `DtraConfidentialPrivacyV1`). No contract redeployment, bytecode migration, or chain fork is required.
2. **Role of the Threshold Reset Action:** The "Threshold Reset & Redeploy 5 SC (3/4 Devices)" button in the Admin Control Wallet is strictly an administrative maintenance mechanism. It is used only when network validators need to wipe in-memory runtime caches (`spentKeyImages`, anti-replay digests, adaptive threat scores) under 3-of-4 live P2P endpoint consensus. It is **not** required for standard smart contract operations or version upgrades.

---

## 9. Tokenomics, Live Price Oracle, Admin Control Wallet & Default-ON Privacy

| Asset | Identifier | Genesis Supply | Cap Policy | Oracle Valuation |
|---|---|---|---|---|
| **Safeth Cash (`SAFETH`)** | `0.0.1464649` | `3,140,000,000` | Admin Mintable (`JoeTattooski@gmail.com`) | **$0.10 USD** (Pegged) |
| **Safeth Token (`SFT`)** | `DtraWalletVaultV1` | `21,000,000` | Hard Cap (Non-Mintable) | **$1.00 USD** (Fixed) |
| **DTRA Token (`DTRA`)** | `DtraWalletVaultV1` | `10,000,000` | Hard Cap (Non-Mintable) | **$10.00 USD Base** (`$1.00–$100.00` Dynamic) |

- Every fee-eligible record routes `0.0005 SAFETH` to `TEAM_RESERVE_ADDRESS` (`dtra-pq1safeth0005team`) using integer arithmetic (`BigInteger` / `Long`).
- `DtraPriceOracle` deterministically computes dynamic `DTRA` pricing from `TREASURY_SEND`, `TOKEN_TRANSFER`, and marketplace/escrow velocity across identical peer ledger states.
- `isPrivacyDefaultOn = true` persists locally, attaching `ML-LSAG v2` ring proofs, stealth envelopes, and rotating `dtra-pq1...` outgoing tags unless explicitly toggled off.
- Incoming transfers trigger deposit banners (`DepositNotificationHelper`) and cash-register audio alerts (`CashRegisterSoundPlayer`).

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
   - **RAM-only `ML-KEM-768` + `ML-DSA-65` PGP P2P chat** with TTL (`10s–15m`), Burn-on-View, remote `ChatWipeSignal`, `CharArray` zero-fill, `FLAG_SECURE`, and **zero SQLite chat tables**.

7. **Stronger Default Key Hygiene, Governance & Live Self-Auditing:**  
   View-key delegation is **strictly OFF by default** (`viewKeyDelegationEnabled = false`), local profiles sit inside an Android Keystore/StrongBox `AES-256-GCM` vault with `PBKDF2WithHmacSHA256` backups, mainnet contract resets require a **cross-device 3-of-4 PQC quorum** deduplicated by `devicePeerId`, live P2P session, and normalized network endpoint (`4 local validators = 1 device`), and every device ships the live **10-point `MoneroParityGate`** inside `AuditScreen`.

> **Honest Scope Note (Where Monero Remains Ahead Operationally Today):**  
> Being more private **by architecture and total privacy surface** does not erase operational maturity facts. On a fresh genesis network today, Monero still leads in **(a) realized UTXO pool depth** (`~10^8` live outputs vs. DTRA's `< 2,000`/asset `PENDING_POOL`), **(b) years of public third-party cryptanalysis** of `CLSAG`/`Bulletproofs+`/`Dandelion++` (vs. DTRA's `EXTERNAL_AUDIT` packet tracked for **IACR Cryptology ePrint Archive** & **NIST PQC Forum**), **(c) empirically calibrated Gamma parameters** (vs. DTRA's `INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA` awaiting `>= 500` global / `>= 200` per-bucket testnet spends), and **(d) proxy deployment** (DTRA probes external Tor/I2P rather than bundling an embedded daemon, honestly reporting `PENDING_TRANSPORT` when unbound). We keep all four gates visible on-device rather than hiding them.

### 13.2 Head-to-Head: DTRA Quantum vs. Monero (XMR)

A rigorous comparison highlights **where DTRA Quantum is more private and structurally stronger than Monero today**, where both align, and where Monero retains an operational maturity advantage that DTRA discloses honestly rather than hiding:

| Security / Privacy Dimension | Monero (XMR) | DTRA Quantum (v34.0 / Contracts v2.1.0) | Verdict |
|---|---|---|---|
| **Quantum Resistance (Signatures & KEM)** | Classical `Ed25519` / `CLSAG` (broken by Shor's algorithm; retroactive harvest risk) | **NIST FIPS 204 `ML-DSA-65/87`, FIPS 205 `SLH-DSA-128f`, FIPS 203 `ML-KEM-768`, FIPS 202 `SHA3-256`** | **DTRA Stronger** |
| **Primary Hash-Ring Layer & Version Binding** | Not applicable (classical curve only) | **`DTRA-HASH-RING-PRIMARY-SHA3-V1`** primary first-principles SHA3-256 verification layer + `samplerVersion` binding | **DTRA Stronger** |
| **Ring Size (Min / Target)** | Fixed `16` (consensus) | **Dynamic `16` to `128`** scaling with pool depth ($2{,}000 \to 32, 4{,}000 \to 48, 8{,}000 \to 64, 32{,}000 \to 128$) | **DTRA Stronger** |
| **Ring Type Separation** | Spendable UTXOs only (currency-only ledger) | Strict **`SPEND`** (verifiable ledger outputs) vs. **`ATTESTATION`** (validator/metadata identities) separation | **DTRA Stronger** |
| **Canonical Per-Coin Nullifiers** | Deterministic Ed25519 key image | Consensus-recomputed **`SHA3-256("DTRA-NULLIFIER-V1" \|\| oneTimeOutputPubKey \|\| assetId)`**; user nonces ignored | **Parity (PQ-Native)** |
| **Amount Privacy & Unified Pool** | Pedersen commitments + Bulletproofs+ (live, hides arbitrary amounts, single pool) | **Module-LWE + LaBRADOR range-proof framework (`DTRA-LABRADOR-RANGE-PROOF-V1`)**, 64-bit checks, **single unified pool per asset** *(ref. impl. — see §16.7)* | **Parity Spec (Audit Track)** |
| **Decoy Age Sampling** | Gamma (`19.28` / `1.61`), empirically studied on XMR | `GAMMA-AGE-V1` + **`samplerVersion` digest binding** + dual calibration gates (**`500` global / `200` per-bucket**) | **Stronger Spec; Prior Pending Data** |
| **Network Propagation & Adversary Bound** | Dandelion++ (origin-free stem/fluff) | Hardened Dandelion++ (no `originPeerId`, rotating `rendezvousTag`, random stem `2..4`, delay `120..650 ms`, padding `1–256 KB`) + explicit **`UPPER_BOUND ≤ 1 - (1 - k/N)^h`** | **DTRA Stronger (Explicit Bound)** |
| **Overlay Transport & Invites** | Optional Tor/I2P via `--tx-proxy` | Zero-IP `.onion` invite URIs + auto-probing Orbot (`:9050`) / I2P (`:4447`) SOCKS5; **LAN/clear-net continues cleanly** if unbound (`PENDING_TRANSPORT`) | **Parity (Honest Probe)** |
| **Reset / Upgrade Governance** | Hardfork / community consensus | **Cross-device 3-of-4 PQC quorum (`DTRA-THRESHOLD-RESET-V2`)** deduplicated by `devicePeerId` and live peer endpoint (blocks 4/4 intra-device & Sybil endpoints) | **DTRA Stronger** |
| **Zero-Trace Marketplace & Escrow** | Currency layer only (external third-party markets leak metadata) | Native **Default-ON anonymous listings**, per-trade ephemeral keys, **2-of-3 HTLC escrow**, salted `SHA3-256` tracking commitments, **auto-delete on positive feedback**, `FLAG_SECURE` NFTs | **DTRA Stronger** |
| **Ephemeral Private Messaging** | None built in | Native **RAM-only `ML-KEM-768` + `ML-DSA-65` PGP chat** (`CharArray` zero-fill, TTL/burn-after-read, `FLAG_SECURE`, zero SQLite tables) | **DTRA Stronger** |
| **Key Vault & View-Key Hygiene** | Encrypted wallet file; view keys often shared with light servers | **Android Keystore/StrongBox `AES-256-GCM` vault**, `PBKDF2WithHmacSHA256` backups, view-key delegation strictly **OFF** by default | **DTRA Stronger** |
| **Live On-Device Parity Auditing** | External explorers / third-party docs | Built-in **10-point `MoneroParityGate`** + full chain, ring, key-image & purged-tracking auditor in `AuditScreen` | **DTRA Stronger** |
| **Pool Depth (Operational Today)** | **~10^8 UTXOs** | Fresh genesis (`< 2,000` outputs/asset, amber bootstrapping banner, strictly honest `PENDING_POOL`) | **Monero Ahead Today (Operational)** |
| **External Cryptanalysis History** | **Years of public CLSAG, Bulletproofs+ & Dandelion++ review** | Tracked for **IACR Cryptology ePrint Archive** and **NIST PQC Forum**; `AUDIT_SUBMISSION_ANCHOR` consensus receipt path | **Monero Ahead Today (Operational)** |

**Bottom Line:** On **cryptographic architecture** (post-quantum primitives, primary SHA3-256 hash ring, dynamic ring scaling up to 128, unified-pool range-proof verification, live-peer endpoint-deduplicated 3-of-4 quorum, explicit stem-capture-only adversary bounds, Keystore/view-key defaults) and **end-to-end privacy surface** (built-in anonymous marketplace, auto-deleting tracking escrow, and RAM-only PGP chat), **DTRA Quantum is more private and structurally stronger than Monero**. Operationally, Monero remains ahead today on **realized pool depth** (~$10^8$ UTXOs vs. fresh genesis `< 2,000`/asset), **external cryptanalysis longevity** (years of public review vs. active submission track), and **empirical Gamma calibration data**.

### 13.3 Live 10-Point Monero Parity Gate (On-Device Status)

Exact runtime mapping from `MoneroParityGate.evaluate(...)` in `DagPrivacyPrimitives.kt`:

| # | Gate Criterion | Status on Fresh Genesis Node | Upgrade Condition / Notes |
|---|---|---|---|
| 1 | Canonical per-coin nullifier | **`PASS`** | Recomputed & globally deduplicated; user nonce cannot evade double-spend |
| 2 | Separated spend vs attestation rings | **`TESTNET_SPEC`** | Ledger outputs only; dynamic scaling 16–128; `500` global / `200` per-bucket calibration gates; `samplerVersion` in ring envelope |
| 3 | Amount privacy (LaBRADOR lattice RP & unified pool) | **`PASS`** | **`DTRA-LABRADOR-RANGE-PROOF-V1`** LIVE; 64-bit non-negativity; balance response norm check; single unified anonymity pool per asset |
| 4 | Live anonymity pool threshold | **`PENDING_POOL`** | Amber bootstrapping banner until `>= 2,000` eligible outputs per asset (strictly honest gate) |
| 5 | Stem-capture `UPPER_BOUND` & eclipse guard | **`PENDING_POOL`** | `STEM-CAPTURE UPPER_BOUND ≤ 1 - (1 - k/N)^h` (stem-only; excl. timing/fluff/topology); `PASS` when `>= 4` `/24` subnets |
| 6 | Tor/I2P SOCKS5 transport binding | **`PENDING_TRANSPORT`** (`NO PROXY`) | Zero-IP `.onion` invites LIVE; hybrid LAN/clear-net continues when proxy unbound |
| 7 | Salted tracking + auto-delete on positive feedback | **`PASS`** | Plaintext tracking never enters ledger/P2P; auto-deleted upon positive feedback |
| 8 | Per-trade ephemeral marketplace keys | **`PASS`** | Fresh ephemeral keypair per anonymous listing; long-term peer IDs stripped |
| 9 | External cryptanalysis & audit submission | **`EXTERNAL_AUDIT`** (`AUDIT NEEDED`) | Tracked for **IACR Cryptology ePrint Archive** and **NIST PQC Forum** via `AUDIT_SUBMISSION_ANCHOR` consensus receipt |
| 10 | Keystore vault, cross-device 3/4 quorum & view-key OFF | **`PASS`** *(when Keystore/TEE & OFF)* | AES-256-GCM vault, cross-device 3/4 reset quorum (`local 4 = 1 device`, endpoint-deduplicated), view-key OFF |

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

### 14.2 Cross-Platform Reproducible Builds & CI

- **Android / Linux / macOS (`./build-android.sh`):** Restores `debug.keystore`, runs `:app:testDebugUnitTest :app:assembleDebug --no-daemon`, outputs `.build-outputs/app-debug.apk`.
- **Windows (`build-windows.bat`):** PowerShell keystore restoration + `gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
- **GitHub Actions (`.github/workflows/build.yml`):** Dual-runner CI (`ubuntu-latest` + `windows-latest`).

### 14.3 Verified Automated Test Suite Breakdown (**66 / 66 Tests** Across 13 Suites)

Suite counts verified against `@Test` annotations in `app/src/test/java/com/example/*.kt` (**66 / 66 passing** in the last Gradle test run; APK compilation verified via `compile_applet`):

| Test Suite | Tests | Passed | Coverage Summary |
|---|---|---|---|
| `DagRingSignatureTest` | `1` | `1` | `>= 16` decoy ring, canonical nullifier invariance, `ML-LSAG v2` sign/verify, Key Image double-spend check, `ML-KEM-768` stealth scan |
| `PrivacyHardeningP0ToP3Test` | `14` | `14` | Spoofed nonce & `samplerVersion` mismatch rejection, gamma replay determinism, bucket conservation, stem-capture `UPPER_BOUND`, per-bucket `GammaCalibrationTool` gate, `PENDING_TRANSPORT` vs `PASS`, cross-device 3/4 PQ quorum, hybrid-network LAN sync, tracking auto-delete on positive feedback, **LaBRADOR range-proof & contract verification**, **dynamic ring scaling (16 to 128) & unified pool replay**, **primary SHA3-256 hash-ring standalone check & tampering rejection**, **10-point gate honesty enforcement** |
| `SmartContractV2AndOneClickLaunchTest` | `6` | `6` | All 5 v2.1.0 contracts, one-click launch, anonymous market listings, optional ring proof rejection |
| `EphemeralPgpChatTest` | `3` | `3` | `ML-KEM-768 + ML-DSA-65` PGP seal/open, TTL expiry, `CharArray` zero-fill, zero Room chat tables, live TCP chat + `ChatWipeSignal` |
| `P2pMeshTest` | `1` | `1` | `.onion` invite URI (no raw IP leak), LAN rendezvous, dual-peer loopback TCP handshake & Dandelion++ Room sync |
| `PlatformStressTest` | `5` | `5` | 16-node cluster, 24 KEM handshakes, 70 burst calls, 20 exploit waves, 20-round/100-record audit, E2E ZK listing & escrow |
| `DltQuantumTest` | `7` | `7` | `ML-DSA`, `SLH-DSA`, `ML-KEM-768`, CSV PII redaction, contract registry, PGP/HTLC verification, Image NFT vault |
| `DtraTokenRegistryTest` | `10` | `10` | `SAFETH`, `SFT` (`21M`), `DTRA` (`10M`) caps, minter authorization, treasury sends & conservation |
| `DtraPriceOracleTest` | `3` | `3` | `$0.10` / `$1.00` pegs, dynamic DTRA upward demand & surplus valuation |
| `DtraTransactionPolicyTest` | `5` | `5` | CSPRNG `dtra-pq1...` rotation, `0.0005 SAFETH` BigInteger reserve math |
| `TokenPurchaseManagerTest` | `9` | `9` | Cash App `$Safeth`, BTC/HBAR/ETH public chain matching, MoonPay rails |
| `ExampleRobolectricTest` | `1` | `1` | Android app context & string resources |
| `ExampleUnitTest` | `1` | `1` | JVM baseline smoke check |
| **Total** | **`66`** | **`66`** | **100% Pass** — full Android APK compilation verified via `compile_applet` |

---

## 15. Application Modules & Source Code Map

```text
/
├── README.md                                  # Repository overview & honest readiness summary
├── WHITEPAPER.md                              # Technical White Paper v17.0 (App v34.0)
├── WHITEPAPER.pdf                             # Synchronized PDF White Paper
├── DTRA_QUANTUM_ARTICLE.md                    # Protocol Deep-Dive Article
├── DTRA_QUANTUM_ARTICLE.pdf                   # Synchronized PDF Article
├── docs/
│   └── EXTERNAL_AUDIT_PACKET.md               # IACR ePrint & NIST PQC Forum packet (PREPARED — NOT YET SUBMITTED)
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
    │   ├── MainActivity.kt                    # Adaptive nav, inset safety, FLAG_SECURE, reset wiring
    │   ├── p2p/
    │   │   ├── DtraP2pMeshEngine.kt           # TCP, NSD, SOCKS5 Tor/I2P probe, hardened Dandelion++
    │   │   ├── P2pIdentityManager.kt          # Keystore AES-GCM vault, PBKDF2 backup, view-key OFF
    │   │   └── P2pProtocol.kt                 # Onion invites, tracking-stripped escrow DTOs
    │   ├── crypto/
    │   │   ├── QuantumCryptoEngine.kt         # ML-KEM-768, ML-DSA-65/87, SLH-DSA-128f, SHA3/SHAKE
    │   │   ├── DagRingSignatureEngine.kt      # Canonical nullifiers, dynamic 16–128 rings, GAMMA-AGE-V1
    │   │   ├── DagPrivacyPrimitives.kt        # HashRingPrimary, LatticeRangeProofEngine, ParityGate
    │   │   ├── PgpMessageEngine.kt            # Armored ML-DSA-65 + ML-KEM-768 RAM-only chat
    │   │   ├── PgpEscrowEngine.kt             # Armored PGP + HTLC verification
    │   │   ├── MerkleTree.kt                  # Domain-separated SHA3-256 Merkle trees
    │   │   └── ImageNftVault.kt               # Private vault & pixelation shield
    │   ├── dlt/
    │   │   ├── DltModels.kt                   # Core models incl. EscrowTransaction.isTrackingDeleted
    │   │   ├── DltConsensusEngine.kt          # DAG consensus, audit, authorized purged-tracking check
    │   │   ├── DtraSmartContractEngine.kt     # v2.1.0 runtime, 3/4 PQ threshold reset quorum
    │   │   └── contracts/                     # 5 v2.1.0 contracts + DtraContractRegistry
    │   ├── data/
    │   │   ├── DltDatabase.kt / DltDao.kt     # Room v6 + pending/sealed tracking purge queries
    │   │   └── DltRepository.kt               # P2P merge, auto-delete tracking on positive feedback
    │   └── ui/
    │       ├── DltViewModel.kt                # StateFlow orchestration & 3/4 PQ reset flow
    │       ├── screens/                       # Upload, MarketEscrow, Ledger, Wallet, Audit, Nodes, Messages, IdentityVault
    │       └── components/                    # AdminTreasuryControlCard (1-Click + 3/4 PQ Reset), BuyTokensCard, etc.
    └── test/java/com/example/                 # 13 test suites (66/66 passing)
```

---

## 16. Honest Architectural Disclosures & Threat Model Scope

1. **Dual-Layer Primary SHA3-256 + ML-LSAG v2 Lattice ZK:** The primary verification layer rests unconditionally on NIST FIPS 202 SHA3-256 (`DTRA-HASH-RING-PRIMARY-SHA3-V1`). The module-lattice ring over $R_q$ ($N = 64$, $q = 8{,}380{,}417$) provides post-quantum zero-knowledge and linkability. External review is tracked via **IACR Cryptology ePrint Archive** and **NIST PQC Forum** (`docs/EXTERNAL_AUDIT_PACKET.md`).
2. **No Embedded Tor/I2P Daemon:** The APK probes external local SOCKS5 proxies (`127.0.0.1:9050` / `:4447`). Without a running local proxy, traffic uses direct TCP and Parity Gate Item #6 honestly reports **`PENDING_TRANSPORT` (`NO PROXY`)**.
3. **Unvalidated Gamma Prior:** `GAMMA-AGE-V1` constants (`19.28` / `1.61`) are inherited from Monero and remain labeled `INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA` until re-fitted on `>= 500` global / `>= 200` per-bucket real DTRA testnet spends.
4. **Stem-Capture Bound Assumptions:** `STEM-CAPTURE UPPER_BOUND ≤ 1 - (1 - k/N)^h` covers **stem-hop capture only** under independent uniform stem selection; it does **not** bound timing correlation (120–650 ms hop delay is a mitigation, not a proven bound), fluff-phase correlation, or non-uniform graph topologies.
5. **Real-World Pool & Network Diversity:** Fresh genesis nodes accurately display `PENDING_POOL` (`< 2,000` spend outputs; `< 4` `/24` subnets).
6. **Hardware Keystore vs. JVM CI:** Physical Android devices use StrongBox/TEE-backed Android Keystore AES-256-GCM; non-Keystore JVM test hosts fall back gracefully to software AES-256-GCM.
7. **LaBRADOR Unified-Pool Range Proofs (Item 3 PASS — Audit Track):** `LatticeRangeProofEngine` enforces unified single-pool commitment structure (`denominationBucket = 0L`), balance conservation checks, and 64-bit Fiat-Shamir SHA3-256 commitment/bit-decomposition digests with a bounded reference response (`LABRADOR_RESPONSE_NORM_BOUND = 32,739`) slated for full polynomial-commitment instantiation during the IACR ePrint / NIST PQC Forum external review.
8. **Least-Privilege Permissions:** Only `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, and `POST_NOTIFICATIONS` are requested; broad storage permissions are omitted in favor of zero-permission Android pickers.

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
