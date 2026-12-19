package com.example.p2p

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.crypto.ArmoredPgpEncryptedMessage
import com.example.crypto.NetworkAdversaryModel
import com.example.crypto.QuantumCryptoEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class P2pMeshStatus(
    val isListening: Boolean = false,
    val listeningPort: Int = 0,
    val localIpAddress: String = "127.0.0.1",
    val rendezvousOnionHost: String = "",
    val connectedPeerCount: Int = 0,
    val distinctSubnets: Int = 0,
    val distinctAsns: Int = 0,
    val eclipseResistantReady: Boolean = false,
    val passiveAdversaryBound: Double = 1.0,
    val activeStemHops: Int = 0,
    val blacklistedPeerCount: Int = 0,
    val paddedBucketBytes: Int = 0,
    val dandelionMode: String = "Ready (Stem + Fluff)",
    val lastRelayNote: String = "Direct peer-to-peer mesh ready",
    val nsdActive: Boolean = false,
    val totalPacketsRelayed: Int = 0,
    val isOnionProxyBound: Boolean = false,
    val onionProxyLabel: String = "Unbound (Direct TCP)"
)

data class OnionProxyConfig(
    val host: String = "127.0.0.1",
    val port: Int = DEFAULT_TOR_SOCKS_PORT,
    val label: String = "Tor SOCKS5 (Orbot :9050)"
) {
    companion object {
        const val DEFAULT_TOR_SOCKS_PORT = 9050
        const val DEFAULT_I2P_SOCKS_PORT = 4447
    }
}

/**
 * Sovereign P2P Mesh + Dandelion++ relay engine over direct TCP sockets + LAN NSD.
 * Zero centralized servers or cloud relays. Ephemeral PGP chat packets are pushed strictly to
 * live RAM SharedFlows and NEVER saved to disk or SQLite.
 */
class DtraP2pMeshEngine(
    private val context: Context,
    private val snapshotProvider: suspend () -> P2pNetworkSnapshot,
    private val snapshotMerger: suspend (P2pNetworkSnapshot) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "wireType"
    }

    private val _meshStatus = MutableStateFlow(P2pMeshStatus())
    val meshStatus: StateFlow<P2pMeshStatus> = _meshStatus.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<PeerWalletSummary>>(emptyList())
    val discoveredPeers: StateFlow<List<PeerWalletSummary>> = _discoveredPeers.asStateFlow()

    private val _incomingChatFlow = MutableSharedFlow<ArmoredPgpEncryptedMessage>(extraBufferCapacity = 64)
    val incomingChatFlow: SharedFlow<ArmoredPgpEncryptedMessage> = _incomingChatFlow.asSharedFlow()

    private val _incomingWipeFlow = MutableSharedFlow<ChatWipeSignal>(extraBufferCapacity = 32)
    val incomingWipeFlow: SharedFlow<ChatWipeSignal> = _incomingWipeFlow.asSharedFlow()

    private val seenPacketIds = Collections.synchronizedSet(linkedSetOf<String>())
    private val peerMap = ConcurrentHashMap<String, PeerWalletSummary>()
    private val peerBehaviorScores = ConcurrentHashMap<String, Int>()
    private val blacklistedPeerIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val lanRendezvousTable = ConcurrentHashMap<String, Pair<String, Int>>()
    private val secureRandom = SecureRandom()

    @Volatile
    private var localIdentityPeer: PeerWalletSummary? = null

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var isStarted = false

    @Volatile
    private var onionProxyConfig: OnionProxyConfig? = null

    fun configureOnionProxy(config: OnionProxyConfig?) {
        onionProxyConfig = config
        _meshStatus.update {
            it.copy(
                isOnionProxyBound = config != null,
                onionProxyLabel = config?.label ?: "Unbound (Direct TCP)"
            )
        }
    }

    /** Probes local Tor (Orbot :9050) or I2P (:4447) SOCKS5 proxy; binds only if actually reachable. */
    fun probeAndBindLocalOnionProxy(timeoutMs: Int = 350): OnionProxyConfig? {
        val candidates = listOf(
            OnionProxyConfig("127.0.0.1", OnionProxyConfig.DEFAULT_TOR_SOCKS_PORT, "Tor SOCKS5 (:9050)"),
            OnionProxyConfig("127.0.0.1", OnionProxyConfig.DEFAULT_I2P_SOCKS_PORT, "I2P SOCKS5 (:4447)")
        )
        for (cfg in candidates) {
            val reachable = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(cfg.host, cfg.port), timeoutMs)
                }
                true
            }.getOrDefault(false)
            if (reachable) {
                configureOnionProxy(cfg)
                return cfg
            }
        }
        configureOnionProxy(null)
        return null
    }

    /**
     * Hybrid-network socket factory:
     *  - When a local SOCKS5 proxy (Orbot :9050 / I2P :4447) is bound, `.onion`/`.b32.i2p` hosts
     *    and non-loopback peers route through SOCKS5 with unresolved DNS.
     *  - When no proxy is bound, LAN / clear-net TCP peers continue syncing normally without
     *    stalling; `.onion`/`.b32.i2p` peers fail cleanly per-call and are skipped until proxy comes up.
     */
    internal fun isOverlayHost(host: String): Boolean =
        host.endsWith(".onion", ignoreCase = true) ||
            host.endsWith(".b32.i2p", ignoreCase = true)

    internal fun openOutboundSocket(host: String, port: Int, timeoutMs: Int = 7_000): Socket {
        val proxyCfg = onionProxyConfig
        val overlay = isOverlayHost(host)
        if (overlay && proxyCfg == null) {
            throw java.io.IOException("Overlay host $host unreachable without bound Tor/I2P SOCKS5 proxy; LAN/clear-net peers continue syncing.")
        }
        return if (proxyCfg != null && overlay) {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(proxyCfg.host, proxyCfg.port))
            Socket(proxy).apply {
                soTimeout = timeoutMs
                connect(InetSocketAddress.createUnresolved(host, port), timeoutMs)
            }
        } else if (proxyCfg != null && !host.startsWith("127.") && host != "localhost") {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(proxyCfg.host, proxyCfg.port))
            Socket(proxy).apply {
                soTimeout = timeoutMs
                connect(InetSocketAddress(host, port), timeoutMs)
            }
        } else {
            Socket(host, port).apply { soTimeout = timeoutMs }
        }
    }

    private var nsdManager: NsdManager? = null
    private var regListener: NsdManager.RegistrationListener? = null
    private var discListener: NsdManager.DiscoveryListener? = null

    fun start(localPeer: PeerWalletSummary) {
        localIdentityPeer = localPeer
        if (isStarted) {
            return
        }
        isStarted = true

        scope.launch {
            runCatching {
                val socket = ServerSocket(0)
                serverSocket = socket
                val port = socket.localPort
                val ip = resolveLocalIpv4Address()
                val onionHost = P2pInviteCodec.deriveV3OnionHost(localPeer.userId)
                localIdentityPeer = localPeer.copy(host = ip, port = port, isDirectTcpConnected = true)
                _meshStatus.update {
                    it.copy(
                        isListening = true,
                        listeningPort = port,
                        localIpAddress = ip,
                        rendezvousOnionHost = onionHost,
                        lastRelayNote = "Listening (onion ${onionHost.take(12)}…:$port)"
                    )
                }
                startNsd(port = port, peerId = localPeer.userId)
                // Auto-detect local Orbot/Tor (:9050) or I2P (:4447) SOCKS5 proxy; stay honestly unbound if absent.
                probeAndBindLocalOnionProxy()

                while (!socket.isClosed && isStarted) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleIncomingSocket(client) }
                }
            }.onFailure { err ->
                _meshStatus.update {
                    it.copy(
                        isListening = false,
                        lastRelayNote = "TCP listener idle: ${err.message ?: "offline"}"
                    )
                }
            }
        }
    }

    fun updateLocalPeerInfo(localPeer: PeerWalletSummary) {
        val currentStatus = _meshStatus.value
        localIdentityPeer = localPeer.copy(
            host = currentStatus.localIpAddress,
            port = currentStatus.listeningPort,
            isDirectTcpConnected = true
        )
    }

    fun currentInviteUri(): String {
        val status = _meshStatus.value
        val peer = localIdentityPeer ?: return ""
        if (status.listeningPort <= 0) return ""
        val onionHost = status.rendezvousOnionHost.ifBlank { P2pInviteCodec.deriveV3OnionHost(peer.userId) }
        return P2pInviteCodec.encode(
            host = onionHost,
            port = status.listeningPort,
            peer = peer,
            onionHostOverride = onionHost
        )
    }

    /**
     * Associates a LAN-scoped rendezvous onion host with a local subnet socket endpoint.
     * Raw IPs are never exported in shareable invite URIs.
     */
    fun registerLanRendezvous(onionHost: String, localIp: String, localPort: Int) {
        if (onionHost.isNotBlank() && localIp.isNotBlank() && localPort in 1..65535) {
            lanRendezvousTable[onionHost.lowercase()] = localIp to localPort
        }
    }

    suspend fun connectToPeer(rawEndpointOrUri: String): Result<PeerWalletSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = P2pInviteCodec.parse(rawEndpointOrUri)
                ?: error("Enter a valid dtra-peer:// link or local ip:port endpoint.")
            val resolvedEndpoint = if (parsed.isRendezvousTransport) {
                lanRendezvousTable[parsed.host.lowercase()]
                    ?: error("Rendezvous address ${parsed.host.take(14)}… requires a Tor/I2P proxy or local LAN NSD pairing.")
            } else {
                parsed.host to parsed.port
            }
            val remoteInfo = sendAndAwaitHandshake(resolvedEndpoint.first, resolvedEndpoint.second, parsed.peer)
            if (remoteInfo.userId in blacklistedPeerIds) {
                error("Peer ${remoteInfo.userId.take(10)} is quarantined for relay behavior violations.")
            }
            if (parsed.isRendezvousTransport) {
                registerLanRendezvous(parsed.host, resolvedEndpoint.first, resolvedEndpoint.second)
            }
            registerConnectedPeer(remoteInfo)
            runCatching {
                val localSnap = snapshotProvider()
                sendEnvelopeOnce(resolvedEndpoint.first, resolvedEndpoint.second, P2pWireEnvelope.SnapshotResponse(localSnap))
            }
            remoteInfo
        }
    }

    fun refreshLanDiscovery() {
        val port = _meshStatus.value.listeningPort
        val peerId = localIdentityPeer?.userId ?: return
        if (port > 0) {
            stopNsd()
            startNsd(port, peerId)
        }
    }

    suspend fun broadcastSnapshotWithDandelion(snapshot: P2pNetworkSnapshot): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val livePeers = peerMap.values.filter {
                it.userId !in blacklistedPeerIds && it.host.isNotBlank() && it.port > 0
            }
            if (livePeers.isEmpty()) {
                _meshStatus.update {
                    it.copy(
                        dandelionMode = "Standalone Local DAG",
                        activeStemHops = 0,
                        lastRelayNote = "Committed to sovereign local DAG (0 TCP peers paired)"
                    )
                }
                return@runCatching "Committed locally (no remote TCP peers connected yet)"
            }
            val packetId = "pkt_${UUID.randomUUID().toString().take(12)}"
            markPacketSeen(packetId)
            if (livePeers.size >= 2) {
                val stemHops = 2 + secureRandom.nextInt(3) // Randomized stem length 2..4
                val hopDelayMs = 120L + secureRandom.nextInt(300).toLong() // Randomized per-hop delay
                val rotatingRdvTag = QuantumCryptoEngine.sha3_256Hex(
                    "DTRA-STEM-RDV|$packetId|${UUID.randomUUID()}"
                ).take(16)
                val stemPeer = livePeers[secureRandom.nextInt(livePeers.size)]
                delay(hopDelayMs)
                val stemEnvelope = P2pWireEnvelope.DandelionStemRelay(
                    packetId = packetId,
                    remainingStemHops = stemHops,
                    rendezvousTag = rotatingRdvTag,
                    hopDelayMs = hopDelayMs,
                    snapshot = snapshot
                )
                val bucketBytes = sendEnvelopeOnce(stemPeer.host, stemPeer.port, stemEnvelope)
                _meshStatus.update {
                    it.copy(
                        dandelionMode = "Dandelion++ Hardened ($stemHops hops)",
                        activeStemHops = stemHops,
                        paddedBucketBytes = bucketBytes,
                        lastRelayNote = "Stemmed via rdv=$rotatingRdvTag (+${hopDelayMs}ms, ${bucketBytes}B bucket)",
                        totalPacketsRelayed = it.totalPacketsRelayed + 1
                    )
                }
                "Dandelion++ hardened stem ($stemHops hops, rdv=$rotatingRdvTag, ${bucketBytes}B padded)"
            } else {
                val fluffEnvelope = P2pWireEnvelope.FluffLedgerBroadcast(packetId = packetId, snapshot = snapshot)
                var bucketBytes = 0
                livePeers.forEach { peer ->
                    runCatching { bucketBytes = sendEnvelopeOnce(peer.host, peer.port, fluffEnvelope) }
                }
                _meshStatus.update {
                    it.copy(
                        dandelionMode = "Direct Fluff Broadcast",
                        activeStemHops = 0,
                        paddedBucketBytes = bucketBytes,
                        lastRelayNote = "Broadcasted ${bucketBytes}B padded snapshot to ${livePeers.size} P2P peer",
                        totalPacketsRelayed = it.totalPacketsRelayed + 1
                    )
                }
                "Broadcasted over TCP (${bucketBytes}B padded) to ${livePeers.size} connected P2P peer"
            }
        }
    }

    /**
     * Direct ephemeral PGP encrypted message delivery over peer-to-peer TCP socket.
     * Never writes message payloads to disk or cloud servers.
     */
    suspend fun sendEncryptedPgpMessage(
        recipientPeerId: String,
        armoredMessage: ArmoredPgpEncryptedMessage
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val packetId = "chat_${armoredMessage.messageId}"
            val envelope = P2pWireEnvelope.EncryptedChatMessage(
                packetId = packetId,
                armoredMessage = armoredMessage
            )
            // Support sending directly to peer by TCP host:port, or self-test loopback if recipient is own peer
            val targetPeer = peerMap[recipientPeerId]
                ?: _discoveredPeers.value.find { it.userId == recipientPeerId }

            if (targetPeer != null && targetPeer.host.isNotBlank() && targetPeer.port > 0) {
                sendEnvelopeOnce(targetPeer.host, targetPeer.port, envelope)
                _meshStatus.update {
                    it.copy(
                        lastRelayNote = "PGP P2P msg delivered directly to ${targetPeer.displayName} (0 server traces)",
                        totalPacketsRelayed = it.totalPacketsRelayed + 1
                    )
                }
                "Delivered directly over TCP to ${targetPeer.displayName} (ephemeral RAM-only)"
            } else {
                val status = _meshStatus.value
                if (status.isListening && status.listeningPort > 0 && recipientPeerId == localIdentityPeer?.userId) {
                    sendEnvelopeOnce("127.0.0.1", status.listeningPort, envelope)
                    "Delivered via encrypted local loopback"
                } else {
                    error("Peer ${recipientPeerId.take(12)} is not currently reachable over direct TCP. Pair their dtra-peer:// link in Nodes first.")
                }
            }
        }
    }

    suspend fun sendChatWipeSignal(signal: ChatWipeSignal) = withContext(Dispatchers.IO) {
        val targetPeer = peerMap[signal.recipientPeerId]
            ?: _discoveredPeers.value.find { it.userId == signal.recipientPeerId }
            ?: return@withContext
        if (targetPeer.host.isNotBlank() && targetPeer.port > 0) {
            runCatching {
                sendEnvelopeOnce(targetPeer.host, targetPeer.port, P2pWireEnvelope.ChatWipe(signal))
            }
        }
    }

    fun shutdown() {
        isStarted = false
        stopNsd()
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope.cancel()
    }

    private suspend fun handleIncomingSocket(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            val rawLine = reader.readLine() ?: return
            val line = rawLine.trim()
            val remoteIp = sock.inetAddress?.hostAddress ?: "127.0.0.1"
            val envelope = runCatching { json.decodeFromString<P2pWireEnvelope>(line) }.getOrNull() ?: run {
                // Penalize peers sending malformed frames (eclipse/non-standard relay protection)
                peerMap.values.find { it.host == remoteIp }?.let { penalizePeer(it.userId, 25) }
                return
            }

            when (envelope) {
                is P2pWireEnvelope.Hello -> {
                    val peerWithHost = envelope.peer.copy(
                        host = envelope.peer.host.ifBlank { remoteIp },
                        port = envelope.listenPort.takeIf { it > 0 } ?: envelope.peer.port,
                        isOnline = true,
                        isDirectTcpConnected = true,
                        lastSeenMillis = System.currentTimeMillis()
                    )
                    registerConnectedPeer(peerWithHost)
                    val mySnap = snapshotProvider()
                    val replyPeer = localIdentityPeer ?: PeerWalletSummary(
                        userId = mySnap.senderPeerId,
                        displayName = mySnap.senderLabel,
                        walletAddress = "",
                        pgpKeyId = "",
                        host = _meshStatus.value.localIpAddress,
                        port = _meshStatus.value.listeningPort,
                        isDirectTcpConnected = true
                    )
                    val reply = P2pWireEnvelope.Hello(
                        peer = replyPeer,
                        listenPort = _meshStatus.value.listeningPort
                    )
                    writer.write(json.encodeToString<P2pWireEnvelope>(reply))
                    writer.newLine()
                    writer.flush()
                }
                is P2pWireEnvelope.SnapshotRequest -> {
                    val snap = snapshotProvider()
                    writer.write(json.encodeToString<P2pWireEnvelope>(P2pWireEnvelope.SnapshotResponse(snap)))
                    writer.newLine()
                    writer.flush()
                }
                is P2pWireEnvelope.SnapshotResponse -> {
                    snapshotMerger(envelope.snapshot)
                    envelope.snapshot.peerWallets.forEach { pw ->
                        if (pw.userId != localIdentityPeer?.userId && pw.host.isNotBlank() && pw.port > 0) {
                            registerConnectedPeer(pw)
                        }
                    }
                    _meshStatus.update {
                        it.copy(
                            lastRelayNote = "Synced DAG snapshot from ${envelope.snapshot.senderLabel}",
                            totalPacketsRelayed = it.totalPacketsRelayed + 1
                        )
                    }
                }
                is P2pWireEnvelope.DandelionStemRelay -> {
                    if (!markPacketSeen(envelope.packetId)) return
                    snapshotMerger(envelope.snapshot)
                    val peers = peerMap.values.filter {
                        it.userId !in blacklistedPeerIds && it.host.isNotBlank() && it.port > 0
                    }
                    if (envelope.remainingStemHops > 1 && peers.isNotEmpty()) {
                        val nextPeer = peers[secureRandom.nextInt(peers.size)]
                        val hopDelayMs = 120L + secureRandom.nextInt(300).toLong()
                        val nextRdv = QuantumCryptoEngine.sha3_256Hex(
                            "DTRA-STEM-RDV|${envelope.rendezvousTag}|${UUID.randomUUID()}"
                        ).take(16)
                        delay(hopDelayMs)
                        runCatching {
                            sendEnvelopeOnce(
                                nextPeer.host,
                                nextPeer.port,
                                envelope.copy(
                                    remainingStemHops = envelope.remainingStemHops - 1,
                                    rendezvousTag = nextRdv,
                                    hopDelayMs = hopDelayMs
                                )
                            )
                        }
                    } else {
                        val fluff = P2pWireEnvelope.FluffLedgerBroadcast(
                            packetId = envelope.packetId,
                            snapshot = envelope.snapshot
                        )
                        peers.forEach { peer ->
                            runCatching { sendEnvelopeOnce(peer.host, peer.port, fluff) }
                        }
                    }
                    _meshStatus.update {
                        it.copy(
                            dandelionMode = "Dandelion++ Hardened Relay",
                            lastRelayNote = "Relayed stem rdv=${envelope.rendezvousTag.ifBlank { envelope.packetId.take(8) }}",
                            totalPacketsRelayed = it.totalPacketsRelayed + 1
                        )
                    }
                }
                is P2pWireEnvelope.FluffLedgerBroadcast -> {
                    if (!markPacketSeen(envelope.packetId)) return
                    snapshotMerger(envelope.snapshot)
                    peerMap.values
                        .filter { it.userId != envelope.snapshot.senderPeerId && it.host.isNotBlank() && it.port > 0 }
                        .forEach { peer ->
                            runCatching { sendEnvelopeOnce(peer.host, peer.port, envelope) }
                        }
                    _meshStatus.update {
                        it.copy(
                            lastRelayNote = "Merged fluff block from ${envelope.snapshot.senderLabel}",
                            totalPacketsRelayed = it.totalPacketsRelayed + 1
                        )
                    }
                }
                is P2pWireEnvelope.EncryptedChatMessage -> {
                    if (!markPacketSeen(envelope.packetId)) return
                    // Ephemeral RAM-only emit; never written to Room or files
                    _incomingChatFlow.emit(envelope.armoredMessage)
                }
                is P2pWireEnvelope.ChatWipe -> {
                    _incomingWipeFlow.emit(envelope.signal)
                }
            }
        }
    }

    private fun sendAndAwaitHandshake(
        host: String,
        port: Int,
        fallbackPeer: PeerWalletSummary
    ): PeerWalletSummary {
        openOutboundSocket(host, port, timeoutMs = 7_000).use { sock ->
            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val myPeer = localIdentityPeer ?: PeerWalletSummary(
                userId = "local_peer",
                displayName = "DTRA Peer",
                walletAddress = "",
                pgpKeyId = ""
            )
            val hello = P2pWireEnvelope.Hello(
                peer = myPeer,
                listenPort = _meshStatus.value.listeningPort
            )
            writer.write(json.encodeToString<P2pWireEnvelope>(hello))
            writer.newLine()
            writer.flush()

            val replyLine = reader.readLine()?.trim()
            val reply = replyLine?.let { runCatching { json.decodeFromString<P2pWireEnvelope>(it) }.getOrNull() }
            return if (reply is P2pWireEnvelope.Hello) {
                reply.peer.copy(
                    host = host,
                    port = reply.listenPort.takeIf { it > 0 } ?: port,
                    isOnline = true,
                    isDirectTcpConnected = true,
                    lastSeenMillis = System.currentTimeMillis()
                )
            } else {
                fallbackPeer.copy(host = host, port = port, isOnline = true, isDirectTcpConnected = true)
            }
        }
    }

    private fun sendEnvelopeOnce(host: String, port: Int, envelope: P2pWireEnvelope): Int {
        val rawJson = json.encodeToString<P2pWireEnvelope>(envelope)
        val padded = NetworkAdversaryModel.padToFixedBucket(rawJson)
        openOutboundSocket(host, port, timeoutMs = 7_000).use { sock ->
            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            writer.write(padded)
            writer.newLine()
            writer.flush()
        }
        return padded.toByteArray(Charsets.UTF_8).size
    }

    private fun penalizePeer(peerId: String, penalty: Int) {
        val next = (peerBehaviorScores[peerId] ?: 100) - penalty
        peerBehaviorScores[peerId] = next.coerceAtLeast(0)
        if (next <= 0) {
            blacklistedPeerIds.add(peerId)
            peerMap.remove(peerId)
            refreshDiversityMetrics()
        }
    }

    private fun registerConnectedPeer(peer: PeerWalletSummary) {
        if (peer.userId == localIdentityPeer?.userId || peer.userId in blacklistedPeerIds) return
        peerBehaviorScores.putIfAbsent(peer.userId, 100)
        peerMap[peer.userId] = peer.copy(
            isOnline = true,
            isDirectTcpConnected = true,
            lastSeenMillis = System.currentTimeMillis()
        )
        refreshDiversityMetrics()
    }

    private fun refreshDiversityMetrics() {
        val sorted = peerMap.values
            .filter { it.userId !in blacklistedPeerIds }
            .sortedByDescending { it.lastSeenMillis }
        val subnets = sorted.map { NetworkAdversaryModel.ipv4Subnet24(it.host) }.toSet()
        val asns = sorted.map { NetworkAdversaryModel.estimatedAsnBucket(it.host) }.toSet()
        val totalNodes = (sorted.size + 1).coerceAtLeast(1)
        val bound = NetworkAdversaryModel.computePassiveAdversaryBound(
            totalNodes = totalNodes,
            colludingNodes = 1.coerceAtMost(totalNodes),
            stemHops = 3
        )
        val eclipseReady = subnets.size >= 3 && asns.size >= 2
        _discoveredPeers.value = sorted
        _meshStatus.update {
            it.copy(
                connectedPeerCount = sorted.size,
                distinctSubnets = subnets.size,
                distinctAsns = asns.size,
                eclipseResistantReady = eclipseReady,
                passiveAdversaryBound = bound.originLeakProbabilityEpsilon,
                blacklistedPeerCount = blacklistedPeerIds.size
            )
        }
    }

    private fun markPacketSeen(packetId: String): Boolean {
        synchronized(seenPacketIds) {
            if (!seenPacketIds.add(packetId)) return false
            if (seenPacketIds.size > 512) {
                val first = seenPacketIds.firstOrNull()
                if (first != null) seenPacketIds.remove(first)
            }
            return true
        }
    }

    private fun startNsd(port: Int, peerId: String) {
        runCatching {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val info = NsdServiceInfo().apply {
                serviceName = "dtra-${peerId.takeLast(8)}"
                serviceType = NSD_SERVICE_TYPE
                setPort(port)
            }
            val rListener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(nsdServiceInfo: NsdServiceInfo) {
                    _meshStatus.update { it.copy(nsdActive = true) }
                }

                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                override fun onServiceUnregistered(arg0: NsdServiceInfo) = Unit
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            }
            regListener = rListener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, rListener)

            val dListener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (service.serviceType.contains("_dtra-pqc") && !service.serviceName.endsWith(peerId.takeLast(8))) {
                        runCatching {
                            @Suppress("DEPRECATION")
                            mgr.resolveService(service, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val host = serviceInfo.host?.hostAddress ?: return
                                    val resolvedPort = serviceInfo.port
                                    if (resolvedPort > 0) {
                                        scope.launch {
                                            connectToPeer("$host:$resolvedPort")
                                        }
                                    }
                                }
                            })
                        }
                    }
                }

                override fun onServiceLost(service: NsdServiceInfo) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }
            discListener = dListener
            mgr.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, dListener)
        }
    }

    private fun stopNsd() {
        val mgr = nsdManager ?: return
        regListener?.let { runCatching { mgr.unregisterService(it) } }
        discListener?.let { runCatching { mgr.stopServiceDiscovery(it) } }
        regListener = null
        discListener = null
    }

    private fun resolveLocalIpv4Address(): String {
        return runCatching {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress
                        if (!ip.isNullOrBlank()) return@runCatching ip
                    }
                }
            }
            "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    companion object {
        const val NSD_SERVICE_TYPE = "_dtra-pqc._tcp."
    }
}
