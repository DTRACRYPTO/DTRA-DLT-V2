package com.example.data

import android.content.Context
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import com.example.dlt.formatSafeth
import com.example.p2p.PeerWalletSummary
import com.example.p2p.SovereignP2pIdentity
import java.math.BigInteger
import java.util.Locale

/**
 * Deterministic multi-account relational SQL balance & ledger-entry engine.
 *
 * Replays the full chronological DAG (confirmed blocks + pending mempool records + escrows)
 * to materialize accurate balances for EVERY local profile, paired P2P peer (e.g., Sovereign Node 2),
 * and external address across app restarts and APK upgrades.
 */
object DltBalanceEngine {

    private val TEN_THOUSAND = BigInteger.valueOf(10_000L)
    private val TEN = BigInteger.TEN

    data class AccountMeta(
        val accountId: String,
        val displayName: String,
        val walletAddress: String,
        val ownedAddresses: Set<String>,
        val isAdminWallet: Boolean
    )

    data class ComputationResult(
        val walletBalances: List<WalletBalanceEntity>,
        val ledgerEntries: List<BalanceLedgerEntryEntity>,
        val accountsById: Map<String, AccountMeta>
    )

    private data class MutableAccountState(
        val accountId: String,
        val displayName: String,
        val walletAddress: String,
        val ownedAddresses: MutableSet<String>,
        val isAdminWallet: Boolean
    )

    private data class CustomTokenMeta(
        val symbol: String,
        val isMintable: Boolean,
        val maxCap: BigInteger?,
        val issuerKeySha3: String
    )

    private data class DexEscrowMeta(
        val symbol: String,
        var remainingAmount: BigInteger,
        val sellerAddress: String,
        val settlementQuoteSymbol: String,
        val isTreasuryBacked: Boolean
    )

    fun loadKnownAddressesForProfile(
        appContext: Context,
        profile: SovereignP2pIdentity,
        otherMainAddresses: Set<String>
    ): Set<String> {
        val prefs = appContext.getSharedPreferences(
            "dtra_wallet_addrs_${profile.peerId.take(28)}",
            Context.MODE_PRIVATE
        )
        return buildSet {
            val main = profile.mainWalletAddress.trim().lowercase(Locale.US)
            if (main.isNotEmpty()) add(main)
            prefs.getString("active_random_address", null)
                ?.trim()
                ?.lowercase(Locale.US)
                ?.takeIf { it.startsWith("dtra-pq1") && it !in otherMainAddresses }
                ?.let(::add)
            prefs.getStringSet("known_random_addresses", emptySet())
                ?.forEach { raw ->
                    val clean = raw.trim().lowercase(Locale.US)
                    if (clean.startsWith("dtra-pq1") && clean !in otherMainAddresses) add(clean)
                }
        }
    }

    fun computeAllAccounts(
        appContext: Context,
        blocks: List<LedgerBlock>,
        pendingRecords: List<LedgerRecord>,
        validators: List<ValidatorNode>,
        localProfiles: List<SovereignP2pIdentity>,
        peers: List<PeerWalletSummary>,
        escrows: List<EscrowTransaction>,
        pinnedAdminKeySha3s: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): ComputationResult {
        val effectivePins = (pinnedAdminKeySha3s + DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3)
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()

        val sortedBlocks = blocks.sortedWith(
            compareBy<LedgerBlock> { it.index }
                .thenBy { it.consensusTimestampMillis }
                .thenBy { it.blockHash }
        )
        val pendingBlockIndex = (sortedBlocks.maxOfOrNull { it.index } ?: 0) + 1
        val nextPendingRound = (sortedBlocks.maxOfOrNull { it.consensusRound } ?: 0L) + 1L

        val validatorsById = validators.associateBy { it.id }

        // Determine genesis owner uid fallback if no explicit pin exists
        val genesisOwnerUid = if (effectivePins.isEmpty()) {
            sortedBlocks.asSequence()
                .flatMap { it.records.asSequence() }
                .firstOrNull { !it.isTampered && it.recordType == RecordType.TOKEN_LAUNCH }
                ?.let { validatorsById[it.signerNodeId]?.ownerUid?.takeIf(String::isNotBlank) }
        } else null

        val allKnownProfileAndPeerMainAddrs = buildSet {
            localProfiles.forEach { prof ->
                prof.mainWalletAddress.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
            }
            peers.forEach { p ->
                p.walletAddress.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
            }
        }

        val accountsById = linkedMapOf<String, MutableAccountState>()
        val addressToAccountId = linkedMapOf<String, String>()

        fun registerAddressMapping(addrRaw: String, accountId: String) {
            val clean = addrRaw.trim().lowercase(Locale.US)
            if (!DtraTransactionPolicy.isValidDtraAddress(clean)) return
            accountsById[accountId]?.ownedAddresses?.add(clean)
            if (clean !in addressToAccountId) {
                addressToAccountId[clean] = accountId
            }
        }

        // 1. Register every local profile with its known addresses
        for (profile in localProfiles) {
            val mainNorm = profile.mainWalletAddress.trim().lowercase(Locale.US)
            val otherMains = (allKnownProfileAndPeerMainAddrs - mainNorm)
            val knownAddrs = loadKnownAddressesForProfile(appContext, profile, otherMains).toMutableSet()

            // Harvest historical tx_addr / from addresses generated by validators belonging strictly to this profile
            val profileNodeIds = validators.filter {
                (it.ownerUid.isNotBlank() && it.ownerUid == profile.peerId) ||
                    (localProfiles.size == 1 && (it.ownerUid.isBlank() || it.ownerUid == "local_peer") && it.isLocalDeviceNode)
            }.map { it.id }.toSet()

            if (profileNodeIds.isNotEmpty()) {
                for (blk in sortedBlocks) {
                    for (rec in blk.records) {
                        if (rec.isTampered || rec.signerNodeId !in profileNodeIds) continue
                        DtraTransactionPolicy.parseTxAddress(rec)?.trim()?.lowercase(Locale.US)
                            ?.takeIf { it.startsWith("dtra-pq1") && it !in otherMains }
                            ?.let { knownAddrs.add(it) }
                        if (rec.recordType == RecordType.TOKEN_TRANSFER) {
                            DtraTokenRegistry.parsePayloadField(rec.payload, "from")
                                ?.trim()?.lowercase(Locale.US)
                                ?.takeIf { it.startsWith("dtra-pq1") && it !in otherMains }
                                ?.let { knownAddrs.add(it) }
                        }
                    }
                }
            }

            val profileFp = DtraTokenRegistry.computePublicKeySha3(profile.pgpPublicKeyBase64)
            val isAdmin = when {
                DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty() ->
                    DtraTokenRegistry.isAuthorizedAdminKey(profile.pgpPublicKeyBase64)
                effectivePins.isNotEmpty() ->
                    profileFp.isNotEmpty() && profileFp in effectivePins
                genesisOwnerUid != null ->
                    profile.peerId == genesisOwnerUid
                else ->
                    profile.isTreasuryAdmin
            }

            val state = MutableAccountState(
                accountId = profile.peerId,
                displayName = profile.displayAlias.ifBlank { profile.peerId },
                walletAddress = profile.mainWalletAddress.trim(),
                ownedAddresses = knownAddrs,
                isAdminWallet = isAdmin
            )
            accountsById[profile.peerId] = state
            // Register main address first so primary mappings win unequivocally
            if (mainNorm.isNotEmpty()) {
                addressToAccountId[mainNorm] = profile.peerId
            }
            knownAddrs.forEach { addr ->
                if (addr !in addressToAccountId) {
                    addressToAccountId[addr] = profile.peerId
                }
            }
        }

        // 2. Register paired / remote P2P peers (including Sovereign Node 2 etc.)
        for (peer in peers) {
            val mainNorm = peer.walletAddress.trim().lowercase(Locale.US)
            if (peer.userId in accountsById) {
                if (mainNorm.isNotEmpty()) registerAddressMapping(mainNorm, peer.userId)
                continue
            }
            if (mainNorm.isNotEmpty() && mainNorm in addressToAccountId) continue

            val peerFp = DtraTokenRegistry.computePublicKeySha3(peer.pgpPublicKeyBase64)
            val isAdmin = if (effectivePins.isNotEmpty()) {
                peerFp.isNotEmpty() && peerFp in effectivePins
            } else {
                genesisOwnerUid != null && peer.userId == genesisOwnerUid
            }
            val addrs = if (mainNorm.isNotEmpty()) mutableSetOf(mainNorm) else mutableSetOf()
            val state = MutableAccountState(
                accountId = peer.userId,
                displayName = peer.displayName.ifBlank { peer.userId },
                walletAddress = peer.walletAddress.trim(),
                ownedAddresses = addrs,
                isAdminWallet = isAdmin
            )
            accountsById[peer.userId] = state
            if (mainNorm.isNotEmpty()) {
                addressToAccountId[mainNorm] = peer.userId
            }
        }

        fun ensureAddressAccount(rawAddr: String): String? {
            val clean = rawAddr.trim()
            val norm = clean.lowercase(Locale.US)
            if (!DtraTransactionPolicy.isValidDtraAddress(norm)) return null
            addressToAccountId[norm]?.let { return it }
            val extId = norm
            val state = MutableAccountState(
                accountId = extId,
                displayName = "Peer (${clean.take(14)}…)",
                walletAddress = clean,
                ownedAddresses = mutableSetOf(norm),
                isAdminWallet = false
            )
            accountsById[extId] = state
            addressToAccountId[norm] = extId
            return extId
        }

        // Discover any additional addresses mentioned in records or escrows so every participant has a DB row
        val allRecordsSeq = sortedBlocks.asSequence().flatMap { it.records.asSequence() } +
            pendingRecords.asSequence()
        for (rec in allRecordsSeq) {
            if (rec.isTampered) continue
            listOf("to", "from", "issuer_addr", "seller_addr", "buyer_addr").forEach { field ->
                DtraTokenRegistry.parsePayloadField(rec.payload, field)?.let { ensureAddressAccount(it) }
            }
        }
        for (esc in escrows) {
            ensureAddressAccount(esc.buyerAddress)
            ensureAddressAccount(esc.sellerAddress)
        }

        val adminAccount = accountsById.values.firstOrNull { it.isAdminWallet }
        val normalizedAdminAddrs = accountsById.values
            .filter { it.isAdminWallet }
            .flatMap { it.ownedAddresses }
            .toSet()

        // Chronological replay structures
        val adminSupplies = linkedMapOf<String, BigInteger>()
        val adminDistributed = linkedMapOf<String, BigInteger>()
        val launchedNative = linkedMapOf<String, Boolean>()
        val peerWholeBalances = mutableMapOf<Pair<String, String>, BigInteger>() // (symbol, addrNorm) -> whole
        val customTokens = linkedMapOf<String, CustomTokenMeta>()
        val customSupplies = linkedMapOf<String, BigInteger>()
        val dexEscrows = linkedMapOf<String, DexEscrowMeta>()
        val safethMicroDeltaByAccount = mutableMapOf<String, BigInteger>()
        val ledgerEntries = mutableListOf<BalanceLedgerEntryEntity>()
        val seenKeyImages = HashSet<String>()

        var lockedGenesisAdminKeySha3: String? = null
        var lockedGenesisClusterPrefix: String? = null
        var lockedGenesisOwnerUid: String? = null
        var lockedGenesisEmbeddedSha3: String? = null

        fun signerKeyMatchesAdmin(rec: LedgerRecord, allowLockFirstLaunch: Boolean): Boolean {
            if (validatorsById.isEmpty() && effectivePins.isEmpty()) return true
            val embeddedSha3 = DtraTokenRegistry.extractVerifiedEmbeddedAdminKeySha3(rec.payload)
            if (effectivePins.isNotEmpty()) {
                val signer = validatorsById[rec.signerNodeId]
                val signerKeySha3 = signer?.let { DtraTokenRegistry.computePublicKeySha3(it.sigPublicKeyBase64) }.orEmpty()
                if (signerKeySha3.isNotEmpty() && signerKeySha3 in effectivePins) return true
                if (embeddedSha3 != null && embeddedSha3 in effectivePins) return true
                if (allowLockFirstLaunch && rec.recordType == RecordType.TOKEN_LAUNCH) return true
                return false
            }
            val signer = validatorsById[rec.signerNodeId]
            val signerKeySha3 = signer?.let { DtraTokenRegistry.computePublicKeySha3(it.sigPublicKeyBase64) }.orEmpty()
            val signerClusterPrefix = signer?.id?.substringBefore("_node_", missingDelimiterValue = "")?.takeIf { it.isNotEmpty() }
            val signerOwnerUid = signer?.ownerUid?.trim().orEmpty()

            if (lockedGenesisEmbeddedSha3 != null && embeddedSha3 != null) {
                return embeddedSha3 == lockedGenesisEmbeddedSha3
            }
            if (lockedGenesisAdminKeySha3 != null) {
                if (signer == null) return true
                if (signerKeySha3 == lockedGenesisAdminKeySha3) return true
                if (lockedGenesisOwnerUid != null && lockedGenesisOwnerUid != "local_peer" && signerOwnerUid == lockedGenesisOwnerUid) {
                    return true
                }
                if (lockedGenesisClusterPrefix != null && signerClusterPrefix == lockedGenesisClusterPrefix) {
                    return true
                }
                return false
            }
            return if (allowLockFirstLaunch) {
                if (signerKeySha3.isNotEmpty()) lockedGenesisAdminKeySha3 = signerKeySha3
                if (!signerClusterPrefix.isNullOrEmpty()) lockedGenesisClusterPrefix = signerClusterPrefix
                if (signerOwnerUid.isNotEmpty() && signerOwnerUid != "local_peer") lockedGenesisOwnerUid = signerOwnerUid
                if (embeddedSha3 != null) lockedGenesisEmbeddedSha3 = embeddedSha3
                true
            } else {
                false
            }
        }

        fun resolveSenderAccountId(rec: LedgerRecord): String? {
            val fromAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "from")?.trim()?.lowercase(Locale.US)
            if (!fromAddr.isNullOrEmpty()) {
                addressToAccountId[fromAddr]?.let { return it }
            }
            val node = validatorsById[rec.signerNodeId]
            val nodeOwner = node?.ownerUid?.trim().orEmpty()
            if (nodeOwner.isNotEmpty() && nodeOwner in accountsById) {
                return nodeOwner
            }
            if (localProfiles.size == 1 && node?.isLocalDeviceNode == true && (nodeOwner.isEmpty() || nodeOwner == "local_peer")) {
                return localProfiles.first().peerId
            }
            val txAddr = DtraTransactionPolicy.parseTxAddress(rec)?.trim()?.lowercase(Locale.US)
            if (!txAddr.isNullOrEmpty()) {
                addressToAccountId[txAddr]?.let { return it }
            }
            return null
        }

        fun totalAccountWholeForSymbol(account: MutableAccountState, symbol: String): BigInteger {
            val cleanSym = symbol.uppercase(Locale.US)
            val isNative = DtraTokenRegistry.allSpecs.any { it.symbol.equals(cleanSym, ignoreCase = true) }
            if (account.isAdminWallet && isNative) {
                val launched = launchedNative[cleanSym] == true
                if (!launched) return BigInteger.ZERO
                return (adminSupplies[cleanSym] ?: BigInteger.ZERO)
                    .subtract(adminDistributed[cleanSym] ?: BigInteger.ZERO)
                    .max(BigInteger.ZERO)
            }
            var sum = BigInteger.ZERO
            for (addr in account.ownedAddresses) {
                sum = sum.add(peerWholeBalances[cleanSym to addr] ?: BigInteger.ZERO)
            }
            return sum
        }

        fun totalAccountSafethTenThousandths(account: MutableAccountState): BigInteger {
            val baseWhole = totalAccountWholeForSymbol(account, DtraTokenRegistry.SAFETH_CASH.symbol)
            val microDelta = safethMicroDeltaByAccount[account.accountId] ?: BigInteger.ZERO
            return baseWhole.multiply(TEN_THOUSAND).add(microDelta).max(BigInteger.ZERO)
        }

        fun recordLedgerEntry(
            entrySuffix: String,
            rec: LedgerRecord,
            blockIdx: Int,
            consensusRound: Long,
            account: MutableAccountState?,
            fallbackAddr: String,
            symbol: String,
            deltaTenThousandths: BigInteger,
            counterpartyAddr: String,
            memo: String
        ) {
            val accId = account?.accountId ?: fallbackAddr.lowercase(Locale.US)
            val addr = account?.walletAddress?.ifBlank { fallbackAddr } ?: fallbackAddr
            val dispName = account?.displayName ?: "Peer (${addr.take(12)}…)"
            val balanceAfter = if (account != null && symbol.equals(DtraTokenRegistry.SAFETH_CASH.symbol, ignoreCase = true)) {
                totalAccountSafethTenThousandths(account)
            } else if (account != null) {
                totalAccountWholeForSymbol(account, symbol).multiply(TEN_THOUSAND)
            } else {
                (peerWholeBalances[symbol.uppercase(Locale.US) to addr.lowercase(Locale.US)] ?: BigInteger.ZERO)
                    .multiply(TEN_THOUSAND)
            }
            ledgerEntries.add(
                BalanceLedgerEntryEntity(
                    entryId = "${rec.id}_$entrySuffix",
                    recordId = rec.id,
                    blockIndex = blockIdx,
                    consensusRound = consensusRound,
                    accountId = accId,
                    walletAddress = addr,
                    displayName = dispName,
                    symbol = symbol.uppercase(Locale.US),
                    deltaTenThousandths = deltaTenThousandths.toString(),
                    balanceAfterTenThousandths = balanceAfter.toString(),
                    counterpartyAddress = counterpartyAddr,
                    entryType = rec.recordType.name,
                    memo = memo.take(140),
                    timestampMillis = rec.timestampMillis
                )
            )
        }

        fun processRecord(rec: LedgerRecord, blockIdx: Int, consensusRound: Long) {
            if (rec.isTampered) return
            val ki = rec.keyImage?.trim()
            if (!ki.isNullOrEmpty() && !seenKeyImages.add(ki)) {
                // Double-spend guard: never replay a duplicate ZK ring key image
                return
            }
            val isSeededGenesis = rec.blockIndex in 1..2 || rec.payload.contains("seeded_genesis=true")
            val feeUnits = if (isSeededGenesis) 0L else DtraTransactionPolicy.parseTeamFeeUnits(rec)
            val feeChargedTypes = setOf(
                RecordType.CSV_CONTRIBUTION,
                RecordType.SAFETH_TRANSFER,
                RecordType.ESCROW_LOCK,
                RecordType.ESCROW_RELEASE,
                RecordType.ESCROW_REFUND,
                RecordType.MARKET_LISTING,
                RecordType.NFT_MINT,
                RecordType.NFT_TRANSFER,
                RecordType.BUYER_LICENSE,
                RecordType.TOKEN_TRANSFER
            )

            when (rec.recordType) {
                RecordType.TOKEN_LAUNCH -> {
                    val sym = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: return
                    val spec = DtraTokenRegistry.findBySymbol(sym) ?: return
                    if (launchedNative[spec.symbol] == true) return
                    if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = true)) return
                    launchedNative[spec.symbol] = true
                    adminSupplies[spec.symbol] = spec.genesisSupply
                    adminDistributed[spec.symbol] = BigInteger.ZERO
                    adminAccount?.let { admin ->
                        recordLedgerEntry(
                            entrySuffix = "launch_${spec.symbol}",
                            rec = rec,
                            blockIdx = blockIdx,
                            consensusRound = consensusRound,
                            account = admin,
                            fallbackAddr = admin.walletAddress,
                            symbol = spec.symbol,
                            deltaTenThousandths = spec.genesisSupply.multiply(TEN_THOUSAND),
                            counterpartyAddr = "Genesis Mint",
                            memo = "Genesis ${spec.symbol} supply launched"
                        )
                    }
                }
                RecordType.TOKEN_MINT -> {
                    val sym = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: return
                    val spec = DtraTokenRegistry.findBySymbol(sym) ?: return
                    if (launchedNative[spec.symbol] != true || !spec.isMintable) return
                    if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) return
                    val delta = DtraTokenRegistry.parsePayloadField(rec.payload, "mint_amount")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it > BigInteger.ZERO } ?: return
                    adminSupplies[spec.symbol] = (adminSupplies[spec.symbol] ?: BigInteger.ZERO).add(delta)
                    adminAccount?.let { admin ->
                        recordLedgerEntry(
                            entrySuffix = "mint_${spec.symbol}",
                            rec = rec,
                            blockIdx = blockIdx,
                            consensusRound = consensusRound,
                            account = admin,
                            fallbackAddr = admin.walletAddress,
                            symbol = spec.symbol,
                            deltaTenThousandths = delta.multiply(TEN_THOUSAND),
                            counterpartyAddr = "Treasury Mint",
                            memo = DtraTokenRegistry.parsePayloadField(rec.payload, "memo") ?: "Mint +$delta ${spec.symbol}"
                        )
                    }
                }
                RecordType.TREASURY_SEND -> {
                    val sym = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: return
                    val spec = DtraTokenRegistry.findBySymbol(sym) ?: return
                    val toRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "to")?.trim() ?: return
                    val toNorm = toRaw.lowercase(Locale.US)
                    if (launchedNative[spec.symbol] != true || toNorm in normalizedAdminAddrs) return
                    if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) return
                    val amount = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it > BigInteger.ZERO } ?: return
                    val remaining = (adminSupplies[spec.symbol] ?: BigInteger.ZERO)
                        .subtract(adminDistributed[spec.symbol] ?: BigInteger.ZERO)
                    if (amount > remaining) return
                    adminDistributed[spec.symbol] = (adminDistributed[spec.symbol] ?: BigInteger.ZERO).add(amount)
                    val key = spec.symbol to toNorm
                    peerWholeBalances[key] = (peerWholeBalances[key] ?: BigInteger.ZERO).add(amount)

                    val recipientId = ensureAddressAccount(toRaw)
                    val recipientAcc = recipientId?.let { accountsById[it] }
                    val memo = DtraTokenRegistry.parsePayloadField(rec.payload, "memo").orEmpty().ifBlank { "Treasury distribution" }
                    val deltaTenK = amount.multiply(TEN_THOUSAND)
                    adminAccount?.let { admin ->
                        recordLedgerEntry(
                            entrySuffix = "out_${admin.accountId}",
                            rec = rec,
                            blockIdx = blockIdx,
                            consensusRound = consensusRound,
                            account = admin,
                            fallbackAddr = admin.walletAddress,
                            symbol = spec.symbol,
                            deltaTenThousandths = deltaTenK.negate(),
                            counterpartyAddr = toRaw,
                            memo = memo
                        )
                    }
                    recordLedgerEntry(
                        entrySuffix = "in_$toNorm",
                        rec = rec,
                        blockIdx = blockIdx,
                        consensusRound = consensusRound,
                        account = recipientAcc,
                        fallbackAddr = toRaw,
                        symbol = spec.symbol,
                        deltaTenThousandths = deltaTenK,
                        counterpartyAddr = adminAccount?.walletAddress ?: "Treasury",
                        memo = memo
                    )
                }
                RecordType.TOKEN_TRANSFER -> {
                    val sym = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: return
                    val fromRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "from")?.trim() ?: return
                    val toRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "to")?.trim() ?: return
                    val fromNorm = fromRaw.lowercase(Locale.US)
                    val toNorm = toRaw.lowercase(Locale.US)
                    val amount = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it > BigInteger.ZERO } ?: return
                    val isNative = DtraTokenRegistry.allSpecs.any { it.symbol.equals(sym, ignoreCase = true) }
                    val isLaunched = if (isNative) launchedNative[sym] == true else (sym in customTokens)
                    if (!isLaunched || fromNorm == toNorm) return
                    val fromKey = sym to fromNorm
                    val senderBal = peerWholeBalances[fromKey] ?: BigInteger.ZERO
                    if (senderBal < amount) return

                    peerWholeBalances[fromKey] = senderBal.subtract(amount)
                    val toIsAdmin = isNative && (toNorm in normalizedAdminAddrs || toNorm == "treasury" || toNorm == "admin")
                    if (toIsAdmin) {
                        adminDistributed[sym] = (adminDistributed[sym] ?: BigInteger.ZERO).subtract(amount).max(BigInteger.ZERO)
                    } else {
                        val toKey = sym to toNorm
                        peerWholeBalances[toKey] = (peerWholeBalances[toKey] ?: BigInteger.ZERO).add(amount)
                    }

                    val senderAcc = resolveSenderAccountId(rec)?.let { accountsById[it] }
                        ?: ensureAddressAccount(fromRaw)?.let { accountsById[it] }
                    if (senderAcc != null && feeUnits > 0L) {
                        safethMicroDeltaByAccount[senderAcc.accountId] =
                            (safethMicroDeltaByAccount[senderAcc.accountId] ?: BigInteger.ZERO)
                                .subtract(BigInteger.valueOf(feeUnits))
                    }
                    val recipientAcc = if (toIsAdmin) {
                        adminAccount
                    } else {
                        ensureAddressAccount(toRaw)?.let { accountsById[it] }
                    }
                    val memo = DtraTokenRegistry.parsePayloadField(rec.payload, "memo").orEmpty().ifBlank { "P2P Token Transfer" }
                    val deltaTenK = amount.multiply(TEN_THOUSAND)
                    recordLedgerEntry(
                        entrySuffix = "out_$fromNorm",
                        rec = rec,
                        blockIdx = blockIdx,
                        consensusRound = consensusRound,
                        account = senderAcc,
                        fallbackAddr = fromRaw,
                        symbol = sym,
                        deltaTenThousandths = deltaTenK.negate(),
                        counterpartyAddr = toRaw,
                        memo = memo
                    )
                    recordLedgerEntry(
                        entrySuffix = "in_$toNorm",
                        rec = rec,
                        blockIdx = blockIdx,
                        consensusRound = consensusRound,
                        account = recipientAcc,
                        fallbackAddr = toRaw,
                        symbol = sym,
                        deltaTenThousandths = deltaTenK,
                        counterpartyAddr = fromRaw,
                        memo = memo
                    )
                }
                RecordType.CSV_CONTRIBUTION -> {
                    if (!isSeededGenesis) {
                        val senderId = resolveSenderAccountId(rec)
                        if (senderId != null) {
                            val earned = BigInteger.valueOf(rec.contributionCredits).multiply(TEN)
                                .subtract(BigInteger.valueOf(feeUnits))
                            safethMicroDeltaByAccount[senderId] =
                                (safethMicroDeltaByAccount[senderId] ?: BigInteger.ZERO).add(earned)
                            val acc = accountsById[senderId]
                            recordLedgerEntry(
                                entrySuffix = "csv_$senderId",
                                rec = rec,
                                blockIdx = blockIdx,
                                consensusRound = consensusRound,
                                account = acc,
                                fallbackAddr = acc?.walletAddress.orEmpty(),
                                symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
                                deltaTenThousandths = earned,
                                counterpartyAddr = "Dataset Reward",
                                memo = rec.subject
                            )
                        }
                    }
                }
                RecordType.SAFETH_TRANSFER -> {
                    val microAmt = rec.contributionCredits
                    val senderId = resolveSenderAccountId(rec)
                    val senderAcc = senderId?.let { accountsById[it] }
                    val toRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "to")?.trim().orEmpty()
                    val toNorm = toRaw.lowercase(Locale.US)
                    val recipientAcc = ensureAddressAccount(toRaw)?.let { accountsById[it] }
                    val memo = DtraTokenRegistry.parsePayloadField(rec.payload, "memo").orEmpty().ifBlank { "SAFETH Transfer" }
                    val transferTenK = BigInteger.valueOf(microAmt).multiply(TEN)
                    val totalDebit = transferTenK.add(BigInteger.valueOf(feeUnits))

                    if (senderId != null) {
                        safethMicroDeltaByAccount[senderId] =
                            (safethMicroDeltaByAccount[senderId] ?: BigInteger.ZERO).subtract(totalDebit)
                        recordLedgerEntry(
                            entrySuffix = "out_$senderId",
                            rec = rec,
                            blockIdx = blockIdx,
                            consensusRound = consensusRound,
                            account = senderAcc,
                            fallbackAddr = senderAcc?.walletAddress.orEmpty(),
                            symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
                            deltaTenThousandths = totalDebit.negate(),
                            counterpartyAddr = toRaw,
                            memo = memo
                        )
                    }
                    if (microAmt > 0L && recipientAcc != null && recipientAcc.accountId != senderId) {
                        safethMicroDeltaByAccount[recipientAcc.accountId] =
                            (safethMicroDeltaByAccount[recipientAcc.accountId] ?: BigInteger.ZERO).add(transferTenK)
                        recordLedgerEntry(
                            entrySuffix = "in_${recipientAcc.accountId}",
                            rec = rec,
                            blockIdx = blockIdx,
                            consensusRound = consensusRound,
                            account = recipientAcc,
                            fallbackAddr = toRaw,
                            symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
                            deltaTenThousandths = transferTenK,
                            counterpartyAddr = senderAcc?.walletAddress ?: "DTRA Peer",
                            memo = memo
                        )
                    }
                }
                RecordType.CUSTOM_TOKEN_LAUNCH -> {
                    val sym = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: return
                    val reserved = DtraTokenRegistry.allSpecs.map { it.symbol.uppercase(Locale.US) }.toSet()
                    if (sym.isEmpty() || sym in reserved || sym in customTokens) return
                    val issuerRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "issuer_addr")?.trim() ?: return
                    val issuerNorm = issuerRaw.lowercase(Locale.US)
                    if (!DtraTransactionPolicy.isValidDtraAddress(issuerNorm)) return
                    val initSupply = DtraTokenRegistry.parsePayloadField(rec.payload, "genesis_supply")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it > BigInteger.ZERO } ?: return
                    val embeddedKey = DtraTokenRegistry.extractVerifiedEmbeddedIssuerKeySha3(rec.payload)
                    if (rec.payload.contains(DtraTokenRegistry.ISSUER_AUTH_MARKER) && embeddedKey == null) return
                    val keySha3 = embeddedKey ?: DtraTokenRegistry.parsePayloadField(rec.payload, "issuer_key_sha3")?.trim()?.lowercase(Locale.US).orEmpty()
                    val mintable = DtraTokenRegistry.parsePayloadField(rec.payload, "mintable")?.equals("true", ignoreCase = true) == true
                    val maxRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "max_supply").orEmpty()
                    val maxCap = if (maxRaw.equals("UNLIMITED", ignoreCase = true) || maxRaw.isBlank()) null
                    else runCatching { BigInteger(maxRaw) }.getOrNull()?.takeIf { it >= initSupply } ?: initSupply
                    customTokens[sym] = CustomTokenMeta(sym, mintable, maxCap, keySha3)
                    customSupplies[sym] = initSupply
                    peerWholeBalances[sym to issuerNorm] = (peerWholeBalances[sym to issuerNorm] ?: BigInteger.ZERO).add(initSupply)
                    val issuerAcc = ensureAddressAccount(issuerRaw)?.let { accountsById[it] }
                    recordLedgerEntry(
                        entrySuffix = "cl_$sym",
                        rec = rec,
                        blockIdx = blockIdx,
                        consensusRound = consensusRound,
                        account = issuerAcc,
                        fallbackAddr = issuerRaw,
                        symbol = sym,
                        deltaTenThousandths = initSupply.multiply(TEN_THOUSAND),
                        counterpartyAddr = "Token Launch",
                        memo = "Launched custom token $sym"
                    )
                }
                RecordType.CUSTOM_TOKEN_MINT -> {
                    val sym = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: return
                    val meta = customTokens[sym] ?: return
                    if (!meta.isMintable) return
                    val embeddedKey = DtraTokenRegistry.extractVerifiedEmbeddedIssuerKeySha3(rec.payload)
                    if (meta.issuerKeySha3.isNotEmpty() && embeddedKey != meta.issuerKeySha3) return
                    val toRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "to")?.trim() ?: return
                    val toNorm = toRaw.lowercase(Locale.US)
                    val mintAmt = DtraTokenRegistry.parsePayloadField(rec.payload, "mint_amount")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it > BigInteger.ZERO } ?: return
                    val nextSupply = (customSupplies[sym] ?: BigInteger.ZERO).add(mintAmt)
                    if (meta.maxCap != null && nextSupply > meta.maxCap) return
                    customSupplies[sym] = nextSupply
                    peerWholeBalances[sym to toNorm] = (peerWholeBalances[sym to toNorm] ?: BigInteger.ZERO).add(mintAmt)
                    val toAcc = ensureAddressAccount(toRaw)?.let { accountsById[it] }
                    recordLedgerEntry(
                        entrySuffix = "cm_$sym",
                        rec = rec,
                        blockIdx = blockIdx,
                        consensusRound = consensusRound,
                        account = toAcc,
                        fallbackAddr = toRaw,
                        symbol = sym,
                        deltaTenThousandths = mintAmt.multiply(TEN_THOUSAND),
                        counterpartyAddr = "Issuer Mint",
                        memo = DtraTokenRegistry.parsePayloadField(rec.payload, "memo") ?: "Minted $mintAmt $sym"
                    )
                }
                RecordType.DEX_ORDER_LIST -> {
                    val orderId = DtraTokenRegistry.parsePayloadField(rec.payload, "order_id")?.trim()?.takeIf { it.isNotEmpty() } ?: rec.id
                    if (orderId in dexEscrows) return
                    val sym = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: return
                    val sellerRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "seller_addr")?.trim() ?: return
                    val sellerNorm = sellerRaw.lowercase(Locale.US)
                    val amt = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it > BigInteger.ZERO } ?: return
                    val settleQuote = DtraTokenRegistry.parsePayloadField(rec.payload, "settle_quote")
                        ?.trim()?.uppercase(Locale.US)?.ifBlank { "SAFETH" } ?: "SAFETH"
                    val treasuryBacked = DtraTokenRegistry.parsePayloadField(rec.payload, "treasury_backed")?.equals("true", ignoreCase = true) == true
                    if (treasuryBacked) {
                        if (launchedNative[sym] != true || !signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) return
                        val remaining = (adminSupplies[sym] ?: BigInteger.ZERO).subtract(adminDistributed[sym] ?: BigInteger.ZERO)
                        if (amt > remaining) return
                        adminDistributed[sym] = (adminDistributed[sym] ?: BigInteger.ZERO).add(amt)
                    } else {
                        val sellerKey = sym to sellerNorm
                        val bal = peerWholeBalances[sellerKey] ?: BigInteger.ZERO
                        if (bal < amt) return
                        peerWholeBalances[sellerKey] = bal.subtract(amt)
                    }
                    dexEscrows[orderId] = DexEscrowMeta(sym, amt, sellerNorm, settleQuote, treasuryBacked)
                }
                RecordType.DEX_ORDER_FILL -> {
                    val orderId = DtraTokenRegistry.parsePayloadField(rec.payload, "order_id")?.trim() ?: return
                    val entry = dexEscrows[orderId] ?: return
                    if (entry.remainingAmount <= BigInteger.ZERO) return
                    val fillAmt = DtraTokenRegistry.parsePayloadField(rec.payload, "fill_amount")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it > BigInteger.ZERO && it <= entry.remainingAmount } ?: return
                    val quoteAmt = DtraTokenRegistry.parsePayloadField(rec.payload, "quote_amount")
                        ?.let { runCatching { BigInteger(it) }.getOrNull() }
                        ?.takeIf { it >= BigInteger.ZERO } ?: return
                    val buyerRaw = DtraTokenRegistry.parsePayloadField(rec.payload, "buyer_addr")?.trim() ?: return
                    val buyerNorm = buyerRaw.lowercase(Locale.US)
                    if (buyerNorm == entry.sellerAddress) return
                    val buyerTreasury = DtraTokenRegistry.parsePayloadField(rec.payload, "buyer_treasury")?.equals("true", ignoreCase = true) == true
                    if (buyerTreasury) {
                        if (launchedNative[entry.settlementQuoteSymbol] != true || !signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) return
                        val rem = (adminSupplies[entry.settlementQuoteSymbol] ?: BigInteger.ZERO)
                            .subtract(adminDistributed[entry.settlementQuoteSymbol] ?: BigInteger.ZERO)
                        if (quoteAmt > rem) return
                        adminDistributed[entry.settlementQuoteSymbol] = (adminDistributed[entry.settlementQuoteSymbol] ?: BigInteger.ZERO).add(quoteAmt)
                    } else if (quoteAmt > BigInteger.ZERO) {
                        val buyerQuoteKey = entry.settlementQuoteSymbol to buyerNorm
                        val bal = peerWholeBalances[buyerQuoteKey] ?: BigInteger.ZERO
                        if (bal < quoteAmt) return
                        peerWholeBalances[buyerQuoteKey] = bal.subtract(quoteAmt)
                    }
                    if (!entry.isTreasuryBacked && quoteAmt > BigInteger.ZERO) {
                        val sellerQuoteKey = entry.settlementQuoteSymbol to entry.sellerAddress
                        peerWholeBalances[sellerQuoteKey] = (peerWholeBalances[sellerQuoteKey] ?: BigInteger.ZERO).add(quoteAmt)
                    }
                    val buyerTokenKey = entry.symbol to buyerNorm
                    peerWholeBalances[buyerTokenKey] = (peerWholeBalances[buyerTokenKey] ?: BigInteger.ZERO).add(fillAmt)
                    entry.remainingAmount = entry.remainingAmount.subtract(fillAmt)
                }
                RecordType.DEX_ORDER_CANCEL -> {
                    val orderId = DtraTokenRegistry.parsePayloadField(rec.payload, "order_id")?.trim() ?: return
                    val entry = dexEscrows[orderId] ?: return
                    if (entry.remainingAmount <= BigInteger.ZERO) return
                    val sellerNorm = DtraTokenRegistry.parsePayloadField(rec.payload, "seller_addr")?.trim()?.lowercase(Locale.US) ?: return
                    if (sellerNorm != entry.sellerAddress) return
                    if (entry.isTreasuryBacked) {
                        adminDistributed[entry.symbol] = (adminDistributed[entry.symbol] ?: BigInteger.ZERO)
                            .subtract(entry.remainingAmount)
                            .max(BigInteger.ZERO)
                    } else {
                        val sellerKey = entry.symbol to entry.sellerAddress
                        peerWholeBalances[sellerKey] = (peerWholeBalances[sellerKey] ?: BigInteger.ZERO).add(entry.remainingAmount)
                    }
                    entry.remainingAmount = BigInteger.ZERO
                }
                else -> {
                    if (rec.recordType in feeChargedTypes && feeUnits > 0L) {
                        val senderId = resolveSenderAccountId(rec)
                        if (senderId != null) {
                            safethMicroDeltaByAccount[senderId] =
                                (safethMicroDeltaByAccount[senderId] ?: BigInteger.ZERO)
                                    .subtract(BigInteger.valueOf(feeUnits))
                        }
                    }
                }
            }
        }

        for (block in sortedBlocks) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                processRecord(rec, block.index, block.consensusRound)
            }
        }
        for (rec in pendingRecords.sortedBy { it.timestampMillis }) {
            processRecord(rec, pendingBlockIndex, nextPendingRound)
        }

        // Apply escrow lock/settlement adjustments identically to DltUiState
        for (esc in escrows) {
            val buyerAccId = esc.buyerUid.takeIf { it in accountsById }
                ?: addressToAccountId[esc.buyerAddress.trim().lowercase(Locale.US)]
            val sellerAccId = esc.sellerUid.takeIf { it in accountsById }
                ?: addressToAccountId[esc.sellerAddress.trim().lowercase(Locale.US)]
            val amtTenK = BigInteger.valueOf(esc.amountMicroSafeth).multiply(TEN)
            when (esc.status) {
                EscrowStatus.FUNDED_LOCKED,
                EscrowStatus.DELIVERED_AWAITING_PGP,
                EscrowStatus.DISPUTED -> {
                    if (buyerAccId != null) {
                        safethMicroDeltaByAccount[buyerAccId] =
                            (safethMicroDeltaByAccount[buyerAccId] ?: BigInteger.ZERO).subtract(amtTenK)
                    }
                }
                EscrowStatus.RELEASED_SETTLED -> {
                    if (buyerAccId != null) {
                        safethMicroDeltaByAccount[buyerAccId] =
                            (safethMicroDeltaByAccount[buyerAccId] ?: BigInteger.ZERO).subtract(amtTenK)
                    }
                    if (sellerAccId != null && sellerAccId != buyerAccId) {
                        safethMicroDeltaByAccount[sellerAccId] =
                            (safethMicroDeltaByAccount[sellerAccId] ?: BigInteger.ZERO).add(amtTenK)
                    }
                }
                EscrowStatus.REFUNDED -> Unit
            }
        }

        val tipRound = sortedBlocks.maxOfOrNull { it.consensusRound } ?: 0L
        val tipHash = sortedBlocks.maxByOrNull { it.index }?.blockHash.orEmpty()
        val allSymbols = (DtraTokenRegistry.allSpecs.map { it.symbol.uppercase(Locale.US) } + customTokens.keys).distinct()

        val walletBalances = mutableListOf<WalletBalanceEntity>()
        for (acc in accountsById.values) {
            for (sym in allSymbols) {
                val (wholeUnits, tenThousandths, formattedCompact) = if (sym == DtraTokenRegistry.SAFETH_CASH.symbol) {
                    val totalTenK = totalAccountSafethTenThousandths(acc)
                    val whole = totalTenK.divide(TEN_THOUSAND)
                    val formatted = formatSafethCompact(totalTenK, isAdmin = acc.isAdminWallet)
                    Triple(whole, totalTenK, formatted)
                } else {
                    val whole = totalAccountWholeForSymbol(acc, sym)
                    Triple(whole, whole.multiply(TEN_THOUSAND), DtraTokenRegistry.formatWholeUnits(whole))
                }
                walletBalances.add(
                    WalletBalanceEntity(
                        balanceKey = "${acc.accountId}|$sym",
                        ownerUid = acc.accountId,
                        walletAddress = acc.walletAddress,
                        displayName = acc.displayName,
                        symbol = sym,
                        wholeUnits = wholeUnits.toString(),
                        tenThousandthsUnits = tenThousandths.toString(),
                        formattedCompact = formattedCompact,
                        isAdminWallet = acc.isAdminWallet,
                        lastLedgerRound = tipRound,
                        stateRootSha3 = QuantumCryptoEngine.sha3_256Hex("${acc.accountId}|$sym|$tenThousandths|$tipHash"),
                        updatedAtMillis = nowMillis
                    )
                )
            }
        }

        val immutableAccounts = accountsById.mapValues { (_, st) ->
            AccountMeta(
                accountId = st.accountId,
                displayName = st.displayName,
                walletAddress = st.walletAddress,
                ownedAddresses = st.ownedAddresses.toSet(),
                isAdminWallet = st.isAdminWallet
            )
        }

        return ComputationResult(
            walletBalances = walletBalances,
            ledgerEntries = ledgerEntries,
            accountsById = immutableAccounts
        )
    }

    private fun formatSafethCompact(totalUnits: BigInteger, isAdmin: Boolean): String {
        if (totalUnits <= BigInteger.ZERO) return "0.00"
        val whole = totalUnits.divide(TEN_THOUSAND)
        val frac = totalUnits.remainder(TEN_THOUSAND).toInt()
        val wholeStr = DtraTokenRegistry.formatWholeUnits(whole)
        if (frac == 0) {
            return if (isAdmin) wholeStr else "$wholeStr.00"
        }
        val raw4 = String.format(Locale.US, "%04d", frac)
        var trimEnd = 4
        while (trimEnd > 2 && raw4[trimEnd - 1] == '0') {
            trimEnd--
        }
        return "$wholeStr.${raw4.substring(0, trimEnd)}"
    }
}
