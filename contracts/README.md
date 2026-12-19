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

## Smart Contract Manifest

| Contract Name | Address | Category | Functions & Specifications |
|---|---|---|---|
| **DtraProductMarketV1** | `0.0.1464649-MKT` | Marketplace & NFTs | Physical & digital products (Books, Electronics, Games, TVs, and custom categories), anti-screenshot Product Image NFT minting (`FLAG_SECURE`), copyright provenance. |
| **DtraEscrowTrackFeedbackV1** | `0.0.1464649-ESC` | Escrow & Logistics | 2-of-3 HTLC escrow funds locked on hold until carrier tracking confirms `PACKAGE_DELIVERED` and buyer posts positive feedback (4–5★) + PGP release signature. |
| **DtraCsvSafethSwapV1** | `0.0.1464649-CSV` | Contribution & Mint | SHA3-256 PII-redacted real user CSV dataset contributions, anti-replay guards, and instant SAFETH Cash (0.0.1464649) minting. |
| **DtraWalletVaultV1** | `0.0.1464649-WLT` | Multi-Token Treasury | Balances, deposits, and transfers for **SAFETH Cash**, **SAFETH Token**, and **DTRA Token** across quantum addresses. |
| **DtraConfidentialPrivacyV1** | `0.0.1464649-ZKP` | Confidentiality & ZK | Encrypted smart contract execution, anonymous merchant marketplace sales, and ML-LSAG DAG ring + ML-KEM-768 stealth proofs. |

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
