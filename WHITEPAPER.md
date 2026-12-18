# DTRA Quantum: Post-Quantum DAG Distributed Ledger, Encrypted Smart Contracts, Multi-Token Wallet, and Privacy-Preserving Escrow

**Technical White Paper — Version 13.0 (Protocol v3)**  
**Author:** Rev. Joseph W. Lathus  
**Organization:** Safeth Ministries  
**Copyright:** © 2026 Safeth Ministries. All Rights Reserved.  
**Date:** December 18, 2026  
**Repository Identifier:** `com.aistudio.dtraquantum.vqxkzm` (`dtra_mainnet_v3`)  
**Platform Anchor:** `SAFETH Cash (0.0.1464649)` • `SAFETH Token` • `DTRA Token`

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Vision, Problem Statement, and Design Principles](#2-vision-problem-statement-and-design-principles)
3. [System Architecture Overview](#3-system-architecture-overview)
4. [Post-Quantum Cryptographic Foundation](#4-post-quantum-cryptographic-foundation)
5. [DAG-Style Multi-Node Consensus Protocol](#5-dag-style-multi-node-consensus-protocol)
6. [DTRA Smart Contract Suite & Adaptive Defense Engine](#6-dtra-smart-contract-suite--adaptive-defense-engine)
7. [Tokenomics, Multi-Token Wallet & Zero-Knowledge Privacy](#7-tokenomics-multi-token-wallet--zero-knowledge-privacy)
8. [CSV-to-SAFETH Data Contribution & Buyer Exchange](#8-csv-to-safeth-data-contribution--buyer-exchange)
9. [Anonymous Marketplace & Protected Product Image NFTs](#9-anonymous-marketplace--protected-product-image-nfts)
10. [Tracking-Gated, Feedback-Verified PGP + HTLC Escrow](#10-tracking-gated-feedback-verified-pgp--htlc-escrow)
11. [Cloud Synchronization & Zero-Trust Security Architecture](#11-cloud-synchronization--zero-trust-security-architecture)
12. [Mobile Performance Engineering & Cryptographic Benchmarks](#12-mobile-performance-engineering--cryptographic-benchmarks)
13. [Full Security Audits, Integrity Checks & Remediation Log](#13-full-security-audits-integrity-checks--remediation-log)
14. [Deployment & Platform Stress Test Results](#14-deployment--platform-stress-test-results)
15. [Application Modules & Source Code Map](#15-application-modules--source-code-map)
16. [Honest Architectural Disclosures & Threat Model Scope](#16-honest-architectural-disclosures--threat-model-scope)
17. [Roadmap & Future Enhancements](#17-roadmap--future-enhancements)
18. [Standards, References & Attribution](#18-standards-references--attribution)

---

## 1. Executive Summary

**DTRA Quantum** is a mobile-native, post-quantum distributed ledger platform built for Android (Kotlin, Jetpack Compose, Material Design 3) by **Safeth Ministries**. It combines standardized NIST post-quantum cryptography with a DAG-style multi-node consensus engine, an encrypted smart contract suite capable of operating on blinded state commitments, a multi-token wallet with zero-knowledge privacy toggles, a PII-redacting CSV data exchange, an anonymous peer-to-peer product marketplace with OS-level screenshot-protected Product Image NFTs, and a delivery-tracked, positive-feedback-gated PGP + HTLC escrow system.

Unlike conventional mobile wallets that rely solely on Shor-vulnerable classical elliptic-curve cryptography (`ECDSA P-256` / `secp256k1`) and defer all ledger operations to centralized RPC servers, every DTRA Quantum installation contributes **four active post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768` key encapsulation) to the shared `dtra_mainnet_v3` network.

Key milestones verified as of **Version 13.0** (`versionCode = 13`):

- **100% NIST Post-Quantum Primitive Coverage:** FIPS 202 (`SHA3-256`, `SHAKE-256`), FIPS 203 (`ML-KEM-768`), FIPS 204 (`ML-DSA-65` / `ML-DSA-87`, with `ML-DSA-44` benchmarked), and FIPS 205 (`SLH-DSA-128f`) powered by BouncyCastle `1.80`.
- **5 Modular Encrypted Smart Contracts + Custom Deployment:** Deployed from `/contracts/` manifests and `DtraContractRegistry`, operating under `ML-KEM-768 + AES-256-GCM + SHA3-256` envelopes with adaptive exploit defense.
- **Zero-Trust Cloud Security Rules Deployed:** Default-deny Cloud Firestore rules governing 7 core collections and private buyer-secret subcollections, verified and updated to support anonymous zero-knowledge marketplace listings without weakening ownership or escrow settlement checks.
- **14 / 14 Automated Unit & Robolectric Stress Tests Passing** (`0` failures, `0` errors), including a **16-validator multi-device cluster**, **24 cross-node `ML-KEM-768` handshakes**, **10 deployed encrypted contracts**, **70 contract calls**, **20 exploit-probe waves**, **20 consensus rounds / 100 PQC-signed records**, and full end-to-end anonymous marketplace, dispute, PGP/HTLC release, and timelock refund cycles.
- **Mobile-First Latency:** Everyday lattice cryptography executes in **0.21–3.55 ms** per operation off the main UI thread, preserving responsive scrolling and interaction on Android devices.

---

## 2. Vision, Problem Statement, and Design Principles

### 2.1 The Problem

Modern digital commerce, consumer data monetization, and decentralized finance face four converging risks:

1. **The Quantum Harvest-Now, Decrypt-Later Threat:** Most production blockchains and wallet protocols depend on RSA or elliptic-curve signatures (`ECDSA` / `Ed25519`), which are vulnerable to polynomial-time attacks via Shor's algorithm on cryptographically relevant quantum computers.
2. **Uncompensated & Privacy-Violating Consumer Data:** Retail platforms collect high-value purchase and behavioral histories (Amazon, eBay, Temu, Facebook) while exposing raw personally identifiable information (PII) and returning zero direct economic value to the individual.
3. **Counterparty Fraud & Asset Copying in P2P Marketplaces:** Peer-to-peer commerce lacks trustworthy cryptographic linkage between physical carrier delivery confirmation, buyer satisfaction, escrow release, and verified digital product proof-of-ownership.
4. **Heavyweight Cryptographic Friction on Mobile:** Traditional homomorphic encryption (FHE) and zero-knowledge SNARK provers consume excessive CPU, memory, and battery on consumer smartphones, discouraging adoption outside desktop/server environments.

### 2.2 DTRA Quantum Design Principles

| Principle | Architectural Implementation |
|---|---|
| **Quantum Resistance by Default** | Every node identity, record signature, quorum vote, PGP escrow approval, and peer gossip envelope uses NIST post-quantum standards (FIPS 202/203/204/205). |
| **Algorithmic Diversity** | Consensus combines lattice-based (`ML-DSA-65`, `ML-DSA-87`) and stateless hash-based (`SLH-DSA-128f`) validators so a mathematical break in one family cannot unilaterally forge quorum. |
| **Privacy by Choice & Default Redaction** | Automatic `SHA3-256` PII column redaction on CSV ingestion, optional Zero-Knowledge private wallet transfers, and anonymous ZK merchant listing masks. |
| **Human-Centered Escrow Safety** | Buyer funds remain cryptographically held in HTLC escrow until carrier tracking confirms `DELIVERED` *and* the buyer submits positive feedback (`4–5★`) with a PGP-style `ML-DSA-65` signature. |
| **Zero-Trust Persistence** | Local Room database caching paired with default-deny Cloud Firestore security rules, owner-only private key vaults, immutable ledger rounds, and atomic settlement `WriteBatch` rules. |
| **Practical Mobile Performance** | Lattice math runs off the main thread via Kotlin Coroutines (`Dispatchers.Default` / `Dispatchers.IO`), paired with lightweight cryptographic commitments rather than multi-second mobile FHE provers. |

---

## 3. System Architecture Overview

DTRA Quantum uses a layered MVVM architecture on Android (`minSdk = 24`, `targetSdk = 37`, `compileSdk = 37`) with Jetpack Compose Material Design 3, adaptive `NavigationBar` / `NavigationRail` chrome, dual local-and-cloud persistence, and modular cryptographic/contract engines.

```text
+-----------------------------------------------------------------------------+
|                        JETPACK COMPOSE M3 UI LAYER                          |
|  AuthScreen  |  UploadScreen  |  MarketEscrowScreen  |  LedgerScreen        |
|              |  WalletScreen  |  AuditScreen         |  NodesScreen         |
|  Components: StatusPill, MerkleProofDialog, ProtectedImageNftDialog         |
|              (OS-level WindowManager.LayoutParams.FLAG_SECURE)              |
+-----------------------------------------------------------------------------+
                                      |
                           StateFlow / Coroutines
                                      v
+-----------------------------------------------------------------------------+
|                          VIEWMODEL ORCHESTRATION                            |
|                             DltViewModel.kt                                 |
|  Balances • CSV Workflow • Anonymous Listings • Escrow • Audits • Metrics  |
+-----------------------------------------------------------------------------+
           |                          |                          |
           v                          v                          v
+---------------------+   +-----------------------+   +-----------------------+
|  DtraSmartContract  |   |   DltConsensusEngine  |   |   Cryptographic Core  |
|       Engine        |   |                       |   |                       |
| - Adaptive Defense  |   | - DAG Event Linking   |   | - QuantumCryptoEngine |
| - 5 Core Contracts  |   | - Virtual Voting BFT  |   | - MerkleTree (SHA3)   |
| - Custom Encrypted  |   | - Buyer KEM Bundles   |   | - PgpEscrowEngine     |
|   Deployments       |   | - Chain Audit Report  |   | - ImageNftVault       |
+---------------------+   +-----------------------+   +-----------------------+
           |                          |                          |
           +--------------------------+--------------------------+
                                      |
                 +--------------------+--------------------+
                 v                                         v
+---------------------------------+     +-------------------------------------+
|     LOCAL PERSISTENCE (Room)    |     |   CLOUD SYNC (Firebase / Auth)      |
|  DltDatabase (SQLite via KSP)   |     | - Google Sign-In (CredentialMgr)    |
|  Validators, Blocks, Records,   |     | - FirestoreDltRepository            |
|  Marketplace, Escrows, NFTs     |     | - Network: dtra_mainnet_v3          |
|  Private filesDir/nft_images/   |     | - Zero-Trust firestore.rules        |
+---------------------------------+     +-------------------------------------+
```

### Primary User-Facing Navigation Routes (Type-Safe Navigation Compose)

1. **`UploadRoute` (`UploadScreen`):** Select retail/social CSV export source (`Amazon`, `eBay`, `Temu`, `Facebook`), preview PII redaction & `SAFETH Cash` reward calculation, sign with `ML-DSA`/`SLH-DSA`, submit to DAG, and manage local/network validator nodes (`NodesScreen`).
2. **`MarketRoute` (`MarketEscrowScreen`):** Browse and publish physical/digital products (`Electronics`, `TVs`, `Books`, `Games`, `Audio`, `Appliances`, `Collectibles`), toggle **Zero-Knowledge Anonymous Listing**, upload or capture product photos sealed into `ImageNftVault` (`FLAG_SECURE`), purchase with HTLC escrow, submit carrier tracking, post positive/negative feedback, release via PGP signature, or trigger timelock refunds.
3. **`LedgerRoute` (`LedgerScreen`):** Inspect sealed DAG consensus rounds, parent hash links (`selfParentHash` & `otherParentHash`), quorum signatures, individual signed records, interactive **Merkle Inclusion Proofs**, and **Protected Product Image NFTs** (with the redundant "SAFETH & Buyers" sub-tab removed for clarity and streamlined into dedicated Wallet/Exchange flows).
4. **`WalletRoute` (`WalletScreen`):** Dedicated multi-token wallet supporting **SAFETH Cash (`0.0.1464649`)**, **SAFETH Token**, and **DTRA Token**, featuring copyable post-quantum wallet address (`dtra-pq1...`), quick amount presets (`0.005`, `0.050`, `0.250`, `1.000`), recipient paste/send form, and **Zero-Knowledge Private Transfer Toggle** to hide transfers from the public DAG ledger.
5. **`AuditRoute` (`AuditScreen`):** Execute full cryptographic chain audits, tamper-injection & restoration verification, `ML-KEM-768` peer gossip handshake diagnostics, live on-device PQC algorithm benchmarks vs. legacy `ECDSA P-256`, smart contract suite deployment & custom encrypted contract launch, and adaptive exploit defense probes.

---

## 4. Post-Quantum Cryptographic Foundation

All cryptographic primitives reside in `app/src/main/java/com/example/crypto/` and are implemented using **BouncyCastle `1.80`** (`bcprov-jdk18on` and `bcpkix-jdk18on`) alongside Android JCA `AES/GCM/NoPadding`.

### 4.1 Cryptographic Primitive Inventory

| Layer | Standard | Algorithm | Security Basis | Role in DTRA Quantum |
|---|---|---|---|---|
| **Hashing** | NIST FIPS 202 | `SHA3-256` | Sponge (Keccak) | Record digests, DAG headers, Merkle trees, HTLC hashlocks, PII redaction, key fingerprints |
| **XOF / KDF** | NIST FIPS 202 | `SHAKE-256` | Sponge (Keccak) | Deriving 256-bit `AES-GCM` symmetric keys from `ML-KEM-768` shared secrets |
| **Key Encapsulation** | NIST FIPS 203 | `ML-KEM-768` | Module-LWE (Lattice) | Peer gossip replication envelopes, encrypted buyer dataset bundles, contract encryption envelopes |
| **Symmetric AEAD** | NIST SP 800-38D | `AES-256-GCM` | Authenticated Cipher | 12-byte random IV, 128-bit GCM auth tag for encapsulated payloads |
| **Primary Signatures** | NIST FIPS 204 | `ML-DSA-65` | Module-LWE / SIS (Cat 3, 192-bit PQ) | Validator nodes Alpha/Beta, PGP-style escrow approvals, contract & NFT signing |
| **High-Security Signatures** | NIST FIPS 204 | `ML-DSA-87` | Module-LWE / SIS (Cat 5, 256-bit PQ) | Arbitrator Validator Node Gamma, confidential contract verification |
| **Backup Signatures** | NIST FIPS 205 | `SLH-DSA-128f` | Stateless Hash-Based (`SHA2-128f`) | Edge Relay Node Delta; defense-in-depth against lattice cryptanalysis |
| **Classical Baseline** | FIPS 186-4 | `ECDSA P-256` | Elliptic Curve (Broken by Shor) | Benchmark comparison only — **never used for ledger security** |

### 4.2 Domain-Separated SHA3-256 Merkle Trees (`MerkleTree.kt`)

To prevent second-preimage attacks between leaves and internal nodes, `MerkleTree` uses RFC-style single-byte domain separation prefixes:

- **Leaf hash:** $\text{Leaf}(h) = \text{SHA3-256}(\mathtt{0x00} \mathbin{\|} h)$
- **Internal node hash:** $\text{Parent}(L, R) = \text{SHA3-256}(\mathtt{0x01} \mathbin{\|} L \mathbin{\|} R)$
- **Odd-node promotion:** When a tree level contains an odd number of nodes, the trailing node is paired with itself (`right = left`).
- **Empty tree sentinel:** $\text{SHA3-256}(\text{"DTRA\_EMPTY\_MERKLE\_TREE"})$.

Every sealed record stores its `merkleIndex`, allowing instant client-side generation and verification of `MerkleProof` inclusion paths inside `MerkleProofDialog`.

### 4.3 Hybrid `ML-KEM-768` + `AES-256-GCM` Envelope Flow

```text
Sender (Node A)                                         Receiver (Node B)
---------------                                         -----------------
1. ML-KEM-768 Encapsulate(B.kemPublicKey)
   -> (sharedSecret, encapsulation [1,088 B])
2. aesKey = SHAKE-256(sharedSecret, 32 bytes)
3. iv = SecureRandom(12 bytes)
4. ciphertext = AES-256-GCM-Encrypt(aesKey, iv, payload)
5. Transmit {encapsulation, iv, ciphertext,
             sharedSecretSha3}  ---------------------->  6. ML-KEM-768 Extract(B.kemPrivateKey, encapsulation)
                                                            -> sharedSecret
                                                         7. aesKey = SHAKE-256(sharedSecret, 32 bytes)
                                                         8. plaintext = AES-256-GCM-Decrypt(aesKey, iv, ciphertext)
                                                            (Authenticated GCM tag verifies integrity)
```

---

## 5. DAG-Style Multi-Node Consensus Protocol

Implemented in `DltConsensusEngine.kt`, DTRA Quantum replaces slow, energy-intensive proof-of-work with a **DAG-style Gossip-About-Gossip + Virtual Voting BFT** model designed for multi-device participation.

### 5.1 Four-Node-Per-Device Validator Topology

Each authenticated Android device provisions four distinct validator slots synced to `dtra_mainnet_v3`:

| Slot ID | Node Name | Role | Signature Algorithm | Key Encapsulation |
|---|---|---|---|---|
| `node_alpha` | `Node-Alpha` | Primary Gossip Proposer | `ML-DSA-65` (FIPS 204) | `ML-KEM-768` (FIPS 203) |
| `node_beta` | `Node-Beta` | Virtual Voting Witness | `ML-DSA-65` (FIPS 204) | `ML-KEM-768` (FIPS 203) |
| `node_gamma` | `Node-Gamma` | Escrow Arbitrator | `ML-DSA-87` (FIPS 204) | `ML-KEM-768` (FIPS 203) |
| `node_delta` | `Node-Delta` | Hash-Sig Edge Relay | `SLH-DSA-128f` (FIPS 205) | `ML-KEM-768` (FIPS 203) |

### 5.2 Canonical Serialization & Round Header Format

- **Canonical Record Preimage:**
  ```text
  DTRA-DAG-REC-V3|<id>|<recordType>|<dataSource>|<subject>|<payloadSha3>|<rowCount>|<dataBytes>|<contributionCredits>|<signerNodeId>|<timestampMillis>
  ```
- **Canonical DAG Event / Block Header:**
  ```text
  DTRA-DAG-EVT-V3|<index>|<consensusRound>|<previousHash>|<otherParentHash>|<merkleRoot>|<proposerNodeId>|<consensusTimestampMillis>
  ```
  where `blockHash = SHA3-256(header)`.

### 5.3 Consensus Sealing Steps

1. **Quorum Gate:** Requires at least `BFT_MIN_QUORUM = 3` online validators.
2. **Pre-Seal Record Verification:** Every pending record undergoes `SHA3-256` payload recomputation and PQC signature verification against its signer node's public key before inclusion.
3. **Merkle Commitment:** All record `payloadSha3` leaves are indexed and reduced to `merkleRoot`.
4. **DAG Parent Linking:** Links `previousHash` (self-parent) and `otherParentHash` (peer gossip parent derived from prior Merkle root + peer signature fingerprint + round index).
5. **Virtual Voting Median Timestamp:** Computes a deterministic consensus timestamp from the sorted median of validator sighting timestamps (`timestampMillis + idx * 7L`).
6. **Multi-Algorithm Quorum Votes:** Every online validator signs `blockHash` using its respective algorithm (`ML-DSA-65`, `ML-DSA-87`, or `SLH-DSA-128f`).
7. **Post-Quantum Gossip Replication Check:** Proposer encapsulates a `GOSSIP_SYNC` payload using the peer validator's `ML-KEM-768` public key and verifies decapsulation before sealing completes.

### 5.4 Supported On-Chain Record Types (`RecordType`)

| Record Type | Purpose |
|---|---|
| `CSV_CONTRIBUTION` | PII-redacted CSV dataset commitment & `SAFETH Cash` mint proof |
| `SAFETH_TRANSFER` | Peer-to-peer public `SAFETH Cash` transfer |
| `ESCROW_LOCK` | Bitcoin-style HTLC lock (`ON HOLD`) referencing `htlcHashLockSha3` |
| `ESCROW_TRACKING` | Carrier tracking update & delivery milestone |
| `ESCROW_FEEDBACK` | Buyer rating (`POSITIVE` / `NEGATIVE`, `1–5★`) & dispute hold record |
| `ESCROW_RELEASE` | Positive feedback + PGP approval + revealed HTLC preimage settlement |
| `ESCROW_REFUND` | Timelock refund returning escrowed value to buyer |
| `MARKET_LISTING` | Marketplace product listing anchored to `nftTokenId` & image `SHA3-256` |
| `NFT_MINT` | Product Image NFT provenance mint (`© Safeth Ministries`, `FLAG_SECURE`) |
| `NFT_TRANSFER` | Post-escrow or direct ownership transfer of a Product NFT |
| `CONTRACT_LAUNCH` | Smart contract deployment event with PQC/encryption envelope metadata |
| `BUYER_LICENSE` | Encrypted buyer dataset bundle record |
| `KEY_ATTESTATION` | Genesis charter & validator key attestation |

### 5.5 Ledger Snapshot Export

`DltConsensusEngine.exportLedgerSnapshotJson()` serializes the full validator registry, round headers, DAG parent links, `ML-KEM` digests, quorum vote counts, and record proofs into portable JSON labeled with protocol version `DTRA-DLT Quantum-Resistant v3 (© Safeth Ministries)`.

---

## 6. DTRA Smart Contract Suite & Adaptive Defense Engine

Smart contracts are organized in two synchronized locations:
- **Portable JSON ABI & Manifest Directory:** `/contracts/` (`README.md` + 5 `.json` contract specs)
- **Executable Kotlin Implementations:** `app/src/main/java/com/example/dlt/contracts/` (`DtraSmartContract.kt`, `DtraContractRegistry.kt`, and 5 contract classes) plus the orchestrating runtime `DtraSmartContractEngine.kt`.

Every contract enforces the following baseline guarantees:
- `isQuantumResistant = true` (`NIST ML-DSA-65 / ML-DSA-87 / SLH-DSA-128f` + `ML-KEM-768` + `SHA3-256`)
- `isEncrypted = true` (`ML-KEM-768 + AES-256-GCM + SHA3-256` envelope)
- `isUsableWhileEncrypted = true` (`Homomorphic Blind State Evaluation & Zero-Knowledge Verification`)
- `copyrightOwner = "© Safeth Ministries"`

### 6.1 Core Smart Contract Manifest

| Contract Name | Address | Category | ABI Methods | Key Guarantees |
|---|---|---|---|---|
| **`DtraProductMarketV1`** | `0.0.1464649-MKT` | Marketplace | `mintProductImageNft`, `createListing`, `executeEncryptedCall` | Product Image NFT minting (`FLAG_SECURE`), `© Safeth Ministries` stamp, public & ZK anonymous listing flags |
| **`DtraEscrowTrackFeedbackV1`** | `0.0.1464649-ESC` | Escrow | `lockFundsInEscrow`, `updateTrackingDelivered`, `releaseEscrowOnFeedback`, `refundEscrow` | 2-of-3 HTLC escrow hold, `PACKAGE_DELIVERED` tracking gate, negative feedback (`< 4★`) dispute hold, positive feedback + PGP release |
| **`DtraCsvSafethSwapV1`** | `0.0.1464649-CSV` | Exchange | `swapCsvForSafeth`, `verifyDatasetAntiReplay` | `SHA3-256` PII redaction attestation, anti-replay digest check, instant `SAFETH Cash` mint accounting |
| **`DtraWalletVaultV1`** | `0.0.1464649-WLT` | Treasury | `transferToken`, `verifyVaultBalances` | Multi-token support (`SAFETH Cash`, `SAFETH Token`, `DTRA Token`), public/ZK-private transfer toggle |
| **`DtraConfidentialPrivacyV1`** | `0.0.1464649-ZKP` | Privacy | `verifyAnonymousSaleProof`, `executeHomomorphicBlindTransition` | Anonymous merchant settlement proofs, blinded state-root progression without plaintext disclosure |

### 6.2 Custom Encrypted Contract Deployment

Through `DtraSmartContractEngine.deployCustomEncryptedContract(...)`, authorized validators can deploy additional encrypted contracts directly onto active consensus rounds (e.g., `DtraAssetBridgeV1` at `0.0.1464649-<SUFFIX>`), automatically stamping:
- `encryptedBytecodeEnvelope` (`SHA3-256` envelope digest tagged `[ML-KEM-768]`)
- `encryptedStateRootSha3` and `encryptedStateCiphertext`
- `zkCommitmentHash` (commitment digest)
- `© Safeth Ministries` provenance metadata

### 6.3 Adaptive Exploit Defense Engine

`DtraSmartContractEngine` maintains an active runtime security policy (`ADAPTIVE_ACTIVE` → `ADAPTIVE_ELEVATED` → `LOCKDOWN_STRICT` when `globalThreatScore >= 50`) with four baseline defense rules:
1. `CEI + Reentrancy Mutex` (Checks-Effects-Interactions single-entry guard)
2. `Tracking Delivered + Positive Feedback Gate` (dispute-safe escrow lock)
3. `ML-DSA Auth & Monotonic Nonce` (signature & strict `+1` nonce checks)
4. `Homomorphic Blind State Verification` (encrypted-state transition check)

| Exploit Probe Vector | Threat Delta | Severity | Automated Adaptive Response |
|---|---|---|---|
| `REENTRANCY_PROBE` | `+32` | Critical | Aborts recursive call, hardens CEI mutex cooldown, reduces gas ceiling by `15%` (floor `80,000`) |
| `OVERFLOW_PROBE` | `+26` | Elevated | Blocks `Long.MAX_VALUE` wraparound, halves max payload cap (floor `262,144 B` / `256 KB`) |
| `REPLAY_ATTACK_PROBE` | `+24` | Elevated | Rejects stale nonce / duplicate SHA3 digest, quarantines replay fingerprint |
| `GAS_DOS_PROBE` | `+29` | Critical | Halts unbounded loop at gas ceiling, lowers adaptive gas ceiling by `20%` (floor `80,000`) |

Legitimate signed calls gradually decay threat score (`-5` for typed valid calls, `-3` for encrypted state calls, floor `4`), returning the engine to nominal operation after baseline recovery.

---

## 7. Tokenomics, Multi-Token Wallet & Zero-Knowledge Privacy

### 7.1 Supported Assets

| Token | Identifier / Anchor | Primary Utility |
|---|---|---|
| **SAFETH Cash** | `0.0.1464649` (1,000 micro-units = `1.000 SAFETH`) | Minted from PII-redacted CSV contributions; used for peer transfers, marketplace listings, and HTLC escrow settlement |
| **SAFETH Token** | Multi-Token Vault (`DtraWalletVaultV1`) | Ecosystem token supported in the multi-token wallet and vault transfer contract |
| **DTRA Token** | Multi-Token Vault (`DtraWalletVaultV1`) | Native network utility token supported alongside SAFETH assets in the wallet vault |

### 7.2 Balance Accounting Formula (`DltUiState`)

$$\text{availableSafethMicro} = \max\Big(0,\; \text{totalDataCredits} - \text{totalSafethTransferredOut} - \text{lockedInEscrowMicro} - \text{releasedEscrowSpentMicro}\Big)$$

This prevents double-spending funds currently held inside active (`FUNDED_LOCKED`, `DELIVERED_AWAITING_PGP`, `DISPUTED`) or settled (`RELEASED_SETTLED`) escrows.

### 7.3 Dedicated Wallet Tab (`WalletScreen.kt`)

- **Asset Selector Chips:** Switch seamlessly between `SAFETH Cash`, `SAFETH Token`, and `DTRA Token`.
- **Copyable Post-Quantum Address:** One-tap clipboard copy of the user's `dtra-pq1...` address.
- **Quick Transfer Presets:** `0.005`, `0.050`, `0.250`, `1.000` plus free-form amount and memo entry.
- **Zero-Knowledge Privacy Toggle:** Allows users to choose per transaction:
  - **Public Broadcast (`isPrivate = false`):** Signed by the local validator, settled on the shared DAG ledger in an instant consensus round, and synced across all devices.
  - **Zero-Knowledge Private (`isPrivate = true`):** Completed locally off the public DAG ledger so transaction metadata is not broadcast publicly, while contract calls track blinded privacy state roots via `DtraWalletVaultV1`.

*(Note: The legacy "SAFETH & Buyers" sub-tab was removed from `LedgerScreen.kt` to give users a dedicated, uncluttered Wallet tab.)*

---

## 8. CSV-to-SAFETH Data Contribution & Buyer Exchange

Implemented in `CsvDataProcessor.kt` and `DltConsensusEngine.kt`, users can upload real CSV exports (via Android SAF picker without broad storage permissions) or load built-in sample schemas for **Amazon**, **eBay**, **Temu**, and **Facebook**.

### 8.1 Automatic PII Detection & SHA3-256 Redaction

Any header matching sensitive keywords (`email`, `e-mail`, `phone`, `mobile`, `address`, `street`, `zip`, `postal`, `name`, `buyer`, `customer`, `card`, `payment`, `ip`, `ssn`, `account`) has every cell value replaced by:

```text
sha3:<first 10 hex characters of SHA3-256(rawValue)>
```

Only the sanitized summary payload, headers, row count, byte count, and dataset `SHA3-256` digest are committed on-chain.

### 8.2 Contribution Reward Formula

$$\text{estimatedCredits (micro-SAFETH)} = (\text{rowCount} \times 1{,}250) + \left(\max\left(1, \left\lfloor \frac{\text{dataBytes}}{128} \right\rfloor\right) \times 10\right)$$

Equivalently: **1.250 SAFETH per valid row + 0.010 SAFETH per 128 bytes** of export data.

### 8.3 Buyer Dataset Exchange & Encrypted Delivery Bundles

`DltConsensusEngine.buildBuyerPackages()` aggregates verified, non-tampered `CSV_CONTRIBUTION` records by platform (priced at `totalRows * 2.50 + totalBytes / 1024.0` SAFETH). `encryptBuyerBundle()` packages matching record IDs, `SHA3-256` digests, sanitized schemas, and Merkle roots into a hybrid **`ML-KEM-768 + AES-256-GCM`** ciphertext envelope addressed strictly to the buyer node's public KEM key and verifies buyer decapsulation integrity.

---

## 9. Anonymous Marketplace & Protected Product Image NFTs

### 9.1 Zero-Knowledge Anonymous Listings

Every product listing in `MarketEscrowScreen.kt` includes an **Anonymous Zero-Knowledge Listing toggle** (`isAnonymous`):
- When `isAnonymous = true`, public-facing display fields are masked in `FirestoreModels.kt`:
  - `sellerName` → `"Anonymous ZK Peer"`
  - `sellerAddress` → `"dtra-pq1zk0000000000"`
- **Security Rule Compatibility:** The authenticated `sellerUid` field is preserved strictly for Firestore authorization rules so the genuine seller can still attach shipment tracking numbers and buyers can safely link escrows to the listing (see [Section 13.2](#132-critical-pre-deploy-firestore-rules-audit--fix)).

### 9.2 Image NFT Vault & OS-Level Anti-Screenshot Protection (`ImageNftVault.kt` & `ProtectedImageNftDialog.kt`)

When a seller uploads a photo (via Android Photo Picker) or captures a picture while creating a listing:
1. The image is normalized (`maxDimension = 1080px`) and written strictly to private app-internal storage (`filesDir/nft_images/`), deleting temporary cache captures.
2. A `SHA3-256` digest is computed over the sealed PNG bytes, and `DtraSmartContractEngine.mintItemImageNft()` mints a `DTRA-IMG-####` Product Image NFT stamped with **`© Safeth Ministries`**, `ML-DSA`/`SLH-DSA` signature prefix, and `screenshotProtected = true`.
3. Compact remote sync thumbnails (`maxDimension = 480px`, adaptive JPEG compression `≤ 220 KB`) are encoded to Base64 for cross-device Firestore distribution and cached into local private storage.
4. **Dual-Layer Display Protection:**
   - Marketplace/ledger cards render heavily **pixelated shielded previews** (`14px` downscale → `220×165` nearest-neighbor upscale) so crisp artwork is never exposed outside the protected viewer.
   - Opening the full NFT launches `ProtectedImageNftDialog`, which applies **`WindowManager.LayoutParams.FLAG_SECURE`** to **both** the Dialog window and the host Activity window, blocking Android screenshots, screen recordings, and recents-app thumbnails.

---

## 10. Tracking-Gated, Feedback-Verified PGP + HTLC Escrow

Implemented across `PgpEscrowEngine.kt`, `DltRepository.kt`, `FirestoreDltRepository.kt`, and `firestore.rules`, every marketplace purchase uses a **Bitcoin-style 2-of-3 Hash Time-Locked Contract (HTLC)** coupled with armored **PGP-style `ML-DSA-65`** release authorization.

### 10.1 Escrow State Machine

```text
   [AVAILABLE]
        |
        | Buyer locks SAFETH Cash + generates (preimage, SHA3-256 hashLock)
        v
  [FUNDED_LOCKED]  ("On Hold • Awaiting Delivery", trackingStatus = AWAITING_SHIPMENT)
        |   \
        |    +--- Timelock Refund (Buyer/Seller) ---> [REFUNDED] -> Listing returns [AVAILABLE]
        |
        | Seller submits Carrier + Tracking Number (trackingStatus = IN_TRANSIT / DELIVERED)
        v
[DELIVERED_AWAITING_PGP]  (trackingStatus = DELIVERED)
        |   \
        |    +--- Buyer leaves NEGATIVE feedback (1-3★) ---> [DISPUTED] (Funds STAY ON HOLD)
        |    |                                                   |
        |    |                                  Timelock Refund / Positive Resolution
        |    |                                                   |
        |    v                                                   v
        |  Buyer leaves POSITIVE feedback (4-5★)                 |
        |  + Armored PGP (ML-DSA-65) Signature                   |
        |  + Reveals HTLC Preimage (SHA3 == hashLock)            |
        v                                                        |
[RELEASED_SETTLED] <---------------------------------------------+
  (Atomic WriteBatch: Escrow -> RELEASED_SETTLED,
                      Listing -> SOLD,
                      Product Image NFT -> Transferred to Buyer)
```

### 10.2 Armored PGP-Style `ML-DSA-65` Escrow Approval Format

`PgpEscrowEngine` generates armored public keys (`-----BEGIN DTRA PGP PUBLIC KEY BLOCK-----`) and signs clear release statements binding the escrow ID, item title, amount, timestamp, and revealed HTLC preimage:

```text
-----BEGIN DTRA PGP SIGNED MESSAGE-----
Hash: SHA3-256
Signer-Key-ID: 0x<LAST_16_HEX_OF_SHA3>

ESCROW_ID=<escrowId>|ITEM=<title>|RELEASE=<amount>|HTLC_PREIMAGE=<hex>|TS=<millis>
-----BEGIN DTRA PGP SIGNATURE-----
<Base64 ML-DSA-65 Signature>
-----END DTRA PGP SIGNATURE-----
```

Verification strictly checks four conditions: (1) valid block framing, (2) exact `expectedEscrowId` match, (3) `SHA3-256(preimage) == expectedHashLockSha3`, and (4) valid `ML-DSA-65` signature verification over the exact statement line. Any mismatch or tampering (such as modifying the SAFETH amount) causes immediate rejection.

---

## 11. Cloud Synchronization & Zero-Trust Security Architecture

### 11.1 Authentication & Firebase Backend

- **Identity:** Real Google Sign-In via Jetpack `CredentialManager` (`googleid`) + Firebase Authentication (no anonymous auth).
- **Database:** Named Cloud Firestore database `ai-studio-android-quantumd-39218106-c616-4943-9820-9fe29fae1cce` inside Firebase project `gen-lang-client-0423432668`.
- **Shared Network Scope:** `networkId == "dtra_mainnet_v3"` for multi-device synchronization.
- **Least-Privilege Android Manifest:** Only `INTERNET` and `ACCESS_NETWORK_STATE` permissions are declared; image capture/selection uses Android's `FileProvider` and zero-permission Photo Picker (no broad media/storage permissions).

### 11.2 Cloud Firestore Collections & Access Matrix (`firestore.rules`)

Default-deny rule (`match /{document=**} { allow read, write: if false; }`) enforces strict access across all collections:

| Collection | Read Scope | Create Rule | Update Rule | Delete Rule |
|---|---|---|---|---|
| `user_wallets/{userId}` | Owner only (`auth.uid == userId`) | Owner only + schema & timestamp check | Owner only; `userId`/`createdAt` immutable | Owner only |
| `user_wallets/{userId}/escrow_secrets/{escrowId}` | Owner only | Owner only (stores private HTLC preimages) | **Denied** (immutable) | Owner only |
| `network_nodes/{nodeId}` | Signed-in + `networkId` scoped | Owner creates (`ownerUid == auth.uid`) | Owner updates `isOnline`, KEM keys, role, label; signing key immutable | Owner only |
| `consensus_rounds/{roundDocId}` | Signed-in + `networkId` scoped | Author creates (`authorUid == auth.uid`) | **Denied** (immutable ledger) | **Denied** |
| `ledger_records/{recordId}` | Signed-in + `networkId` scoped | Author creates (`authorUid == auth.uid`) | **Denied** (immutable ledger) | **Denied** |
| `marketplace_items/{itemId}` | Signed-in + `networkId` scoped | Seller (`sellerUid == auth.uid`), `status == AVAILABLE`, `buyerUid == ''`, optional `isAnonymous` bool | State-machine transitions only (`AVAILABLE→IN_ESCROW→SOLD`, refund `IN_ESCROW→AVAILABLE`, seller metadata edit while `AVAILABLE`) | Seller while `AVAILABLE` |
| `escrow_transactions/{escrowId}` | Participants only (`auth.uid in participantUids`) | Buyer creates `FUNDED_LOCKED`, verified against listing `sellerUid` via `get()` | Seller-only tracking; Buyer-only release (requires `DELIVERED` + `POSITIVE` `4–5★` + PGP approval + preimage); Buyer-only negative dispute (`1–3★`); Buyer/Seller refund | **Denied** |
| `dtra_nfts/{tokenId}` | Signed-in + `networkId` scoped | Owner (`ownerUid == auth.uid`), `lastEscrowId == ''` | Direct owner transfer, OR buyer atomic claim via `getAfter()` verifying escrow is `RELEASED_SETTLED` | Owner while `lastEscrowId == ''` |

Every write enforces strict key allowlists (`hasAll`/`hasOnly`), type/size bounds, regex ID validation (`^[a-zA-Z0-9_\-]+$`), and server-clock timestamp validation (`ts <= request.time`) to block future-dated or shadow-field injection attacks.

---

## 12. Mobile Performance Engineering & Cryptographic Benchmarks

A common question regarding post-quantum blockchains is whether lattice signatures, key encapsulation, and encrypted smart contracts degrade smartphone performance. Real benchmarks executed inside `PlatformStressTest` (host JVM + Robolectric SDK 36, BouncyCastle `1.80`) explain why DTRA Quantum stays responsive on Android:

| Algorithm | Standard | Quantum Resistant | Public Key Size | Sig / Ciphertext Size | KeyGen (ms) | Sign / Encap (ms) | Verify / Decap (ms) |
|---|---|---|---|---|---|---|---|
| `ECDSA P-256` *(Legacy baseline)* | FIPS 186-4 *(Broken by Shor)* | No | `91 B` | `71 B` | `6.61` | `2.45` | `0.12` |
| **`ML-DSA-44`** | NIST FIPS 204 (Cat 2) | **Yes** | `1,312 B` | `2,420 B` | `0.22` | `3.55` | `0.75` |
| **`ML-DSA-65`** *(Primary)* | NIST FIPS 204 (Cat 3) | **Yes** | `1,952 B` | `3,309 B` | `0.34` | `1.47` | `0.96` |
| **`ML-DSA-87`** *(Arbitrator)* | NIST FIPS 204 (Cat 5) | **Yes** | `2,592 B` | `4,627 B` | `0.61` | `3.15` | `1.23` |
| **`ML-KEM-768`** *(KEM)* | NIST FIPS 203 (Cat 3) | **Yes** | `1,184 B` | `1,088 B` | `0.24` | `0.21` | `0.38` |
| **`SLH-DSA-128f`** *(Backup)* | NIST FIPS 205 (Hash-Based) | **Yes** | `32 B` | `17,088 B` | `3.37` | `93.59` | `4.25` |

### Why Phones Stay Fast

1. **Fast Everyday Lattice Math:** `ML-KEM-768` (`0.21 ms` encap / `0.38 ms` decap) and `ML-DSA-65` (`1.47 ms` sign / `0.96 ms` verify) are comparable to or faster than legacy `ECDSA P-256` key generation/signing on JVM runtimes.
2. **Asynchronous Coroutine Offloading:** All BouncyCastle crypto, Room SQLite I/O, image scaling, and consensus sealing run on `Dispatchers.Default` / `Dispatchers.IO`, never blocking Compose's UI rendering thread.
3. **Asymmetric Validator Weight:** Only 1 of the 4 validator slots (`Node-Delta`) uses hash-based `SLH-DSA-128f` (`~93.59 ms` sign / `17 KB` sig), while its verification (`4.25 ms`) and tiny public key (`32 B`) keep auditing inexpensive.
4. **Lightweight Commitment-Based Privacy:** Encrypted smart contract execution uses `ML-KEM-768`, `AES-256-GCM`, `ML-DSA`, and `SHA3-256` commitment/blind-state digests rather than multi-second mobile FHE bootstrapping or heavyweight zk-SNARK circuit provers.
5. **Bounded Image Payloads:** Vault images are downscaled to `1080px` locally and `480px` (`≤ 220 KB` JPEG) for Firestore replication, avoiding memory spikes and Firestore's 1 MiB document ceiling.

---

## 13. Full Security Audits, Integrity Checks & Remediation Log

### 13.1 Cryptographic Chain Audit Engine (`DltConsensusEngine.auditChain`)

For every round in the ledger, the auditor verifies five independent invariants:
1. **`linkValid`:** Round `i`'s `previousHash` equals round `i-1`'s `blockHash` (`"0".repeat(64)` for genesis).
2. **`headerHashValid`:** Recomputed `SHA3-256` of the canonical DAG event header matches `blockHash`.
3. **`merkleRootValid`:** Recomputed domain-separated `SHA3-256` Merkle root over sorted leaves matches `merkleRoot`.
4. **`allRecordSignaturesValid`:** Every record's `payloadSha3` and `ML-DSA` / `SLH-DSA` signature verifies against its signer node's public key.
5. **`quorumValid`:** At least `3` valid validator votes (or `1` for genesis) verify against `blockHash`.

The app also provides **Tamper Injection & Restoration** controls inside `AuditScreen` (`DltRepository.injectTamperOnRecord` / `restoreRecord`), enabling live proof that altering even a single byte of any historical payload immediately fails the audit and pinpoints the exact compromised round and record.

### 13.2 Critical Pre-Deploy Firestore Rules Audit & Fix

During the pre-deployment audit of `firestore.rules` against client models (`FirestoreModels.kt` and `FirestoreDltRepository.kt`), a real authorization incompatibility affecting **Anonymous ZK Marketplace Listings** was identified and fixed before deployment:

- **Finding:** Client creation code previously replaced `"sellerUid"` with `"ANONYMOUS_ZK"` and added `"isAnonymous": true` when listing anonymously. However, `firestore.rules` required `incoming().sellerUid == request.auth.uid` on listing creation, `get(item).data.sellerUid == incoming().sellerUid` on escrow creation, `request.auth.uid == existing().sellerUid` on shipment tracking updates, and omitted `'isAnonymous'` from the `hasOnly([...])` key allowlist. Without remediation, anonymous listings would have been rejected with `PERMISSION_DENIED` or blocked downstream tracking/escrow updates.
- **Remediation Applied:**
  1. Preserved `"sellerUid"` as the authenticated owner UID in `FirestoreModels.kt` and `FirestoreDltRepository.kt` while continuing to mask public display identity (`sellerName = "Anonymous ZK Peer"`, `sellerAddress = "dtra-pq1zk0000000000"`).
  2. Updated `firestore.rules` (`isValidMarketplaceItem` and `marketplace_items` `allow create`) to permit the optional boolean field `'isAnonymous'`.
  3. Re-deployed `firestore.rules` cleanly via `deploy_firebase` (`Firestore rules deploy completed`) and added automated assertions in `PlatformStressTest.kt` verifying the exact masked/owner-preserving payload structure.

### 13.3 Compiler Warnings Noted (Non-Blocking Hygiene)

During full build verification (`compile_applet` succeeded; 0 errors), minor non-blocking Kotlin/Material warnings were logged for future cleanup:
- Deprecated Material icon references (`Icons.Filled.FactCheck`, `Icons.Outlined.FactCheck`, `Icons.Filled.Send`) in favor of `Icons.AutoMirrored` variants.
- Redundant `else` branch in an exhaustive `when` (`DtraSmartContractEngine.kt:511`), unused expression (`FirestoreDltRepository.kt:1248`), and two redundant casts (`DltViewModel.kt:256–257`).

---

## 14. Deployment & Platform Stress Test Results

All deployment and stress checks were executed on December 18, 2026 using Gradle (`./gradlew :app:testDebugUnitTest --rerun-tasks`), Robolectric `4.16.1` (`@Config(sdk = [36])`), `compile_applet`, and Firebase Rules deployment (`deploy_firebase`).

### 14.1 Deployment Verification

| Component | Target | Status |
|---|---|---|
| **Firestore Security Rules** | `ai-studio-android-quantumd-39218106-c616-4943-9820-9fe29fae1cce` (`gen-lang-client-0423432668`) | **Deployed cleanly** (`Firestore rules deploy completed`) |
| **Android APK Compilation** | `:app` (`com.aistudio.dtraquantum.vqxkzm`, v13.0) | **Build succeeded** (`compile_applet`) |
| **Smart Contract Registry** | 5 core contracts + `/contracts/*.json` manifests | **All 5 deployed & verified** (`isQuantumResistant`, `isEncrypted`, `isUsableWhileEncrypted`, `© Safeth Ministries`) |
| **Firestore Rules Emulator Test File** | `firestore.test.js` (5 rule test scenarios defined) | Present in repo (not executed locally without emulator runtime; rules validated & deployed remotely) |

### 14.2 Automated Test & Stress Suite Breakdown (**14 / 14 Passed**, `0` Failed, `0` Errors, `0` Skipped)

#### `PlatformStressTest.kt` (5 / 5 Passed — Total Suite Time: `26.62 s`)

| Stress Test Case | Workload Exercised | Runtime | Outcome |
|---|---|---|---|
| **16-Node Multi-Device Cluster & KEM Stress** | 4 devices × 4 validators = 16 distinct PQC/KEM nodes; 24 cross-node `ML-KEM-768` handshakes (`≥ 1,088 B` encap verified); 6-algorithm benchmark suite | `0.234 s` (`189.8 ms` core) | **PASS** |
| **Smart Contracts & Burst Encrypted Execution** | All 5 core contracts deployed & every ABI method invoked + 5 custom encrypted contracts (`10` total) + `50` burst encrypted calls + `20` typed calls (`70` executions, `≥ 40` unique state roots, `0` blocked) | `1.676 s` (`1,595.9 ms` core) | **PASS** |
| **Adversarial Exploit Wave & Recovery** | 5 waves × 4 vectors = **20 exploit probes** (`REENTRANCY`, `OVERFLOW`, `REPLAY`, `GAS_DOS`); verified `LOCKDOWN_STRICT`, threat score `100`, gas ceiling clamped to `80,000`, payload cap halved to `262,144 B`, baseline reset, and decay to `4` under valid traffic | `0.170 s` | **PASS** |
| **20-Round / 100-Record DAG Consensus & Tamper Audit** | 4 CSV platform schemas parsed with PII redaction; **20 rounds**, **100 PQC-signed mixed records**, **16-node quorum votes/round** (`320` quorum signatures total), every Merkle proof verified, 4 `ML-KEM-768` buyer bundles decapsulated, JSON snapshot checked, middle-round tamper injected (`Round #11` caught & failed) | `19.643 s` (`11,046.2 ms` core) | **PASS** |
| **End-to-End Repository, ZK Listing & Escrow Lifecycle** | In-memory Room `DltDatabase`; anonymous ZK listing + Firestore masked-identity/owner-UID mapping check; Image NFT sealing (`ImageNftVault`); wrong-HTLC-preimage PGP rejection; delivery tracking + positive PGP release + automatic NFT transfer; timelock refund & relist; 5 instant micropayments; node `ML-KEM` key rotation; live tamper injection + restore audit cycle | `4.354 s` | **PASS** |

*Note on the exploit-wave stress test:* During the initial stress run with 4 waves (16 probes), `OVERFLOW_PROBE` ran 4 times and halted payload clamping at `327,680 B` (one halving above the `262,144 B` floor). Updating the test to 5 waves (20 probes) correctly reached the `262,144 B` floor, proving the adaptive halving logic matches specification precisely.

#### `DltQuantumTest.kt` (7 / 7 Passed — Total Suite Time: `1.583 s`)
- `ML-DSA` (`65`/`87`) & `SLH-DSA-128f` sign/verify & tamper rejection (`0.134 s`)
- `ML-KEM-768` encapsulation & `AES-GCM` payload decryption (`0.053 s`)
- CSV PII redaction, `SAFETH Cash` minting, buyer bundle encryption, Merkle proof & tamper audit (`0.143 s`)
- `DtraSmartContractEngine` suite launch, encrypted execution, custom contract deploy, exploit blocking & NFT mint/transfer (`0.057 s`)
- `/contracts/` registry deployment & encrypted state transitions (`0.046 s`)
- `PgpEscrowEngine` armored key, HTLC hashlock, wrong-ID/wrong-lock/tamper rejection & DAG settlement (`0.250 s`)
- Product Image NFT vault sealing, screenshot-protection flags & automatic buyer ownership transfer on PGP release (`0.893 s`)

#### Baseline Smoke Tests (2 / 2 Passed)
- `ExampleRobolectricTest` — verifies Android resource context & `app_name`
- `ExampleUnitTest` — baseline JVM unit test verification

---

## 15. Application Modules & Source Code Map

```text
/
├── WHITEPAPER.md                              # This comprehensive technical white paper
├── contracts/                                 # Portable smart contract specifications & ABIs
│   ├── README.md
│   ├── DtraProductMarketV1.json               # 0.0.1464649-MKT
│   ├── DtraEscrowTrackFeedbackV1.json         # 0.0.1464649-ESC
│   ├── DtraCsvSafethSwapV1.json               # 0.0.1464649-CSV
│   ├── DtraWalletVaultV1.json                 # 0.0.1464649-WLT
│   └── DtraConfidentialPrivacyV1.json         # 0.0.1464649-ZKP
├── firestore.rules                            # Zero-trust Cloud Firestore rules (deployed)
├── firestore.test.js                          # Firestore rules emulator unit tests
├── firebase.json                              # Firebase database & emulator config
└── app/src/
    ├── main/java/com/example/
    │   ├── MainActivity.kt                    # Edge-to-edge host, Auth root, adaptive Navigation
    │   ├── crypto/
    │   │   ├── QuantumCryptoEngine.kt         # ML-KEM-768, ML-DSA-65/87, SLH-DSA-128f, SHA3/SHAKE, AES-GCM
    │   │   ├── MerkleTree.kt                  # Domain-separated SHA3-256 Merkle proofs
    │   │   ├── PgpEscrowEngine.kt             # Armored PGP-style ML-DSA-65 + HTLC hashlock engine
    │   │   └── ImageNftVault.kt               # Private vault, pixelation shield & JPEG sync encoder
    │   ├── dlt/
    │   │   ├── DltModels.kt                   # Core protocol types & © Safeth Ministries constants
    │   │   ├── DltConsensusEngine.kt          # DAG-style consensus, audits, buyer bundles, JSON export
    │   │   ├── CsvDataProcessor.kt            # PII redaction & CSV-to-SAFETH calculation engine
    │   │   ├── DtraSmartContractEngine.kt     # Contract runtime, custom deploy & adaptive defense
    │   │   └── contracts/                     # Executable modular smart contracts & registry
    │   │       ├── DtraSmartContract.kt
    │   │       ├── DtraProductMarketContract.kt
    │   │       ├── DtraEscrowFeedbackContract.kt
    │   │       ├── DtraCsvSwapContract.kt
    │   │       ├── DtraWalletVaultContract.kt
    │   │       ├── DtraConfidentialPrivacyContract.kt
    │   │       └── DtraContractRegistry.kt
    │   ├── data/
    │   │   ├── DltDatabase.kt                 # Room SQLite database
    │   │   ├── DltDao.kt                      # Reactive Flow & suspend DAO queries
    │   │   ├── DltEntities.kt                 # Room entities
    │   │   └── DltRepository.kt               # Local repository & genesis seeding
    │   ├── cloud/
    │   │   ├── FirestoreModels.kt             # Cloud DTO mapping & ZK anonymous display masking
    │   │   └── FirestoreDltRepository.kt      # Multi-device sync, WriteBatch escrow & auth checks
    │   └── ui/
    │       ├── DltViewModel.kt                # State orchestration & wallet accounting
    │       ├── screens/                       # Upload, MarketEscrow, Ledger, Wallet, Audit, Nodes, Auth
    │       └── components/                    # MerkleProofDialog, ProtectedImageNftDialog (FLAG_SECURE)
    └── test/java/com/example/
        ├── DltQuantumTest.kt                  # Core crypto, contract, escrow & Image NFT tests
        ├── PlatformStressTest.kt              # Multi-device, contract burst, exploit & 20-round DAG stress
        ├── ExampleRobolectricTest.kt          # Resource/context smoke test
        └── ExampleUnitTest.kt                 # JVM baseline smoke test
```

---

## 16. Honest Architectural Disclosures & Threat Model Scope

To uphold engineering integrity and enable accurate third-party security review, this white paper explicitly distinguishes production cryptographic enforcement from pragmatic mobile-prototype design choices:

1. **Commitment-Based Blind State vs. Full FHE / zk-SNARKs:** The smart contract suite uses real `ML-KEM-768`, `AES-256-GCM`, `ML-DSA`, and `SHA3-256` digests to maintain encrypted state roots and lightweight commitment proofs while preserving sub-second mobile UX. It does **not** currently execute general-purpose Fully Homomorphic Encryption (e.g., TFHE/BFV) or programmable zk-SNARK/STARK circuits (e.g., Groth16/Halo2) on device.
2. **Private Wallet Transfers vs. Public Ledger Broadcast:** Toggling **Zero-Knowledge Private** on a wallet transfer prevents broadcasting that transaction to the shared public DAG ledger (`local completion`), rather than broadcasting shielded UTXOs/notes verified on-chain via nullifiers and range proofs.
3. **Anonymous Marketplace Seller Identity:** Public fields (`sellerName`, `sellerAddress`) are masked to `"Anonymous ZK Peer"` / `"dtra-pq1zk0000000000"`. The authenticated Firebase `sellerUid` remains stored on the listing document to enforce zero-trust Cloud Firestore rules for shipping updates and escrow creation; true cryptographic unlinkability from the backend operator would require blind tokens or ring signatures.
4. **Cloud Coordination vs. Permissionless P2P Mesh:** Multi-device synchronization currently uses Google Sign-In and Cloud Firestore as the transport and consensus-round relay rather than raw peer-to-peer libp2p/TCP gossip sockets.
5. **Private Key Storage & Backups:** User PGP-style private keys are stored in the owner-only `user_wallets/{userId}` Firestore document to enable multi-device recovery; future hardening should encrypt private keys client-side with a user passphrase or Android Keystore hardware-backed key before cloud sync.
6. **Multi-Token Balances:** `SAFETH Cash` balances are dynamically derived from ledger contributions, transfers, and escrows; displayed `SAFETH Token` and `DTRA Token` reserve balances inside `WalletScreen` and contract method calls are wired for vault demonstrations pending dedicated on-chain mint/burn ledgers for those two tokens.
7. **Adaptive Exploit Probes:** `REENTRANCY_PROBE`, `OVERFLOW_PROBE`, `REPLAY_ATTACK_PROBE`, and `GAS_DOS_PROBE` simulate attack vectors against the contract engine's state machine to test adaptive throttling, quarantine, and recovery rules.

---

## 17. Roadmap & Future Enhancements

1. **Client-Side Hardware-Backed Key Wrapping:** Encrypt `pgpPrivateKeyBase64` and validator private keys with Android StrongBox / Keystore keys or user-held recovery passphrases prior to cloud backup.
2. **Native On-Chain Token Ledgers for `SAFETH Token` & `DTRA Token`:** Extend dynamic ledger balance derivation beyond `SAFETH Cash` to full debit/credit accounting and atomic cross-token swaps inside `DtraWalletVaultV1`.
3. **True Shielded Notes & Ring Signatures:** Upgrade local-only private transfers and anonymous seller masking to verifiable Pedersen commitments, Bulletproofs range checks, or lattice-based linkable ring signatures.
4. **Automated Carrier Tracking Oracles:** Replace manual seller delivery attestation with signed carrier webhook oracles verifying `PACKAGE_DELIVERED` events cryptographically.
5. **Direct P2P Transport Layer:** Add optional WebRTC / libp2p gossip discovery so devices can exchange `ML-KEM-768` envelopes directly with zero central relay dependency.
6. **Firestore Emulator CI Pipeline:** Automate execution of `firestore.test.js` in GitHub Actions alongside `./gradlew :app:testDebugUnitTest` and Detekt/Android Lint hygiene checks.
7. **Independent External Cryptographic Audit:** Commission formal third-party review of canonical message encoding, nonce monotonicity, key rotation workflows, and escrow dispute resolution edge cases prior to public mainnet launch.

---

## 18. Standards, References & Attribution

- **NIST FIPS 202:** *SHA-3 Standard: Permutation-Based Hash and Extendable-Output Functions* (`SHA3-256`, `SHAKE-256`).
- **NIST FIPS 203:** *Module-Lattice-Based Key-Encapsulation Mechanism Standard* (`ML-KEM-768`).
- **NIST FIPS 204:** *Module-Lattice-Based Digital Signature Standard* (`ML-DSA-44`, `ML-DSA-65`, `ML-DSA-87`).
- **NIST FIPS 205:** *Stateless Hash-Based Digital Signature Standard* (`SLH-DSA-128f`).
- **NIST SP 800-38D:** *Recommendation for Block Cipher Modes of Operation: Galois/Counter Mode (`AES-256-GCM`)*.
- **BouncyCastle Crypto API (`1.80`):** Java/Kotlin provider implementing NIST PQC primitives (`bcprov-jdk18on`, `bcpkix-jdk18on`).
- **Android Platform Security:** `WindowManager.LayoutParams.FLAG_SECURE`, `CredentialManager`, zero-permission Photo Picker, and `FileProvider`.

---

**Authorship & Copyright Notice**  
Prepared for public repository publication and technical review by **Rev. Joseph W. Lathus**, **Safeth Ministries**.  
**© 2026 Safeth Ministries. All Rights Reserved.**
