# DTRA Quantum DAG Smart Contracts
Copyright © Safeth Ministries • All Rights Reserved

This directory contains the specification, ABI, and bytecode envelope artifacts for the quantum-resistant, encrypted smart contracts deployed on the **DTRA Quantum Distributed Ledger Technology (DLT)**.

## Security & Architectural Guarantees
1. **Post-Quantum Cryptography (NIST Compliant)**:
   - Authentication & Signatures: **NIST FIPS 204 ML-DSA-65 / ML-DSA-87** and **SLH-DSA-128F** (NIST FIPS 205).
   - Key Encapsulation: **NIST FIPS 203 ML-KEM-768**.
   - Hashing & Digests: **NIST FIPS 202 SHA3-256**.
2. **Encrypted Bytecode & State Envelopes**:
   - Every deployed contract is encrypted with an **ML-KEM-768 + AES-256-GCM** envelope.
   - Contract storage and state roots are maintained as encrypted ciphertexts on the public DAG ledger.
3. **Usable While Encrypted (Homomorphic Blind State Evaluation)**:
   - Contracts are fully executable and verifiable while encrypted (`isUsableWhileEncrypted = true`).
    - DAG validator nodes evaluate encrypted state transitions and verify ML-LSAG DAG ring proofs, SHA3-256 commitments, and ML-KEM-768 stealth proofs without exposing private inputs or plaintext secrets.

---

## Smart Contract Manifest (v2.0.0 — Sovereign P2P Mainnet)

| Contract Name | Address | Category | Key Functions & Guarantees |
|---|---|---|---|
| **DtraProductMarketV1** | `0.0.1464649-MKT` | Marketplace & NFTs | Default-ON `isAnonymous`, custom merchant categories + core presets, `FLAG_SECURE` Product Image NFT minting (`mintProductImageNft`), `createListing` with optional ML-LSAG DAG ring proofs. |
| **DtraEscrowTrackFeedbackV1** | `0.0.1464649-ESC` | Escrow & Logistics | `lockFundsInEscrow`, `updateTrackingDelivered`, `releaseEscrowOnFeedback` (with `wipeEphemeralChat` RAM signal), and `refundEscrow` timelock refunds via Sovereign P2P HTLC. |
| **DtraCsvSafethSwapV1** | `0.0.1464649-CSV` | Contribution & Mint | Real user CSV only (rejects synthetic samples), `swapCsvForSafeth`, `verifyDatasetAntiReplay`, SHA3-256 PII redaction & duplicate digest blocking. |
| **DtraWalletVaultV1** | `0.0.1464649-WLT` | Multi-Token Treasury | Admin one-click **`launchAllTokensGenesis`**, `launchTokenGenesis`, `mintTokenSupply`, `treasurySend`, Default-ON private `transferToken` / `peerTokenTransfer`, and `DtraPriceOracle` USD anchors. |
| **DtraConfidentialPrivacyV1** | `0.0.1464649-ZKP` | Confidentiality & ZK | **`verifyDagRingTransfer`** (ML-LSAG key-image double-spend blocking), **`verifyEphemeralPgpSession`** (RAM-only `FLAG_SECURE` PGP chat attestation), `verifyAnonymousSaleProof`, `executeHomomorphicBlindTransition`. |

---

## Kotlin Source Code
The executable implementations are located in:
`app/src/main/java/com/example/dlt/contracts/`
- `DtraSmartContract.kt` (Base interface & execution engine models)
- `DtraProductMarketContract.kt`
- `DtraEscrowFeedbackContract.kt`
- `DtraCsvSwapContract.kt`
- `DtraWalletVaultContract.kt`
- `DtraConfidentialPrivacyContract.kt`
- `DtraContractRegistry.kt`
