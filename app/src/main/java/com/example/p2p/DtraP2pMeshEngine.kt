package com.example.p2p

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.crypto.ArmoredPgpEncryptedMessage
import com.example.crypto.NetworkAdversaryModel
import com.example.crypto.PqcSignatureAlgorithm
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
    val onionProxyLabel: String = "Unbound (Direct TCP)",
    val isPqChannelEncrypted: Boolean = true,
    val channelProtocolLabel: String = P2pSecureChannel.PROTOCOL_VERSION,
    val strictTorOnly: Boolean = true,
    val transportPolicy: TransportPrivacyPolicy = TransportPrivacyPolicy.STRICT_SOVEREIGN,
    val isClearnetLeakExposed: Boolean = false,
    val inviteCapability: InviteTransportCapability = InviteTransportCapability.UNBOUND_TOR_REFUSED,
    val suppressMdns: Boolean = false,
    val coverTrafficEnabled: Boolean = true,
    val coverPacketsRelayed: Int = 0
)

data class OnionProxyConfig(
    val host: String = "127.0.0.1",
    val port: Int = DEFAULT_TOR_SOCKS_PORT,
    val label: String = "Tor SOCKS5 (Orbot :9050)"
) {
    companion object {
        const val DEFAULT_TOR_SOCKS_PORT = 9050
        const val DEFAULT_TOR_ALT_SOCKS_PORT = 9150
        const val DEFAULT_I2P_SOCKS_PORT = 4447

        fun defaultCandidates(): List<OnionProxyConfig> = listOf(
            OnionProxyConfig("127.0.0.1", DEFAULT_TOR_SOCKS_PORT, "Tor SOCKS5 (Orbot :9050)"),
            OnionProxyConfig("::1", DEFAULT_TOR_SOCKS_PORT, "Tor SOCKS5 (Orbot [::1]:9050)"),
            OnionProxyConfig("127.0.0.1", DEFAULT_TOR_ALT_SOCKS_PORT, "Tor SOCKS5 (:9150)"),
            OnionProxyConfig("127.0.0.1", DEFAULT_I2P_SOCKS_PORT, "I2P SOCKS5 (:4447)")
        )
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
    private val authenticatedPeerIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val authenticatedPeerKeys = ConcurrentHashMap<String, String>()
    private val lanRendezvousTable = ConcurrentHashMap<String, Pair<String, Int>>()
    private val secureRandom = SecureRandom()

    @Volatile
    private var localIdentityPeer: PeerWalletSummary? = null

    @Volatile
    private var localChannelIdentity: LocalChannelIdentity? = null

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var isStarted = false

    @Volatile
    private var onionProxyConfig: OnionProxyConfig? = null

    @Volatile
    private var transportPolicy: TransportPrivacyPolicy = TransportPrivacyPolicy.STRICT_SOVEREIGN

    @Volatile
    private var strictTorOnlyMode: Boolean = true

    @Volatile
    private var suppressMdnsMode: Boolean = false

    @Volatile
    private var coverTrafficEnabledMode: Boolean = true

    fun activeSocksProxy(): Proxy? {
        val cfg = onionProxyConfig ?: return null
        return Proxy(Proxy.Type.SOCKS, InetSocketAddress(cfg.host, cfg.port))
    }

    fun isStrictTorOnlyEnabled(): Boolean = strictTorOnlyMode

    fun getTransportPolicy(): TransportPrivacyPolicy = transportPolicy

    fun isClearnetBroadcastAllowed(): Boolean =
        onionProxyConfig != null || transportPolicy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE

    fun checkNetworkBroadcastAllowed(): Pair<Boolean, String?> {
        if (onionProxyConfig != null) return true to null
        val nonLoopbackPeers = peerMap.values.filter {
            it.userId !in blacklistedPeerIds && it.host.isNotBlank() && !isLoopbackHost(it.host)
        }
        if (nonLoopbackPeers.isEmpty()) return true to null
        return when (transportPolicy) {
            TransportPrivacyPolicy.STRICT_SOVEREIGN -> false to
                "Broadcast halted: Tor/I2P proxy is offline. Outbound relay would expose your real IP under Strict Sovereign policy."
            TransportPrivacyPolicy.LAN_AIRGAP_ONLY -> {
                val hasWanPeer = nonLoopbackPeers.any { !isLocalOrLanHost(it.host) }
                if (hasWanPeer) {
                    false to "WAN broadcast halted: Tor/I2P offline. Only RFC1918 LAN peers are allowed under Local LAN Air-Gap policy."
                } else {
                    true to null
                }
            }
            TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE -> true to null
        }
    }

    fun setTransportPolicy(policy: TransportPrivacyPolicy) {
        transportPolicy = policy
        strictTorOnlyMode = policy == TransportPrivacyPolicy.STRICT_SOVEREIGN
        val proxyBound = onionProxyConfig != null
        val clearnetExposed = !proxyBound && policy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE
        _meshStatus.update {
            it.copy(
                transportPolicy = policy,
                strictTorOnly = strictTorOnlyMode,
                isClearnetLeakExposed = clearnetExposed,
                lastRelayNote = when {
                    proxyBound -> "Private transport verified (${onionProxyConfig?.label ?: "SOCKS5"})"
                    policy == TransportPrivacyPolicy.STRICT_SOVEREIGN ->
                        "Fail-closed Strict Sovereign Gate active (WAN/LAN blocked until Tor/I2P binds)"
                    policy == TransportPrivacyPolicy.LAN_AIRGAP_ONLY ->
                        "Local LAN Air-Gap active (RFC1918 Wi-Fi allowed; WAN clear-net blocked)"
                    else ->
                        "WARNING: Clear-Net Override active — real IP exposed on outbound TCP"
                }
            )
        }
        if (strictTorOnlyMode || suppressMdnsMode) {
            stopNsd()
        } else if (isStarted) {
            val port = _meshStatus.value.listeningPort
            val peerId = localIdentityPeer?.userId
            if (port > 0 && !peerId.isNullOrBlank()) {
                startNsd(port = port, peerId = peerId)
            }
        }
    }

    fun setStrictTorOnly(enabled: Boolean) {
        val nextPolicy = if (enabled) {
            TransportPrivacyPolicy.STRICT_SOVEREIGN
        } else {
            TransportPrivacyPolicy.LAN_AIRGAP_ONLY
        }
        setTransportPolicy(nextPolicy)
    }

    fun setSuppressMdns(enabled: Boolean) {
        suppressMdnsMode = enabled
        _meshStatus.update { it.copy(suppressMdns = enabled) }
        if (enabled || strictTorOnlyMode) {
            stopNsd()
        } else if (isStarted) {
            val port = _meshStatus.value.listeningPort
            val peerId = localIdentityPeer?.userId
            if (port > 0 && !peerId.isNullOrBlank()) {
                startNsd(port = port, peerId = peerId)
            }
        }
    }

    fun setCoverTrafficEnabled(enabled: Boolean) {
        coverTrafficEnabledMode = enabled
        _meshStatus.update { it.copy(coverTrafficEnabled = enabled) }
    }

    fun configureOnionProxy(config: OnionProxyConfig?) {
        onionProxyConfig = config
        val clearnetExposed = config == null && transportPolicy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE
        _meshStatus.update {
            it.copy(
                isOnionProxyBound = config != null,
                onionProxyLabel = config?.label ?: when (transportPolicy) {
                    TransportPrivacyPolicy.STRICT_SOVEREIGN -> "Unbound — Fail-Closed (Locked)"
                    TransportPrivacyPolicy.LAN_AIRGAP_ONLY -> "Unbound — LAN Air-Gap Only"
                    TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE -> "Unbound — Clear-Net Override (IP Exposed)"
                },
                isClearnetLeakExposed = clearnetExposed,
                inviteCapability = if (config != null) {
                    InviteTransportCapability.TOR_V3_VERIFIED
                } else {
                    InviteTransportCapability.UNBOUND_TOR_REFUSED
                }
            )
        }
    }

    /**
     * Probes local Tor (Orbot :9050 / [::1]:9050 / :9150) or I2P (:4447) proxies with a real
     * RFC 1928 SOCKS5 greeting handshake (`0x05, 0x01, 0x00` -> `0x05, 0x00`). Binds only when
     * a real SOCKS5 endpoint responds cleanly.
     */
    fun probeAndBindLocalOnionProxy(
        timeoutMs: Int = 1_200,
        candidates: List<OnionProxyConfig> = OnionProxyConfig.defaultCandidates()
    ): OnionProxyConfig? {
        for (cfg in candidates) {
            if (isReachableSocks5Proxy(cfg.host, cfg.port, timeoutMs)) {
                configureOnionProxy(cfg)
                return cfg
            }
        }
        configureOnionProxy(null)
        return null
    }

    internal fun isReachableSocks5Proxy(host: String, port: Int, timeoutMs: Int = 1_200): Boolean {
        return runCatching {
            Socket().use { s ->
                s.soTimeout = timeoutMs
                s.connect(InetSocketAddress(host, port), timeoutMs)
                val out = s.getOutputStream()
                // RFC 1928 SOCKS5 greeting: VER=5, NMETHODS=1, METHOD=0 (No Auth)
                out.write(byteArrayOf(0x05, 0x01, 0x00))
                out.flush()
                val inp = s.getInputStream()
                val ver = inp.read()
                val method = inp.read()
                ver == 0x05 && method == 0x00
            }
        }.getOrDefault(false)
    }

    /**
     * Returns true for loopback and private RFC1918 / link-local LAN addresses so local Wi-Fi
     * peer-to-peer sync continues uninterrupted even when Orbot/Tor SOCKS5 is active.
     */
    internal fun isLocalOrLanHost(host: String): Boolean {
        val clean = host.trim().trimStart('[').trimEnd(']').lowercase()
        if (clean == "localhost" || clean == "::1" || clean == "0:0:0:0:0:0:0:1" || clean.endsWith(".local")) {
            return true
        }
        val parts = clean.split('.')
        if (parts.size == 4) {
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            val a = octets[0]
            val b = octets[1]
            return a == 127 ||
                a == 10 ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31)
        }
        return false
    }

    /**
     * Hybrid-network socket factory:
     *  - When a local SOCKS5 proxy (Orbot :9050 / I2P :4447) is bound, `.onion`/`.b32.i2p` hosts
     *    and public clear-net peers route through SOCKS5 with unresolved DNS (preventing DNS leaks).
     *  - Local loopback & RFC1918 LAN peers stay on direct TCP so Wi-Fi mesh sync never breaks
     *    when Orbot is enabled.
     *  - When no proxy is bound, LAN / clear-net TCP peers continue syncing normally without
     *    stalling; `.onion`/`.b32.i2p` peers fail cleanly per-call and are skipped until proxy comes up.
     */
    internal fun isLoopbackHost(host: String): Boolean {
        val clean = host.trim().trimStart('[').trimEnd(']').lowercase()
        return clean == "127.0.0.1" || clean == "localhost" || clean == "::1" || clean == "0:0:0:0:0:0:0:1"
    }

    internal fun isOverlayHost(host: String): Boolean =
        host.endsWith(".onion", ignoreCase = true) ||
            host.endsWith(".b32.i2p", ignoreCase = true)

    internal fun openOutboundSocket(host: String, port: Int, timeoutMs: Int = 7_000): Socket {
        val proxyCfg = onionProxyConfig
        val overlay = isOverlayHost(host)
        val loopback = isLoopbackHost(host)
        val lan = isLocalOrLanHost(host)
        if (loopback) {
            return Socket().apply {
                soTimeout = timeoutMs
                connect(InetSocketAddress(host, port), timeoutMs)
            }
        }
        if (proxyCfg == null) {
            if (overlay) {
                throw UnboundPrivateTransportException(
                    "Overlay host $host blocked: Tor/I2P SOCKS5 proxy is offline. Tap 'Connect Orbot' to bind private transport."
                )
            }
            if (transportPolicy == TransportPrivacyPolicy.STRICT_SOVEREIGN) {
                throw UnboundPrivateTransportException(
                    "Strict Sovereign Gate blocked outbound socket to $host: private transport (Tor/I2P) is offline. Broadcasting over clear-net would expose your real IP."
                )
            }
            if (transportPolicy == TransportPrivacyPolicy.LAN_AIRGAP_ONLY && !lan) {
                throw UnboundPrivateTransportException(
                    "Local LAN Air-Gap policy blocked WAN socket to $host while Tor/I2P is offline."
                )
            }
            return Socket().apply {
                soTimeout = timeoutMs
                connect(InetSocketAddress(host, port), timeoutMs)
            }
        }
        if (transportPolicy == TransportPrivacyPolicy.STRICT_SOVEREIGN || overlay || !lan) {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(proxyCfg.host, proxyCfg.port))
            return Socket(proxy).apply {
                soTimeout = timeoutMs
                connect(InetSocketAddress.createUnresolved(host, port), timeoutMs)
            }
        }
        return Socket().apply {
            soTimeout = timeoutMs
            connect(InetSocketAddress(host, port), timeoutMs)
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
                if (!strictTorOnlyMode && !suppressMdnsMode) {
                    startNsd(port = port, peerId = localPeer.userId)
                }
                // Auto-detect local Orbot/Tor (:9050) or I2P (:4447) SOCKS5 proxy; keep re-probing in the background
                // so starting or stopping Orbot after app launch is detected automatically.
                probeAndBindLocalOnionProxy()
                launch {
                    while (isStarted) {
                        delay(if (onionProxyConfig == null) 15_000L else 30_000L)
                        if (!isStarted) break
                        probeAndBindLocalOnionProxy()
                    }
                }
                launch {
                    while (isStarted) {
                        val jitterMs = 20_000L + secureRandom.nextInt(35_000).toLong()
                        delay(jitterMs)
                        if (!isStarted || !coverTrafficEnabledMode) continue
                        emitCoverTrafficTick()
                    }
                }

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

    /**
     * Binds the persisted sovereign ML-DSA signing identity to the P2P transport channel so
     * every inbound/outbound TCP socket performs mutual post-quantum transcript authentication.
     */
    fun updateLocalSigningIdentity(
        peerId: String,
        sigAlgorithm: PqcSignatureAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
        sigPublicKeyBase64: String,
        sigPrivateKeyBase64: String
    ) {
        if (peerId.isNotBlank() && sigPublicKeyBase64.isNotBlank() && sigPrivateKeyBase64.isNotBlank()) {
            localChannelIdentity = LocalChannelIdentity(
                peerId = peerId,
                sigAlgorithm = sigAlgorithm,
                sigPublicKeyBase64 = sigPublicKeyBase64,
                sigPrivateKeyBase64 = sigPrivateKeyBase64
            )
        }
    }

    fun getAuthenticatedPeerIds(): Set<String> = synchronized(authenticatedPeerIds) {
        authenticatedPeerIds.toSet()
    }

    private fun resolveLocalChannelIdentity(): LocalChannelIdentity {
        val existing = localChannelIdentity
        val expectedPeerId = localIdentityPeer?.userId
        if (existing != null && (expectedPeerId.isNullOrBlank() || existing.peerId == expectedPeerId)) {
            return existing
        }
        val generated = P2pSecureChannel.generateEphemeralIdentity(expectedPeerId ?: "local_peer")
        localChannelIdentity = generated
        return generated
    }

    private fun recordAuthenticatedPeer(auth: P2pSecureChannel.PeerAuthInfo) {
        if (auth.peerId.isBlank() || auth.peerId in blacklistedPeerIds) return
        val previousFp = authenticatedPeerKeys.putIfAbsent(auth.peerId, auth.sigPubKeySha3)
        if (previousFp != null && previousFp != auth.sigPubKeySha3) {
            // Pin violation: remote peer attempted to change signing key for an already-authenticated peerId
            penalizePeer(auth.peerId, 100)
            throw SecurityException("Signing key pin mismatch for peer ${auth.peerId.take(12)}")
        }
        authenticatedPeerIds.add(auth.peerId)
    }

    fun currentGatedInvite(): GatedPeerInvite {
        val status = _meshStatus.value
        val peer = localIdentityPeer ?: return GatedPeerInvite(
            capability = InviteTransportCapability.UNBOUND_TOR_REFUSED,
            verifiedUri = "",
            airgapKeyUri = "",
            lanInviteUri = "",
            warningMessage = "Identity initializing…"
        )
        val onionHost = status.rendezvousOnionHost.ifBlank { P2pInviteCodec.deriveV3OnionHost(peer.userId) }
        return P2pInviteCodec.encodeGated(
            localIp = status.localIpAddress,
            port = status.listeningPort,
            peer = peer,
            isOnionProxyBound = onionProxyConfig != null,
            onionHostOverride = onionHost
        )
    }

    /**
     * Returns only a **verified** `.onion` invite URI when Tor/I2P SOCKS5 is bound.
     * Refuses to emit a bare `.onion` invite on unproxied devices so the app never makes
     * a routing promise it cannot honor.
     */
    fun currentInviteUri(): String = currentGatedInvite().verifiedUri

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
            if (parsed.transportCapability == InviteTransportCapability.AIRGAP_KEY_ONLY) {
                val airgapPeer = parsed.peer.copy(
                    isOnline = false,
                    isDirectTcpConnected = false,
                    lastSeenMillis = System.currentTimeMillis()
                )
                if (airgapPeer.userId.isNotBlank() && airgapPeer.userId != localIdentityPeer?.userId) {
                    peerMap[airgapPeer.userId] = airgapPeer
                    refreshDiversityMetrics()
                }
                _meshStatus.update {
                    it.copy(lastRelayNote = "Imported offline Air-Gap keys for ${airgapPeer.displayName} (no socket opened)")
                }
                return@runCatching airgapPeer
            }
            val resolvedEndpoint = if (parsed.isRendezvousTransport) {
                val mappedLan = lanRendezvousTable[parsed.host.lowercase()]
                when {
                    mappedLan != null -> mappedLan
                    onionProxyConfig != null -> parsed.host to parsed.port
                    else -> throw UnboundPrivateTransportException(
                        "This peer requires Tor/I2P (${parsed.host.take(14)}…). Start Orbot before dialing."
                    )
                }
            } else {
                parsed.host to parsed.port
            }
            val expectedPeerId = parsed.peer.userId.takeIf {
                it.isNotBlank() && !it.startsWith("peer_") || parsed.isRendezvousTransport
            }
            val remoteInfo = sendAndAwaitHandshake(
                host = resolvedEndpoint.first,
                port = resolvedEndpoint.second,
                fallbackPeer = parsed.peer,
                expectedPeerId = expectedPeerId?.takeIf { it.isNotBlank() }
            )
            if (remoteInfo.userId in blacklistedPeerIds) {
                error("Peer ${remoteInfo.userId.take(10)} is quarantined for relay behavior violations.")
            }
            if (parsed.isRendezvousTransport) {
                registerLanRendezvous(parsed.host, resolvedEndpoint.first, resolvedEndpoint.second)
            }
            registerConnectedPeer(remoteInfo)
            runCatching {
                val localSnap = snapshotProvider()
                sendEnvelopeOnce(
                    host = resolvedEndpoint.first,
                    port = resolvedEndpoint.second,
                    envelope = P2pWireEnvelope.SnapshotResponse(localSnap),
                    expectedPeerId = remoteInfo.userId
                )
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
            val allLivePeers = peerMap.values.filter {
                it.userId !in blacklistedPeerIds && it.host.isNotBlank() && it.port > 0
            }
            if (allLivePeers.isEmpty()) {
                _meshStatus.update {
                    it.copy(
                        dandelionMode = "Standalone Local DAG",
                        activeStemHops = 0,
                        lastRelayNote = "Committed to sovereign local DAG (0 TCP peers paired)"
                    )
                }
                return@runCatching "Committed locally (no remote TCP peers connected yet)"
            }
            val livePeers = if (onionProxyConfig != null || transportPolicy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE) {
                allLivePeers
            } else {
                allLivePeers.filter { peer ->
                    isLoopbackHost(peer.host) ||
                        (transportPolicy == TransportPrivacyPolicy.LAN_AIRGAP_ONLY && isLocalOrLanHost(peer.host))
                }
            }
            if (livePeers.isEmpty()) {
                val blockMsg = "Broadcast halted: private transport (Tor/I2P) is offline. Outbound clear-net relay blocked under ${transportPolicy.label}."
                _meshStatus.update {
                    it.copy(
                        dandelionMode = "HALTED — NO PROXY",
                        activeStemHops = 0,
                        lastRelayNote = blockMsg
                    )
                }
                throw UnboundPrivateTransportException(blockMsg)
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
                val bucketBytes = sendEnvelopeOnce(
                    host = stemPeer.host,
                    port = stemPeer.port,
                    envelope = stemEnvelope,
                    expectedPeerId = stemPeer.userId
                )
                _meshStatus.update {
                    it.copy(
                        dandelionMode = "Dandelion++ Hardened ($stemHops hops)",
                        activeStemHops = stemHops,
                        paddedBucketBytes = bucketBytes,
                        lastRelayNote = "Stemmed via rdv=$rotatingRdvTag (+${hopDelayMs}ms, ${bucketBytes}B PQ-encrypted)",
                        totalPacketsRelayed = it.totalPacketsRelayed + 1
                    )
                }
                "Dandelion++ hardened stem ($stemHops hops, rdv=$rotatingRdvTag, ${bucketBytes}B padded)"
            } else {
                val fluffEnvelope = P2pWireEnvelope.FluffLedgerBroadcast(packetId = packetId, snapshot = snapshot)
                var bucketBytes = 0
                livePeers.forEach { peer ->
                    runCatching {
                        bucketBytes = sendEnvelopeOnce(
                            host = peer.host,
                            port = peer.port,
                            envelope = fluffEnvelope,
                            expectedPeerId = peer.userId
                        )
                    }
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
                sendEnvelopeOnce(
                    host = targetPeer.host,
                    port = targetPeer.port,
                    envelope = envelope,
                    expectedPeerId = targetPeer.userId
                )
                _meshStatus.update {
                    it.copy(
                        lastRelayNote = "PGP P2P msg delivered over PQ-encrypted channel to ${targetPeer.displayName}",
                        totalPacketsRelayed = it.totalPacketsRelayed + 1
                    )
                }
                "Delivered over mutually authenticated PQ channel to ${targetPeer.displayName} (RAM-only)"
            } else {
                val status = _meshStatus.value
                if (status.isListening && status.listeningPort > 0 && recipientPeerId == localIdentityPeer?.userId) {
                    sendEnvelopeOnce("127.0.0.1", status.listeningPort, envelope, expectedPeerId = localIdentityPeer?.userId)
                    "Delivered via PQ-encrypted local loopback"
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
                sendEnvelopeOnce(
                    host = targetPeer.host,
                    port = targetPeer.port,
                    envelope = P2pWireEnvelope.ChatWipe(signal),
                    expectedPeerId = targetPeer.userId
                )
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
            val remoteIp = sock.inetAddress?.hostAddress ?: "127.0.0.1"
            val session = runCatching {
                val s = P2pSecureChannel.performServerHandshake(sock, resolveLocalChannelIdentity())
                if (s.remotePeer.peerId in blacklistedPeerIds) {
                    throw SecurityException("Peer ${s.remotePeer.peerId.take(10)} is quarantined")
                }
                recordAuthenticatedPeer(s.remotePeer)
                s
            }.getOrElse {
                // Reject unencrypted, unauthenticated, or tampered handshakes strictly.
                peerMap.values.find { it.host == remoteIp }?.let { penalizePeer(it.userId, 25) }
                return
            }

            val rawLine = runCatching { session.receiveJson() }.getOrNull() ?: return
            val line = rawLine.trim()
            val envelope = runCatching { json.decodeFromString<P2pWireEnvelope>(line) }.getOrNull() ?: run {
                penalizePeer(session.remotePeer.peerId, 25)
                return
            }

            when (envelope) {
                is P2pWireEnvelope.Hello -> {
                    // Reject spoofed Hello peerId mismatches against the ML-DSA authenticated session identity.
                    if (envelope.peer.userId != session.remotePeer.peerId) {
                        penalizePeer(session.remotePeer.peerId, 50)
                        return
                    }
                    val peerWithHost = envelope.peer.copy(
                        host = envelope.peer.host.ifBlank { remoteIp },
                        port = envelope.listenPort.takeIf { it > 0 } ?: envelope.peer.port,
                        pgpPublicKeyBase64 = session.remotePeer.sigPublicKeyBase64,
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
                    runCatching { session.sendJson(json.encodeToString<P2pWireEnvelope>(reply)) }
                }
                is P2pWireEnvelope.SnapshotRequest -> {
                    val snap = snapshotProvider()
                    runCatching { session.sendJson(json.encodeToString<P2pWireEnvelope>(P2pWireEnvelope.SnapshotResponse(snap))) }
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
                            lastRelayNote = "Synced PQ-encrypted DAG snapshot from ${envelope.snapshot.senderLabel}",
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
                                host = nextPeer.host,
                                port = nextPeer.port,
                                envelope = envelope.copy(
                                    remainingStemHops = envelope.remainingStemHops - 1,
                                    rendezvousTag = nextRdv,
                                    hopDelayMs = hopDelayMs
                                ),
                                expectedPeerId = nextPeer.userId
                            )
                        }
                    } else {
                        val fluff = P2pWireEnvelope.FluffLedgerBroadcast(
                            packetId = envelope.packetId,
                            snapshot = envelope.snapshot
                        )
                        peers.forEach { peer ->
                            runCatching {
                                sendEnvelopeOnce(
                                    host = peer.host,
                                    port = peer.port,
                                    envelope = fluff,
                                    expectedPeerId = peer.userId
                                )
                            }
                        }
                    }
                    _meshStatus.update {
                        it.copy(
                            dandelionMode = "Dandelion++ Hardened Relay",
                            lastRelayNote = "Relayed PQ stem rdv=${envelope.rendezvousTag.ifBlank { envelope.packetId.take(8) }}",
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
                            runCatching {
                                sendEnvelopeOnce(
                                    host = peer.host,
                                    port = peer.port,
                                    envelope = envelope,
                                    expectedPeerId = peer.userId
                                )
                            }
                        }
                    _meshStatus.update {
                        it.copy(
                            lastRelayNote = "Merged PQ-authenticated fluff block from ${envelope.snapshot.senderLabel}",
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
                is P2pWireEnvelope.DecoyCover -> {
                    if (!markPacketSeen(envelope.packetId)) return
                    _meshStatus.update {
                        it.copy(coverPacketsRelayed = it.coverPacketsRelayed + 1)
                    }
                }
            }
        }
    }

    private fun emitCoverTrafficTick() {
        val candidates = peerMap.values.filter {
            it.userId !in blacklistedPeerIds && it.host.isNotBlank() && it.port > 0
        }
        if (candidates.isEmpty()) return
        val target = candidates[secureRandom.nextInt(candidates.size)]
        val decoy = P2pWireEnvelope.DecoyCover(
            packetId = "cov_${UUID.randomUUID()}",
            epochBucket = System.currentTimeMillis() / 300_000L,
            padding = "0".repeat(256)
        )
        runCatching {
            sendEnvelopeOnce(
                host = target.host,
                port = target.port,
                envelope = decoy,
                expectedPeerId = target.userId
            )
            _meshStatus.update {
                it.copy(coverPacketsRelayed = it.coverPacketsRelayed + 1)
            }
        }
    }

    private fun sendAndAwaitHandshake(
        host: String,
        port: Int,
        fallbackPeer: PeerWalletSummary,
        expectedPeerId: String? = null
    ): PeerWalletSummary {
        openOutboundSocket(host, port, timeoutMs = 10_000).use { sock ->
            val session = P2pSecureChannel.performClientHandshake(
                socket = sock,
                localIdentity = resolveLocalChannelIdentity(),
                expectedPeerId = expectedPeerId
            )
            recordAuthenticatedPeer(session.remotePeer)

            val myPeer = localIdentityPeer ?: PeerWalletSummary(
                userId = resolveLocalChannelIdentity().peerId,
                displayName = "DTRA Peer",
                walletAddress = "",
                pgpKeyId = ""
            )
            val hello = P2pWireEnvelope.Hello(
                peer = myPeer,
                listenPort = _meshStatus.value.listeningPort
            )
            session.sendJson(json.encodeToString<P2pWireEnvelope>(hello))

            val replyLine = session.receiveJson()?.trim()
            val reply = replyLine?.let { runCatching { json.decodeFromString<P2pWireEnvelope>(it) }.getOrNull() }
            return if (reply is P2pWireEnvelope.Hello && reply.peer.userId == session.remotePeer.peerId) {
                reply.peer.copy(
                    host = host,
                    port = reply.listenPort.takeIf { it > 0 } ?: port,
                    pgpPublicKeyBase64 = session.remotePeer.sigPublicKeyBase64,
                    isOnline = true,
                    isDirectTcpConnected = true,
                    lastSeenMillis = System.currentTimeMillis()
                )
            } else {
                throw SecurityException("Peer Hello identity did not match PQ-authenticated session identity")
            }
        }
    }

    private fun sendEnvelopeOnce(
        host: String,
        port: Int,
        envelope: P2pWireEnvelope,
        expectedPeerId: String? = null
    ): Int {
        val rawJson = json.encodeToString<P2pWireEnvelope>(envelope)
        val padded = NetworkAdversaryModel.padToFixedBucket(rawJson)
        openOutboundSocket(host, port, timeoutMs = 10_000).use { sock ->
            val session = P2pSecureChannel.performClientHandshake(
                socket = sock,
                localIdentity = resolveLocalChannelIdentity(),
                expectedPeerId = expectedPeerId
            )
            recordAuthenticatedPeer(session.remotePeer)
            session.sendJson(padded)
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
        val mgr = nsdManager
        if (mgr != null) {
            regListener?.let { runCatching { mgr.unregisterService(it) } }
            discListener?.let { runCatching { mgr.stopServiceDiscovery(it) } }
        }
        regListener = null
        discListener = null
        _meshStatus.update { it.copy(nsdActive = false) }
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
