# DTRA Quantum DAG Smart Contracts (v2.1.0)
Copyright © Safeth Ministries • All Rights Reserved

This directory contains the specification, ABI, and bytecode envelope artifacts for the quantum-resistant, encrypted smart contracts deployed on the **DTRA Quantum Distributed Ledger Technology (DLT)**.

## Security & Privacy Hardening Guarantees (v2.1.0 — P0–P3)
1. **Post-Quantum Cryptography & Primary Hash-Ring (NIST Compliant)**:
   - Authentication & Signatures: **NIST FIPS 204 ML-DSA-65 / ML-DSA-87** and **SLH-DSA-128F** (NIST FIPS 205).
   - Key Encapsulation: **NIST FIPS 203 ML-KEM-768**.
   - Hashing & Primary Ring: **NIST FIPS 202 SHA3-256** + primary first-principles **`DTRA-HASH-RING-PRIMARY-SHA3-V1`** binding (binds `samplerVersion`; legacy fallback supported).
2. **Canonical Per-Coin Nullifiers & Scaled Rings (P0-1 / P0-2 / P0-3)**:
   - `spendNonce = SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)` — no user-supplied nonce accepted.
   - Strict separation between **`SPEND`** rings (ledger-verifiable unspent outputs of matching asset) and **`ATTESTATION`** rings (validator/metadata identities).
   - Deterministic gamma/age-matched decoy sampling (`GAMMA-AGE-V1`, `shape=19.28`, `rate=1.61` — inherited Monero prior pending `>= 500` global / `>= 200` per-bucket DTRA testnet samples via `GammaCalibrationTool`).
   - **Dynamic ring size scaling:** `16 min / 32 target` @ 2,000 pool, scaling logarithmically up to **`128`** as the pool grows (per-spend anonymity >= Monero).
3. **Amount Privacy & Unified Anonymity Pool (LaBRADOR Range Proofs LIVE)**:
   - **LaBRADOR Lattice Range Proofs LIVE (`verifyLatticeRangeProof`)**: ZK proof of $v \in [0, 2^{64}-1]$ and exact value balance over Module-LWE commitments without revealing amounts.
   - **Unified Single Pool per Asset**: Eliminates the bucket partition concern; all unspent outputs of an asset share a single anonymity pool. Discrete denomination bucket conservation remains supported for legacy transfers.
4. **Hardened P2P & Onion Rendezvous Transport (P1-5 / P1-6 / P1-7)**:
   - Dandelion++ removes `originPeerId`, uses rotating per-hop `rendezvousTag`, randomized stem length (`2..4`) & hop delay, fixed-bucket packet padding, and **`STEM-CAPTURE UPPER_BOUND`** `ε ≤ 1 - (1 - k/N)^h` (stem-hop capture only; excludes timing correlation, fluff-phase correlation & non-uniform topologies).
   - Shareable invite URIs emit `dtra-peer://<v3onion>.onion:<port>?rdv=...` with zero raw IP leakage; outbound `.onion`/`.b32.i2p` sockets route via local Tor (`:9050`) or I2P (`:4447`) SOCKS5 when reachable (honestly reported as `PENDING_TRANSPORT` otherwise).
5. **Marketplace, Escrow & Keystore Hardening (P2-8 / P2-9 / P3-11)**:
   - Salted SHA3-256 tracking hash commitments (`tracking_hash=...`) and ML-KEM-768 preimage sealing; plaintext tracking never hits ledger blocks or P2P snapshots, and **all tracking data is automatically deleted upon positive feedback**.
   - Per-trade ephemeral listing keys on anonymous marketplace listings.
   - Android Keystore/StrongBox AES-256-GCM identity vault wrapper (graceful fallback on non-Keystore JVM tests), `PBKDF2WithHmacSHA256` + AES-256-GCM encrypted export, and opt-in view-key delegation defaulting strictly OFF.

---

## Smart Contract Manifest (v2.1.0 — Sovereign P2P Mainnet)

| Contract Name | Address | Category | Key Functions & Guarantees |
|---|---|---|---|
| **DtraProductMarketV1** | `0.0.1464649-MKT` | Marketplace & NFTs | Default-ON `isAnonymous`, **per-trade ephemeral listing keys**, custom merchant categories, `FLAG_SECURE` Product Image NFTs (`mintProductImageNft`), `createListing` with canonical ML-LSAG v2 attestation proofs. |
| **DtraEscrowTrackFeedbackV1** | `0.0.1464649-ESC` | Escrow & Logistics | `lockFundsInEscrow`, `updateTrackingDelivered` (**salted SHA3-256 tracking hash commitment — zero plaintext tracking**), `releaseEscrowOnFeedback` (**auto-deletes all tracking data** + `wipeEphemeralChat` RAM signal), and `refundEscrow`. |
| **DtraCsvSafethSwapV1** | `0.0.1464649-CSV` | Contribution & Mint | Real user CSV only, `swapCsvForSafeth`, `verifyDatasetAntiReplay`, SHA3-256 PII redaction & duplicate digest blocking. |
| **DtraWalletVaultV1** | `0.0.1464649-WLT` | Multi-Token Treasury | Admin one-click **`launchAllTokensGenesis`**, `launchTokenGenesis`, `mintTokenSupply`, `treasurySend`, Default-ON private `transferToken` / `peerTokenTransfer` with denomination bucket metadata & `DtraPriceOracle` USD anchors. |
| **DtraConfidentialPrivacyV1** | `0.0.1464649-ZKP` | Confidentiality & ZK | **`verifyDagRingTransfer`** (canonical nullifier + Primary SHA3-256 Hash-Ring + ML-LSAG v2), **`verifyLatticeRangeProof`** (LaBRADOR arbitrary hidden amounts & unified single pool), **`verifyBucketConservation`**, **`verifyEphemeralPgpSession`**, `verifyAnonymousSaleProof`, `executeHomomorphicBlindTransition`. |

---

## Redeployment & Runtime Reset
On mainnet (`isMainnetMode = true`), **Threshold Reset & Redeploy 5 SC (3/4 Devices)** in **Wallet → Admin Control Wallet** requires **3-of-4 DISTINCT live P2P device peer PQC signatures** (`DTRA-THRESHOLD-RESET-V2`, deduplicated by `devicePeerId` and network endpoint; a `devicePeerId` vote is only accepted if currently established as a live P2P peer, and local validators or multiple profiles on 1 endpoint count as **1 vote**) before clearing cached contract runtime state (`spentKeyImages`, `seenDatasetDigests`, adaptive gas limits) and re-committing fresh v2.1.0 launch records. Single-device bypass (`isMainnetMode = false`) is dev/test-only (`DEV_ONLY_UNPROTECTED_RESET`). Audit packet: `docs/EXTERNAL_AUDIT_PACKET.md` (IACR ePrint & NIST PQC Forum tracks; receipt anchor path to `PASS`).
