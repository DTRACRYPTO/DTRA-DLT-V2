package com.example.dlt.contracts

import com.example.dlt.DtraContractModule
import com.example.dlt.DtraDeployedContract
import com.example.dlt.ValidatorNode

object DtraContractRegistry {

    val productMarketContract = DtraProductMarketContract()
    val escrowFeedbackContract = DtraEscrowFeedbackContract()
    val csvSwapContract = DtraCsvSwapContract()
    val walletVaultContract = DtraWalletVaultContract()
    val confidentialPrivacyContract = DtraConfidentialPrivacyContract()
    val hashDeltaContract = DtraHashDeltaContract()

    val allContracts: List<DtraSmartContract> = listOf(
        productMarketContract,
        escrowFeedbackContract,
        csvSwapContract,
        walletVaultContract,
        confidentialPrivacyContract
    )

    fun findByAddress(address: String): DtraSmartContract? {
        val clean = address.trim()
        if (hashDeltaContract.contractAddress.equals(clean, ignoreCase = true)) {
            return hashDeltaContract
        }
        return allContracts.find { it.contractAddress.equals(clean, ignoreCase = true) }
    }

    fun findByModule(module: DtraContractModule): DtraSmartContract {
        return when (module) {
            DtraContractModule.MARKET_PRODUCT_NFT -> productMarketContract
            DtraContractModule.ESCROW_TRACKING_PGP -> escrowFeedbackContract
            DtraContractModule.CSV_SAFETH_EXCHANGE -> csvSwapContract
            DtraContractModule.WALLET_MULTI_TOKEN -> walletVaultContract
            DtraContractModule.ZK_CONFIDENTIAL_PRIVACY -> confidentialPrivacyContract
        }
    }

    fun resetAllRuntimeState() {
        allContracts.forEach { it.resetRuntimeState() }
    }

    fun deployAll(caller: ValidatorNode, consensusRound: Long): List<DtraDeployedContract> {
        return allContracts.map { it.deploy(caller, consensusRound) }
    }
}
