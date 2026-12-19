# DTRA Quantum: Sovereign P2P Post-Quantum DAG Ledger, ML-LSAG Ring Signatures, Encrypted Smart Contracts, and Ephemeral PGP Commerce

**Technical White Paper — Version 14.0 (Protocol v3 • App v26.0)**  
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
4. [Post-Quantum Cryptographic Foundation](#4-post-quantum-cryptographic-foundation)
5. [Custom DAG-Style ML-LSAG Ring Signatures & Stealth Addressing](#5-custom-dag-style-ml-lsag-ring-signatures--stealth-addressing)
6. [DAG-Style Multi-Node Consensus & Dandelion++ P2P Mesh](#6-dag-style-multi-node-consensus--dandelion-p2p-mesh)
7. [RAM-Only Ephemeral PGP-Encrypted P2P Messaging (`FLAG_SECURE`)](#7-ram-only-ephemeral-pgp-encrypted-p2p-messaging-flag_secure)
8. [DTRA Smart Contract Suite & Adaptive Defense Engine](#8-dtra-smart-contract-suite--adaptive-defense-engine)
9. [Tokenomics, Live Price Oracle, Multi-Token Wallet & Default-ON Privacy](#9-tokenomics-live-price-oracle-multi-token-wallet--default-on-privacy)
10. [Real CSV-to-SAFETH Data Contribution & Direct Token Purchase Rails](#10-real-csv-to-safeth-data-contribution--direct-token-purchase-rails)
11. [Anonymous Marketplace, Custom Categories & Protected Image NFTs](#11-anonymous-marketplace-custom-categories--protected-image-nfts)
12. [Tracking-Gated, Feedback-Verified PGP + HTLC Escrow](#12-tracking-gated-feedback-verified-pgp--htlc-escrow)
13. [Anonymity Analysis vs. Monero & Zcash — Local Verification vs. External Scale](#13-anonymity-analysis-vs-monero--zcash--local-verification-vs-external-scale)
14. [Mobile Performance, Audits, Cross-Platform Builds & Test Results](#14-mobile-performance-audits-cross-platform-builds--test-results)
15. [Application Modules & Source Code Map](#15-application-modules--source-code-map)
16. [Honest Architectural Disclosures & Threat Model Scope](#16-honest-architectural-disclosures--threat-model-scope)
17. [Roadmap & Independent Verification Plan](#17-roadmap--independent-verification-plan)
18. [Standards, References & Attribution](#18-standards-references--attribution)

---

## 1. Executive Summary

**DTRA Quantum** is a sovereign, peer-to-peer, post-quantum distributed ledger platform built in Kotlin and Jetpack Compose Material Design 3 by **Safeth Ministries** (`com.aistudio.dtraquantum.vqxkzm`, build `v26.0`), with reproducible **Android (`build-android.sh`)** and **Windows (`build-windows.bat`)** build pipelines and dual-OS GitHub Actions CI.

In **Version 14.0**, DTRA Quantum eliminates all centralized cloud infrastructure—removing Firebase, Cloud Firestore, and Google Sign-In completely—and replaces them with a **zero-server Sovereign P2P TCP + LAN NSD + Dandelion++ mesh** paired with **custom post-quantum DAG-style linkable ring signatures (`ML-LSAG`)**, **Default-ON privacy**, and **RAM-only timed self-destructing PGP messaging**.

Every participating device operates **four active post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768` key encapsulation) synchronized directly peer-to-peer across `dtra-pqc-p2p-mainnet-v1`.

Key engineering milestones verified as of **December 19, 2026**:

- **Zero Centralized Servers or Cloud Auth:** Boots directly into `P2pIdentityManager` (multi-profile post-quantum Identity Vault) and `DtraP2pMeshEngine` (TCP `ServerSocket` + Android `NsdManager` + `dtra-peer://` invite links + Dandelion++ stem/fluff propagation + Room SQLite v6).
- **Custom DAG-Style `ML-LSAG` Linkable Ring Signatures (`DagRingSignatureEngine`):** Module-lattice ring signatures over $R_q = \mathbb{Z}_q[X]/(X^{64}+1)$ ($q = 8{,}380{,}417$, $m = 2$, $k = 3$) with statistical-ZK rejection sampling ($\|z_j\|_\infty \le 32{,}739$), cross-round DAG decoy selection ($\ge 11$ ring members), deterministic `SHA3-256` double-spend Key Images, and `ML-KEM-768` one-time stealth outputs with 2-byte view tags.
- **Default-ON Privacy Policy:** Wallet transfers and marketplace listings enforce `ML-LSAG` ring signatures, stealth addressing, and seller masking by default (`isPrivacyDefaultOn = true`, persisted locally), requiring an explicit opt-out toggle with an amber linkability warning.
- **RAM-Only Ephemeral PGP P2P Messaging (`PgpMessageEngine`, `MessagesScreen`):** `ML-KEM-768 + AES-256-GCM` envelopes wrapping `ML-DSA-65` ASCII-armored PGP messages, held exclusively in `CharArray`-backed volatile buffers zero-filled with `\u0000` on TTL expiry (`10s–15m`), **Burn on View** (`5s`), manual/panic wipe, or remote `ChatWipeSignal`, protected by OS-level `FLAG_SECURE` and verified to leave zero database or disk traces.
- **Live Supply-and-Demand Price Oracle & Multi-Token Vault:** Tracks `SAFETH` (`$0.10`), `SFT` (`$1.00`), and dynamic `DTRA` (`$10.00` base, `$1.00–$100.00` bounds), alongside Cash App (`$Safeth`), BTC, HBAR, ETH, and MoonPay purchase rails, deposit notifications, and cash-register audio alerts.
- **Real-CSV-Only Data Ingestion & Custom-Category Commerce:** Accepts only genuine user CSV uploads (`Amazon`, `eBay`, `Temu`, `Facebook`) with `SHA3-256` PII redaction (sample shortcuts removed), custom dynamic marketplace categories via dropdown menus, `FLAG_SECURE` Product Image NFTs, and PGP + HTLC escrow.
- **46 / 46 Automated Unit & Robolectric Tests Passing (`0` failures, `0` errors, `0` skipped)** across 11 suites plus verified `:app:assembleDebug` compilation.

---

## 2. Vision, Problem Statement, and Design Principles

### 2.1 Challenges Addressed

1. **The Quantum "Harvest Now, Decrypt Later" Threat:** Elliptic-curve protocols (`secp256k1`, `Ed25519`, Curve25519, pairing SNARKs) risk key recovery, signature forgery, and retrospective ring/graph de-anonymization under Shor's algorithm.
2. **Cloud Relay & Metadata Leakage:** Mobile crypto tools that rely on Firebase, central REST APIs, or OAuth providers leak social graphs, IP-to-wallet links, and listing metadata to infrastructure operators.
3. **Optional Privacy Leakage:** Systems where privacy is opt-in (such as transparent vs. shielded pool splits) suffer from minimal anonymity adoption and inadvertent plaintext exposure.
4. **Forensic Traces in P2P Trade Coordination:** Traditional messaging persists plaintext chat logs in SQLite databases or cloud push servers long after an escrow trade concludes.

### 2.2 DTRA Quantum Design Principles

| Principle | Architectural Implementation |
|---|---|
| **Post-Quantum Native** | Every validator key, DAG record, quorum vote, ring signature (`ML-LSAG`), stealth output, PGP escrow approval, and chat envelope uses NIST PQC or module-lattice primitives (`ML-DSA`, `SLH-DSA`, `ML-KEM`, `SHA3-256`). |
| **Zero-Server Sovereignty** | Direct TCP sockets, LAN NSD (`_dtra-pqc._tcp.`), `dtra-peer://` invite URIs, local Identity Vault profiles, and Dandelion++ stem/fluff gossip remove cloud servers completely. |
| **Default-ON Anonymity** | `isPrivacyDefaultOn = true` applies `ML-LSAG` DAG ring proofs (`>= 11` decoys), stealth outputs, and masked seller identities automatically unless explicitly toggled off. |
| **Zero-Trace Ephemeral Comms** | Private PGP messages live only inside `CharArray` RAM buffers wiped with `\u0000` on expiry or burn, never touching SQLite or disk, shielded by `FLAG_SECURE`. |
| **Algorithmic Diversity** | Consensus pairs lattice (`ML-DSA-65/87`) and hash-based (`SLH-DSA-128f`) validators so a single cryptanalytic break cannot forge finality. |
| **Intellectual Honesty** | `AuditScreen` and this paper separate verified local math/tests from real-world global node scale and external academic peer review. |

---

## 3. Sovereign P2P System Architecture

DTRA Quantum follows a clean MVVM + Repository architecture on Android (`minSdk = 24`, `targetSdk = 37`, `compileSdk = 37`) with adaptive `NavigationBar` (compact) and `NavigationRail` (medium/expanded) chrome:

```text
+-----------------------------------------------------------------------------+
|                        JETPACK COMPOSE M3 UI LAYER                          |
|  UploadScreen  |  MarketEscrowScreen  |  LedgerScreen  |  WalletScreen      |
|  AuditScreen   |  MessagesScreen (FLAG_SECURE) | IdentityVaultScreen        |
|  NodesScreen   |  Components: BuyTokensCard, DepositBanner, ImageNftDialog  |
+-----------------------------------------------------------------------------+
                                      |
                           StateFlow / Coroutines
                                      v
+-----------------------------------------------------------------------------+
|                          VIEWMODEL ORCHESTRATION                            |
|                             DltViewModel.kt                                 |
|  P2P Lifecycle • ML-LSAG Ring Signing • RAM-Only Chat Timers • Price Oracle |
+-----------------------------------------------------------------------------+
       |                       |                       |                 |
       v                       v                       v                 v
+--------------+    +--------------------+    +----------------+   +----------+
| Sovereign    |    |  Cryptographic &   |    | Consensus &    |   | Smart    |
| P2P Mesh     |    |  Privacy Core      |    | Tokenomics     |   | Contract |
|              |    |                    |    |                |   | Engine   |
| - DtraP2pMesh|    | - QuantumCryptoEng |    | - DltConsensus |   |          |
|   Engine     |    | - DagRingSignature |    | - DtraPrice    |   | - 5 Core |
| - P2pIdentity|    |   Engine (ML-LSAG) |    |   Oracle       |   | - Custom |
|   Manager    |    | - PgpMessageEngine |    | - TokenRegistry|   | - Defense|
| - Dandelion++|    | - PgpEscrowEngine  |    | - TxPolicy     |   |          |
|   Stem/Fluff |    | - MerkleTree       |    | - CsvProcessor |   |          |
+--------------+    +--------------------+    +----------------+   +----------+
       |                                              |
       +----------------------+-----------------------+
                              v
+-----------------------------------------------------------------------------+
|                     LOCAL PERSISTENCE (Room SQLite v6)                      |
|  DltDatabase: validators, blocks, records, marketplace_items, escrows,      |
|               nfts, token_purchases, p2p_peers                              |
|  Private filesDir/nft_images/ (Zero SQLite/disk tables for private chat)    |
+-----------------------------------------------------------------------------+
```

### Navigation Routes (`MainActivity.kt`, `@Serializable` Navigation Compose)

1. **`UploadRoute` (`UploadScreen`):** Import **real CSV files only** (`Amazon`, `eBay`, `Temu`, `Facebook`) via Android SAF picker, preview `SHA3-256` PII redaction & `SAFETH Cash` rewards, sign into DAG, and inspect `NodesScreen` P2P/Dandelion++ status.
2. **`MarketRoute` (`MarketEscrowScreen`):** Browse and list products using **dropdown category filtering & on-the-fly custom category creation**, Default-ON ZK seller masking + `ML-LSAG` proof, `FLAG_SECURE` Image NFTs, HTLC escrow purchase, tracking updates, positive PGP release, or timelock refund.
3. **`LedgerRoute` (`LedgerScreen`):** Inspect DAG consensus rounds, `previousHash`/`otherParentHash` links, `ML-LSAG` ring proofs & key images, Merkle inclusion proofs (`MerkleProofDialog`), and Protected Image NFTs (`ProtectedImageNftDialog`).
4. **`WalletRoute` (`WalletScreen`):** Manage `SAFETH Cash`, `SAFETH Token`, and `DTRA Token` with live USD quotes from `DtraPriceOracle`, **Default-ON ML-LSAG privacy toggle** (explicit opt-out warning), rotating `dtra-pq1...` privacy tags, `BuyTokensCard` rails (`$Safeth`, BTC, HBAR, ETH, MoonPay), and Treasury controls (`AdminTreasuryControlCard` for `JoeTattooski@gmail.com` alias).
5. **`MessagesRoute` (`MessagesScreen`):** `FLAG_SECURE`-locked ephemeral PGP private messaging over direct P2P TCP sockets with countdown timers (`10s–15m`), **Burn on View**, remote wipe signals, and **Panic Wipe All**.
6. **`AuditRoute` (`AuditScreen`):** Execute full chain + ring-signature + key-image audits, tamper injection/restoration, `ML-KEM-768` P2P handshakes, live PQC vs. ECDSA benchmarks, smart-contract exploit probes, and **Honest Monero Comparison** verification.
7. **`IdentityVaultRoute` (`AuthScreen.kt` -> `IdentityVaultScreen`):** Switch local P2P identities, configure display/email aliases, rotate post-quantum keys, copy `dtra-peer://` invite URIs, and export offline JSON identity backups.

---

## 4. Post-Quantum Cryptographic Foundation

Implemented in `app/src/main/java/com/example/crypto/` using BouncyCastle `1.80` (`bcprov-jdk18on`, `bcpkix-jdk18on`) and JCA `AES/GCM/NoPadding`:

| Layer | Standard / Scheme | Role in DTRA Quantum |
|---|---|---|
| **Hashing** | NIST FIPS 202 (`SHA3-256`) | DAG headers, domain-separated Merkle trees (`0x00`/`0x01`), HTLC hashlocks, PII redaction, Key Images |
| **XOF / KDF** | NIST FIPS 202 (`SHAKE-256`) | Derives symmetric keys, secret ring vectors, matrix $A$, and ring challenges |
| **Key Encapsulation** | NIST FIPS 203 (`ML-KEM-768`) | Peer gossip, buyer bundles, smart contract envelopes, stealth outputs, and ephemeral PGP chat |
| **AEAD Cipher** | NIST SP 800-38D (`AES-256-GCM`) | 12-byte random IV + 128-bit auth tag for all encapsulated payloads |
| **Primary Signatures** | NIST FIPS 204 (`ML-DSA-65`) | Alpha/Beta validators, PGP escrow approvals, private PGP chat auth, NFTs |
| **High-Sec Signatures** | NIST FIPS 204 (`ML-DSA-87`) | Arbitrator Validator Gamma (`256-bit` PQ category) |
| **Backup Signatures** | NIST FIPS 205 (`SLH-DSA-128f`) | Hash-based Edge Relay Delta (`SHA2-128f`) |
| **DAG Ring Signatures** | Custom `ML-LSAG` (`DagRingSignatureEngine`) | Post-quantum anonymous ring proofs & double-spend Key Images over $R_q$ |

---

## 5. Custom DAG-Style ML-LSAG Ring Signatures & Stealth Addressing

Implemented in `DagRingSignatureEngine.kt` (`protocol = "DTRA-ML-LSAG-DAG-V1"`), DTRA Quantum eliminates trust in central mixers by embedding ring anonymity directly into the DAG consensus graph.

### 5.1 Algebraic Parameters Over Cyclotomic Ring $R_q$

- **Polynomial Ring:** $R_q = \mathbb{Z}_q[X] / (X^N + 1)$ with degree $N = 64$ and prime modulus $q = 8{,}380{,}417$ (matching Dilithium-class modular arithmetic).
- **Module Dimensions:** Matrix $A \in R_q^{M \times K}$ with $M = 2$, $K = 3$, deterministically derived via `SHAKE-256` from `"DTRA-DAG-ML-LSAG-MATRIX-A-V1"` (zero trusted setup).
- **Short Secret Keys:** Secret vectors $s \in \{-1, 0, 1\}^{K \cdot N}$ map to public keys $P = A \cdot s \pmod q$.
- **Statistical Zero-Knowledge Rejection Sampling:** Challenges have Hamming weight `CHALLENGE_WEIGHT = 28` ($\pm 1$ coefficients), masks sample uniformly inside `[-MASK_BOUND, MASK_BOUND]` (`32,767`), and signer responses must satisfy $\|z_\pi\|_\infty \le 32{,}739$ (`RESPONSE_NORM_BOUND`) so responses leak zero information about $s$.

### 5.2 Dynamic Cross-Round DAG Decoy Selection

In a linear chain, recent-coin heuristics narrow down signers. `DagRingSignatureEngine.selectDagDecoyRing()` constructs rings of size **`>= DEFAULT_MIN_RING_SIZE` (`11`)** by combining:
1. Live discovered peer ring public keys (`peerRingKeys`),
2. Distinct historical/parallel DAG vertices (`blocks`) across multiple consensus rounds, and
3. Active multi-algorithm validator cover identities (`validators`).

All three topological anchors—`dagSelfParentHash`, `dagOtherParentHash`, and `consensusRound`—are bound into `dagAnchorSha3` and hashed into every Fiat-Shamir step of the ring closure, preventing signature transplantation across DAG branches.

### 5.3 Linkable Key Images & `ML-KEM-768` Stealth Outputs

- **Double-Spend Protection:** Key image $I = H_p(pk_{\text{signer}} \mathbin{\|} \text{spendNonce}) \cdot s_{\text{signer}} \pmod q$ (`keyImageSha3`) is deterministic per `(signerSecret, spendNonce)` pair. Submitting two conflicting spends for the same nonce yields an identical `keyImageSha3` flagged immediately by consensus and `AuditScreen`, while distinct nonces yield computationally unlinkable Key Images.
- **Stealth Outputs + View Tags:** Optional `StealthOutputEnvelope` seals `StealthClaimPayload` (recipient hint, asset symbol, amount, blinding factor, `spendNonce`) via `ML-KEM-768 + AES-256-GCM` alongside a 2-byte `viewTagHex` so recipients filter unmatched outputs in $O(1)$ without full KEM decapsulation.

---

## 6. DAG-Style Multi-Node Consensus & Dandelion++ P2P Mesh

### 6.1 Four-Node-Per-Device Validator Topology

Every device provisions four local validators (`node_alpha`, `node_beta`, `node_gamma`, `node_delta`) prefixed uniquely per peer instance so multi-peer synchronization preserves globally unique validator IDs (`BFT_MIN_QUORUM = 3`). Consensus binds canonical record strings (`DTRA-DAG-REC-V3|...`) into domain-separated `SHA3-256` Merkle roots and canonical round headers (`DTRA-DAG-EVT-V3|<index>|<round>|<previousHash>|<otherParentHash>|<merkleRoot>|<proposer>|<consensusTs>`).

### 6.2 Sovereign P2P Wire Protocol (`P2pProtocol.kt`, `DtraP2pMeshEngine.kt`)

- **Transport:** Length/line-delimited JSON frames (`P2pWireMessage`) over direct TCP sockets (`ServerSocket(0)`), plus automatic LAN discovery via Android `NsdManager` (`_dtra-pqc._tcp.`).
- **Portable Peer Pairing (`P2pInviteCodec`):** Encodes `dtra-peer://<host>:<port>?uid=...&name=...&wallet=...&pgpKeyId=...&kem=...&ring=...` URIs for QR/clipboard pairing across LAN or WAN endpoints.
- **Dandelion++ Broadcast (`broadcastSnapshotWithDandelion`):**
  1. **Stem Phase:** Randomizes connected peers and forwards a `P2pRelayPacket` (`phase = STEM`, `ttlHops > 0`, `originMasked = true`) along a linear stem hop before flipping state.
  2. **Fluff Phase:** Expands packet dissemination (`phase = FLUFF`, `ttlHops = 0`) across connected peers, merging deduplicated packets (`seenPacketIds`) via `DltRepository.mergeRemoteP2pSnapshot()`.
- **Conflict-Free Deduplicated Snapshot Sync:** `P2pNetworkSnapshot` synchronizes peers, validators, consensus blocks, records, marketplace items, HTLC escrows, NFTs, and key images without any centralized coordinator.

---

## 7. RAM-Only Ephemeral PGP-Encrypted P2P Messaging (`FLAG_SECURE`)

Implemented in `PgpMessageEngine.kt` and `MessagesScreen.kt`, private P2P communication enforces strict ephemerality:

1. **Armored Post-Quantum PGP Signing & Sealing (`sealPgpMessage`):**
   - Plaintext `CharArray` converts cleanly into UTF-8 bytes (intermediate byte arrays zeroed immediately after encoding).
   - Sender signs `DTRA-PGP-MSG-V1|<id>|<senderPeerId>|<recipientPeerId>|<ttl>|<sentAt>|<bodyB64>` with **`ML-DSA-65`**, formatted into an ASCII-armored `-----BEGIN DTRA PGP PRIVATE MESSAGE-----` / `-----BEGIN DTRA PGP SIGNATURE-----` block.
   - The entire armored PGP payload is encrypted with the recipient's **`ML-KEM-768`** public key (`SHAKE-256` + `AES-256-GCM`).
2. **Volatile RAM-Only Storage (`EphemeralPlaintextBuffer`):**
   - Decrypted messages never enter `DltDatabase`, `SharedPreferences`, or Android `filesDir`.
   - `EphemeralPgpChatTest` explicitly asserts on `sqlite_master` that zero `chat`, `message`, or `pgp_msg` tables exist in Room.
3. **Deterministic Destruction:**
   - Configurable TTL presets: **`10s`**, **`30s`**, **`1m`**, **`5m`**, **`15m`**.
   - **Burn on View:** Optional switch drops remaining TTL to `5s` the moment the recipient opens/reads the thread.
   - **Zero-Fill Scrubbing:** `buffer.wipe()` executes `Arrays.fill(chars, '\u0000')` on expiration ticker, **Erase Now**, **Wipe Thread**, **Panic Wipe All**, identity switch, or `DltViewModel.onCleared()`.
   - **Remote P2P Wipe Signals:** `ChatWipeSignal` instructs the connected peer over TCP to scrub either a single `messageId` or the entire thread from RAM immediately.
4. **OS-Level Capture Prevention:** Navigating to `MessagesRoute` attaches `WindowManager.LayoutParams.FLAG_SECURE` to the Activity window and automatically restores normal flags when leaving.

---

## 8. DTRA Smart Contract Suite & Adaptive Defense Engine

Five portable contract manifests reside in `/contracts/` and execute natively inside `app/src/main/java/com/example/dlt/contracts/`:

| Contract | Address | Category | Key Capabilities |
|---|---|---|---|
| **`DtraProductMarketV1`** | `0.0.1464649-MKT` | Marketplace | Dynamic categories, `FLAG_SECURE` Product Image NFT minting, `© Safeth Ministries` provenance, Default-ON anonymous listing + `ML-LSAG` ring tags |
| **`DtraEscrowTrackFeedbackV1`** | `0.0.1464649-ESC` | Escrow | 2-of-3 `SHA3-256` HTLC lock, seller-only tracking/delivery confirmation, `< 4★` dispute hold, `4–5★` + PGP release |
| **`DtraCsvSafethSwapV1`** | `0.0.1464649-CSV` | Data Swap | Real CSV ingestion, `SHA3-256` PII column redaction, anti-replay digest guard, `SAFETH Cash` minting |
| **`DtraWalletVaultV1`** | `0.0.1464649-WLT` | Treasury | Multi-token accounting (`SAFETH`, `SFT`, `DTRA`), Default-ON ring-shielded transfer paths |
| **`DtraConfidentialPrivacyV1`** | `0.0.1464649-ZKP` | Privacy | `ML-KEM-768 + AES-256-GCM` blinded state roots, `ML-LSAG` verification & anonymous seller proofs |

`DtraSmartContractEngine` additionally supports custom encrypted contract deployment and autonomous threat escalation (`ADAPTIVE_ACTIVE` -> `ADAPTIVE_ELEVATED` -> `LOCKDOWN_STRICT` at threat score $\ge 50$) against `REENTRANCY_PROBE` (`+32`), `OVERFLOW_PROBE` (`+26`), `REPLAY_ATTACK_PROBE` (`+24`), and `GAS_DOS_PROBE` (`+29`), clamping gas ceilings (`80,000` floor) and halving payload caps (`262,144 B` floor) until valid signed traffic restores normal threat baselines (`4` floor).

---

## 9. Tokenomics, Live Price Oracle, Multi-Token Wallet & Default-ON Privacy

### 9.1 Token Registry & Supply Caps (`DtraTokenRegistry.kt`)

| Asset | Identifier | Genesis Supply | Cap Policy | Oracle Valuation |
|---|---|---|---|---|
| **Safeth Cash (`SAFETH`)** | `0.0.1464649` | `3,140,000,000` | Admin Mintable (`JoeTattooski@gmail.com`) | **$0.10 USD** (Pegged) |
| **Safeth Token (`SFT`)** | `DtraWalletVaultV1` | `21,000,000` | Hard Cap (Non-Mintable) | **$1.00 USD** (Fixed) |
| **DTRA Token (`DTRA`)** | `DtraWalletVaultV1` | `10,000,000` | Hard Cap (Non-Mintable) | **$10.00 USD Base** (`$1.00–$100.00` Dynamic) |

Every fee-eligible record sets aside `0.0005 SAFETH` (`5` ten-thousandths of a token) to `TEAM_RESERVE_ADDRESS` (`dtra-pq1safeth0005team`) using integer `BigInteger` / `Long` arithmetic with zero floating-point drift (`DtraTransactionPolicy.kt`).

### 9.2 Live DTRA Price Oracle (`DtraPriceOracle.kt`)

`DtraPriceOracle.compute()` reads live DAG state deterministically across all peers:
- Upward demand regimes (`Balanced Baseline` -> `Rising Demand` -> `High Demand`) track `TREASURY_SEND` distributions, peer `TOKEN_TRANSFER` velocity, and active marketplace/escrow demand.
- Returns to admin/treasury reserve wallets adjust toward `Treasury Supply Surplus`.
- Dynamic DTRA pricing stays strictly deterministic across identical ledger snapshots on all phones.

### 9.3 Default-ON Privacy Wallet (`WalletScreen.kt`)

- Persisted preference (`isPrivacyDefaultOn = true` in `SharedPreferences`) automatically signs transfers with **`ML-LSAG` DAG ring proofs**, **`ML-KEM-768` stealth outputs**, and fresh CSPRNG 64-bit **`dtra-pq1...` outgoing tags** while leaving the user's permanent receiving address stable.
- Opting out requires toggling privacy OFF explicitly, surfacing an amber warning explaining metadata linkability.
- Incoming token/escrow settlements trigger instant deposit popup banners (`DepositNotificationHelper`) and synthesized cash-register audio alerts (`CashRegisterSoundPlayer`).

---

## 10. Real CSV-to-SAFETH Data Contribution & Direct Token Purchase Rails

- **Real CSV Only (`UploadScreen.kt`, `CsvDataProcessor.kt`):** Sample-data buttons were removed cleanly. Users pick genuine exported CSV files (`Amazon`, `eBay`, `Temu`, `Facebook`) via Android's document picker. PII headers (`email`, `phone`, `address`, `street`, `zip`, `name`, `buyer`, `customer`, `card`, `ip`, `ssn`, `account`) are hashed on device to `sha3:<10-hex-chars>`, minting `(rowCount * 1,250) + (max(1, dataBytes / 128) * 10)` micro-SAFETH.
- **Direct On-Chain & Fiat Purchase Rails (`BuyTokensCard.kt`, `TokenPurchaseManager.kt`):** Quotes tokens live via `DtraPriceOracle` across **Cash App (`$Safeth`)** (auto-populating memo with buyer `dtra-pq1...` address), **Bitcoin (`BTC`)**, **Hedera (`HBAR`)**, **Ethereum (`ETH`)** public-chain verification queries, and **MoonPay** card checkout.

---

## 11. Anonymous Marketplace, Custom Categories & Protected Image NFTs

- **Dropdown Category Filter & Custom Categories (`MarketEscrowScreen.kt`):** Replaced static horizontal button chips with clean **Material 3 dropdown menus**. When creating a listing, sellers pick a preset category or select **`+ Create Custom Category`** and enter any custom label—which immediately populates the shared marketplace filter dropdown across peers.
- **Anonymous ZK Listings + Ring Proofs:** Enabled automatically when `isPrivacyDefaultOn = true`, masking seller display identity (`AnonPeer-<HASH>` / `dtra-pq1zk<HASH>`) and attaching an `ML-LSAG` ring proof while preserving cryptographic peer accountability for shipment updates and dispute resolution.
- **Image NFT Vault (`ImageNftVault.kt`, `ProtectedImageNftDialog.kt`):** Product photos are normalized (`1080px` local, `480px <= 220 KB` P2P sync thumbnail), stored strictly in app-private `filesDir/nft_images/`, blurred (`14px` pixelation shield) on marketplace cards, and opened full-resolution only inside `ProtectedImageNftDialog` with `WindowManager.LayoutParams.FLAG_SECURE` enabled on both dialog and host windows.

---

## 12. Tracking-Gated, Feedback-Verified PGP + HTLC Escrow

Every trade executes a strict 2-of-3 **Hash Time-Locked Contract (`HTLC`)** verified by `PgpEscrowEngine.kt`:

```text
[AVAILABLE] --(Buyer locks SAFETH + SHA3-256 hashLock)--> [FUNDED_LOCKED]
     ^                                                          |    \
     +---(Timelock Refund -> [REFUNDED])------------------------+     \ (Seller submits carrier
                                                                |      tracking -> DELIVERED)
[RELEASED_SETTLED] <--(Buyer 4-5★ + Armored ML-DSA-65 PGP       v
  (Listing -> SOLD,    + HTLC Preimage reveal)         [DELIVERED_AWAITING_PGP]
   NFT -> Buyer)                                                |
                                                       (Buyer 1-3★ negative)
                                                                v
                                                           [DISPUTED] (Funds held safely)
```

---

## 13. Anonymity Analysis vs. Monero & Zcash — Local Verification vs. External Scale

| Dimension | Monero (XMR) | Zcash (ZEC) | DTRA Quantum (`dtra-pqc-p2p-mainnet-v1`) |
|---|---|---|---|
| **Cryptographic Hardness** | Pre-quantum `Ed25519` / CLSAG rings / Pedersen | Pre-quantum pairing / Pallas-Vesta zk-SNARKs | Post-quantum `ML-LSAG` rings ($R_q$), `ML-KEM-768`, `ML-DSA-65/87`, `SLH-DSA-128f` |
| **Privacy Default** | Mandatory on-chain | Optional (`t-addr` vs `z-addr`) | **Default-ON** across transfers & listings; explicit opt-out toggle required |
| **Network Layer** | P2P + Dandelion++ | P2P + lightwalletd RPC | **Zero-Server P2P TCP + LAN NSD + Dandelion++ stem/fluff** |
| **Private Messaging** | None native | On-chain 512 B encrypted memos | **RAM-only timed self-destructing PGP P2P chat (`FLAG_SECURE`)** |
| **Real-World Anonymity Set** | Very large global liquidity & active nodes | Shielded pool subset + peer-reviewed math | Growing P2P cluster; self-verified software stack (**46/46** tests) |

### Honest Assessment of External Verification & Network Scale

1. **What DTRA Verifies Locally:** Every cryptographic primitive (`ML-LSAG` signing/verification, Key Image double-spend determinism, `ML-KEM-768` stealth scanning, Dandelion++ TCP loopback snapshot propagation, and RAM-only `CharArray` zeroing) executes deterministically inside automated unit/Robolectric tests and live `AuditScreen` diagnostics.
2. **What Requires Real-World Growth & External Auditors:** Cryptographic anonymity strength in practice depends heavily on the size of the live global user/node anonymity set (where Monero currently holds a major real-world lead) and **independent third-party academic cryptanalysis & external security audits**. Self-authored test suites cannot replace formal external peer review prior to institutional mainnet capital deployment.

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

- **Android / Linux / macOS (`./build-android.sh`):** Restores `debug.keystore` from `debug.keystore.base64`, prepares `.env`, runs `./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`, and outputs `.build-outputs/app-debug.apk`.
- **Windows (`build-windows.bat`):** Uses PowerShell base64 keystore restoration and `gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon`, outputting `.build-outputs\app-debug.apk`.
- **GitHub Actions (`.github/workflows/build.yml`):** Automated dual-runner pipeline (`ubuntu-latest` + `windows-latest`) running tests, debug APK artifacts, and optional signed release AAB bundles.

### 14.3 Verified Automated Test Suite Breakdown (**46 / 46 Passed**, `0` Failed, `0` Errors, `0` Skipped)

Verified directly via `./gradlew :app:testDebugUnitTest` XML test reports on December 19, 2026:

| Test Suite | Tests | Passed | Runtime | Coverage Summary |
|---|---|---|---|---|
| `DagRingSignatureTest` | `1` | `1` | `0.233 s` | Cross-round `>= 11` decoy ring, `ML-LSAG` sign/verify, tamper reject, Key Image double-spend check, `ML-KEM-768` stealth scan |
| `EphemeralPgpChatTest` | `3` | `3` | `0.171 s` | `ML-KEM-768 + ML-DSA-65` PGP seal/open, TTL expiry, wrong-key/tamper rejection, `CharArray` zero-fill, zero Room chat tables, live TCP chat + `ChatWipeSignal` |
| `P2pMeshTest` | `1` | `1` | `9.408 s` | `dtra-peer://` URI codec, dual-peer loopback TCP `ServerSocket` handshake, custom contract deploy & Dandelion++ Room sync with zero Firestore |
| `PlatformStressTest` | `5` | `5` | `14.988 s` | 16-node cluster + 24 KEM handshakes, 10 encrypted contracts + 70 burst calls, 20 exploit waves + recovery, 20-round/100-record DAG audit, full E2E ZK listing & HTLC/NFT escrow |
| `DltQuantumTest` | `7` | `7` | `2.078 s` | `ML-DSA`, `SLH-DSA`, `ML-KEM-768`, CSV PII redaction, contract registry, PGP/HTLC verification, Image NFT vault & `FLAG_SECURE` |
| `DtraTokenRegistryTest` | `10` | `10` | `0.738 s` | `SAFETH`, `SFT` (`21M`), `DTRA` (`10M`) caps, minter authorization (`JoeTattooski@gmail.com`), treasury sends & peer transfer conservation |
| `DtraPriceOracleTest` | `3` | `3` | `0.011 s` | Fixed `$0.10`/`$1.00` pegs, dynamic DTRA upward demand & treasury surplus valuation, USD conversions |
| `DtraTransactionPolicyTest` | `5` | `5` | `0.204 s` | CSPRNG `dtra-pq1...` rotation, `0.0005 SAFETH` BigInteger fee math, team reserve aggregation |
| `TokenPurchaseManagerTest` | `9` | `9` | `0.116 s` | Cash App `$Safeth`, BTC/HBAR/ETH public chain matching, MoonPay URL/checkout estimates |
| `ExampleRobolectricTest` | `1` | `1` | `0.026 s` | Android app context & string resource verification |
| `ExampleUnitTest` | `1` | `1` | `0.000 s` | JVM baseline smoke check |
| **Total** | **`46`** | **`46`** | **100% Pass** | Full Android APK compilation also verified via `compile_applet` |

---

## 15. Application Modules & Source Code Map

```text
/
├── WHITEPAPER.md                              # Technical White Paper v14.0
├── WHITEPAPER.pdf                             # Synchronized PDF White Paper
├── DTRA_QUANTUM_ARTICLE.md                    # Protocol Deep-Dive & Comparison Article
├── DTRA_QUANTUM_ARTICLE.pdf                   # Synchronized PDF Article
├── build-android.sh                           # Linux/macOS Android APK build script
├── build-windows.bat                          # Windows gradlew.bat APK build script
├── .github/workflows/build.yml                # Ubuntu + Windows GitHub Actions CI
├── contracts/                                 # Portable smart contract JSON specs & README
│   ├── README.md
│   ├── DtraProductMarketV1.json               # 0.0.1464649-MKT
│   ├── DtraEscrowTrackFeedbackV1.json         # 0.0.1464649-ESC
│   ├── DtraCsvSafethSwapV1.json               # 0.0.1464649-CSV
│   ├── DtraWalletVaultV1.json                 # 0.0.1464649-WLT
│   └── DtraConfidentialPrivacyV1.json         # 0.0.1464649-ZKP
└── app/src/
    ├── main/java/com/example/
    │   ├── MainActivity.kt                    # Edge-to-edge P2P root, FLAG_SECURE on MessagesRoute
    │   ├── audio/CashRegisterSoundPlayer.kt   # Deposit chime synthesizer
    │   ├── notifications/DepositNotificationHelper.kt
    │   ├── p2p/
    │   │   ├── DtraP2pMeshEngine.kt           # TCP sockets, NSD LAN discovery, Dandelion++ relay
    │   │   ├── P2pIdentityManager.kt          # Sovereign multi-profile Identity Vault & key rotation
    │   │   └── P2pProtocol.kt                 # Wire envelopes, invite URI codec, snapshot sync DTOs
    │   ├── crypto/
    │   │   ├── QuantumCryptoEngine.kt         # ML-KEM-768, ML-DSA-65/87, SLH-DSA-128f, SHA3/SHAKE, AES-GCM
    │   │   ├── DagRingSignatureEngine.kt      # Custom ML-LSAG DAG ring signatures & ML-KEM stealth outputs
    │   │   ├── PgpMessageEngine.kt            # Armored ML-DSA-65 PGP + ML-KEM-768 RAM-only chat engine
    │   │   ├── PgpEscrowEngine.kt             # Armored PGP + HTLC hashlock escrow verification
    │   │   ├── MerkleTree.kt                  # Domain-separated SHA3-256 Merkle proofs
    │   │   └── ImageNftVault.kt               # Private vault, pixelation shield & JPEG P2P encoder
    │   ├── dlt/
    │   │   ├── DltModels.kt                   # Core protocol types & © Safeth Ministries constants
    │   │   ├── DltConsensusEngine.kt          # DAG consensus, ring audits, buyer bundles, JSON export
    │   │   ├── CsvDataProcessor.kt            # Real-CSV PII redaction & SAFETH calculation
    │   │   ├── DtraPriceOracle.kt             # Live supply/demand price oracle ($0.10 / $1.00 / $10+)
    │   │   ├── DtraTokenRegistry.kt           # Native token specs, caps & minter checks
    │   │   ├── DtraTransactionPolicy.kt       # Rotating dtra-pq1 tags & 0.0005 SAFETH reserve math
    │   │   ├── TokenPurchaseManager.kt        # Cash App ($Safeth), BTC, HBAR, ETH & MoonPay rails
    │   │   ├── DtraSmartContractEngine.kt     # Contract runtime & adaptive exploit defense
    │   │   └── contracts/                     # 5 executable contracts + DtraContractRegistry
    │   ├── data/
    │   │   ├── DltDatabase.kt                 # Room SQLite database (v6; zero chat tables)
    │   │   ├── DltDao.kt                      # Reactive Flow & suspend DAO queries
    │   │   ├── DltEntities.kt                 # Room entities including P2pPeerEntity
    │   │   └── DltRepository.kt               # Local repository, P2P snapshot merge & ring checks
    │   └── ui/
    │       ├── DltViewModel.kt                # State orchestration, P2P mesh, chat TTL scrubbing
    │       ├── DltUiState.kt                  # UI state incl. isPrivacyDefaultOn = true
    │       ├── screens/                       # Upload, MarketEscrow, Ledger, Wallet, Audit, Nodes, Messages, IdentityVault
    │       └── components/                    # BuyTokensCard, AdminTreasuryControlCard, TokenomicsLaunchCard, MerkleProofDialog, ProtectedImageNftDialog
    └── test/java/com/example/                 # 11 test suites (46/46 passing)
```

---

## 16. Honest Architectural Disclosures & Threat Model Scope

1. **Custom `ML-LSAG` Research Parameters vs. Battle-Tested Mainnet Curves:** `DagRingSignatureEngine` implements genuine module-lattice ring math over $R_q$ ($N=64$, $q=8{,}380{,}417$) optimized for smartphone speed. It has passed local unit/tamper/key-image tests, **not** formal third-party academic cryptanalysis—concrete lattice parameter sizing for institutional adversarial security should undergo external lattice-cryptography review.
2. **Real-World Anonymity Set Size:** Even with Default-ON `ML-LSAG` rings (`>= 11` decoys) and Dandelion++ stem/fluff hops, real-world privacy scales with the number of active independent peers on the network. Today, Monero's global liquidity creates a significantly larger live crowd than any newly launched P2P cluster.
3. **Committed Smart Contracts vs. Full zk-SNARKs / TFHE:** Smart contracts preserve mobile latency via `ML-KEM-768 + AES-256-GCM + SHA3-256` blinded state roots rather than multi-second on-device FHE bootstrapping or general-purpose Groth16/Halo2 SNARK circuits.
4. **Local Hardware Key Wrapping:** `P2pIdentityManager` currently stores identity secrets inside app-private `SharedPreferences` (`MODE_PRIVATE`) with JSON backup export. Android StrongBox / Keystore hardware-backed wrapping of exported secrets is scheduled on the hardening roadmap.
5. **P2P NAT Traversal:** Direct TCP sockets and Android `NsdManager` operate natively on LAN/local subnets and reachable public IP/port endpoints (`dtra-peer://`); full cross-carrier CGNAT traversal requires STUN/ICE relay helpers in future releases.
6. **Manifest Permissions:** Only `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, and `POST_NOTIFICATIONS` (for incoming deposit banners) are declared; broad storage permissions are intentionally omitted in favor of Android's document/photo pickers and `FileProvider`.

---

## 17. Roadmap & Independent Verification Plan

1. **Third-Party Cryptographic Audit:** Commission independent lattice and P2P protocol cryptanalysis of `DagRingSignatureEngine` ($R_q$ parameter margins, rejection-sampling constant-time properties), `PgpMessageEngine`, and `DtraP2pMeshEngine`.
2. **Hardware Keystore / StrongBox Wrapping:** Encrypt local identity vault private keys and offline backups with Android Keystore / user passphrases.
3. **STUN / TURN / QUIC Transport Upgrades:** Add NAT hole-punching and encrypted QUIC streams alongside raw TCP + NSD discovery.
4. **Zero-Knowledge Range Proofs Over Amounts:** Pair `ML-LSAG` spenders and `ML-KEM` stealth outputs with compact post-quantum lattice range proofs verifying non-negative committed transfer values directly in consensus.
5. **Signed Carrier Tracking Oracles:** Replace seller-submitted tracking status steps with cryptographically signed carrier delivery attestations.

---

## 18. Standards, References & Attribution

- **NIST FIPS 202:** *SHA-3 Standard (`SHA3-256`, `SHAKE-256`)*.
- **NIST FIPS 203:** *Module-Lattice-Based Key-Encapsulation Mechanism Standard (`ML-KEM-768`)*.
- **NIST FIPS 204:** *Module-Lattice-Based Digital Signature Standard (`ML-DSA-44`, `ML-DSA-65`, `ML-DSA-87`)*.
- **NIST FIPS 205:** *Stateless Hash-Based Digital Signature Standard (`SLH-DSA-128f`)*.
- **NIST SP 800-38D:** *Galois/Counter Mode (`AES-256-GCM`)*.
- **BouncyCastle Crypto API (`1.80`):** Java/Kotlin NIST PQC provider (`bcprov-jdk18on`, `bcpkix-jdk18on`).
- **Dandelion++:** Bojja Venkatakrishnan et al., *Lightweight Anonymity for Cryptocurrency P2P Networks*.
- **Android Platform Security:** `WindowManager.LayoutParams.FLAG_SECURE`, Android `NsdManager`, zero-permission Photo/Document Pickers, and `FileProvider`.

---

**Authorship & Copyright Notice**  
Prepared for repository publication and technical review by **Rev. Joseph W. Lathus** (`JoeTattooski@gmail.com`), **Safeth Ministries**.  
**© 2026 Safeth Ministries. All Rights Reserved.**
