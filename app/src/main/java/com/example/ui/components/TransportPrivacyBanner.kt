package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.p2p.GatedPeerInvite
import com.example.p2p.InviteTransportCapability
import com.example.p2p.TransportPrivacyPolicy
import com.example.ui.DltUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.QuantumTeal

/**
 * Prominent fail-closed transport gate card displayed on Wallet and Nodes screens
 * whenever Tor/I2P SOCKS5 is unbound or clear-net override is active.
 */
@Composable
fun TransportPrivacyGateBanner(
    uiState: DltUiState,
    onConnectOrbot: (Boolean) -> Unit,
    onSetTransportPolicy: (TransportPrivacyPolicy) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val mesh = uiState.p2pMeshStatus
    if (mesh.isOnionProxyBound && compact) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = EmeraldContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.45f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("transport_gate_verified_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "Private transport active",
                    tint = EmeraldVerified,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Tor/I2P Verified • ${mesh.onionProxyLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldVerified,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        return
    }

    val isOverrideExposed = !mesh.isOnionProxyBound &&
        uiState.transportPolicy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE
    val isStrictLocked = !mesh.isOnionProxyBound &&
        uiState.transportPolicy == TransportPrivacyPolicy.STRICT_SOVEREIGN

    val borderColor = when {
        mesh.isOnionProxyBound -> EmeraldVerified.copy(alpha = 0.55f)
        isOverrideExposed -> CrimsonTamper
        isStrictLocked -> CrimsonTamper.copy(alpha = 0.7f)
        else -> AmberWarning.copy(alpha = 0.7f)
    }
    val containerColor = when {
        mesh.isOnionProxyBound -> EmeraldContainer.copy(alpha = 0.25f)
        isOverrideExposed -> CrimsonContainer.copy(alpha = 0.45f)
        isStrictLocked -> CrimsonContainer.copy(alpha = 0.28f)
        else -> AmberContainer.copy(alpha = 0.28f)
    }
    val accentColor = when {
        mesh.isOnionProxyBound -> EmeraldVerified
        isOverrideExposed || isStrictLocked -> CrimsonTamper
        else -> AmberWarning
    }
    val headline = when {
        mesh.isOnionProxyBound -> "Private Transport Active"
        isOverrideExposed -> "REAL IP EXPOSED — Clear-Net Override"
        isStrictLocked -> "Privacy Lock Active — Tor/I2P Offline"
        else -> "LAN Air-Gap Only — Tor/I2P Offline"
    }
    val badgeText = when {
        mesh.isOnionProxyBound -> "TOR VERIFIED"
        isOverrideExposed -> "IP EXPOSED"
        isStrictLocked -> "FAIL-CLOSED"
        else -> "LAN ONLY"
    }
    val body = when {
        mesh.isOnionProxyBound ->
            "SOCKS5 proxy verified (${mesh.onionProxyLabel}). Outbound WAN traffic and .onion invites are routed anonymously."
        isOverrideExposed ->
            "WARNING: Direct clear-net TCP is permitted while Tor/I2P is offline. Peer relays can link your real IP to DAG broadcasts."
        isStrictLocked ->
            "Outbound WAN/LAN broadcasts and bare .onion invites are halted so your real IP is never leaked. Local SQLCipher state remains private."
        else ->
            "Local RFC1918 Wi-Fi and offline Air-Gap key QR are enabled. Public WAN clear-net broadcasts stay blocked until Tor/I2P connects."
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag(
                when {
                    mesh.isOnionProxyBound -> "transport_gate_verified_banner"
                    isOverrideExposed -> "transport_gate_ip_exposed_banner"
                    else -> "transport_gate_locked_banner"
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        mesh.isOnionProxyBound -> Icons.Filled.Shield
                        isOverrideExposed -> Icons.Filled.Warning
                        isStrictLocked -> Icons.Filled.Lock
                        else -> Icons.Filled.Wifi
                    },
                    contentDescription = headline,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = badgeText,
                    containerColor = containerColor,
                    contentColor = accentColor
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!mesh.isOnionProxyBound) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onConnectOrbot(true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("transport_gate_connect_orbot_button")
                    ) {
                        Text("Connect Orbot")
                    }
                    if (isOverrideExposed) {
                        OutlinedButton(
                            onClick = { onSetTransportPolicy(TransportPrivacyPolicy.STRICT_SOVEREIGN) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("transport_gate_relock_strict_button")
                        ) {
                            Text("Re-lock Strict")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Capability-gated peer invite card:
 *  - Shows verified `.onion` QR + copy button ONLY when Tor/I2P SOCKS5 is bound.
 *  - When unbound, refuses to emit a bare `.onion` invite and offers honest
 *    **Air-Gap Key QR** (zero IP, zero `.onion`) or **LAN Local IP QR** (with explicit IP warning).
 */
@Composable
fun GatedPeerInviteCard(
    gatedInvite: GatedPeerInvite?,
    onConnectOrbot: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "nodes_invite"
) {
    val context = LocalContext.current
    var showLanOption by remember { mutableStateOf(false) }

    val invite = gatedInvite ?: return
    val isVerifiedTor = invite.isVerifiedTor
    val activeUri = when {
        isVerifiedTor -> invite.verifiedUri
        showLanOption && invite.lanInviteUri.isNotBlank() -> invite.lanInviteUri
        else -> invite.airgapKeyUri
    }
    val activeBadge = when {
        isVerifiedTor -> InviteTransportCapability.TOR_V3_VERIFIED.badgeLabel
        showLanOption && invite.lanInviteUri.isNotBlank() -> InviteTransportCapability.LAN_LOCAL_ONLY.badgeLabel
        else -> InviteTransportCapability.AIRGAP_KEY_ONLY.badgeLabel
    }
    val badgeColor = when {
        isVerifiedTor -> EmeraldVerified
        showLanOption && invite.lanInviteUri.isNotBlank() -> AmberWarning
        else -> QuantumTeal
    }
    val badgeContainer = when {
        isVerifiedTor -> EmeraldContainer
        showLanOption && invite.lanInviteUri.isNotBlank() -> AmberContainer
        else -> QuantumTeal.copy(alpha = 0.14f)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (isVerifiedTor) EmeraldVerified.copy(alpha = 0.55f) else AmberWarning.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_gated_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = "Peer Invite Capability",
                    tint = badgeColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isVerifiedTor) "Verified Tor .onion Invite" else "Invite Attestation (No Tor)",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = activeBadge,
                    containerColor = badgeContainer,
                    contentColor = badgeColor
                )
            }

            if (!isVerifiedTor && !invite.warningMessage.isNullOrBlank()) {
                Text(
                    text = invite.warningMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showLanOption,
                        onClick = { showLanOption = false },
                        label = { Text("Air-Gap Key QR") },
                        modifier = Modifier.testTag("${testTagPrefix}_airgap_mode_chip")
                    )
                    if (invite.lanInviteUri.isNotBlank()) {
                        FilterChip(
                            selected = showLanOption,
                            onClick = { showLanOption = true },
                            label = { Text("LAN IP QR") },
                            modifier = Modifier.testTag("${testTagPrefix}_lan_mode_chip")
                        )
                    }
                }
            }

            if (!isVerifiedTor && showLanOption && invite.lanInviteUri.isNotBlank()) {
                Text(
                    text = "Caution: LAN invite embeds your local RFC1918 Wi-Fi IP for same-router pairing only.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (activeUri.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpandableTinyQrCode(
                        value = activeUri,
                        dialogTitle = when {
                            isVerifiedTor -> "Verified Tor .onion Invite"
                            showLanOption -> "Local LAN IP Invite (Wi-Fi Only)"
                            else -> "Air-Gap Offline Key QR"
                        },
                        dialogSubtitle = when {
                            isVerifiedTor -> "Routed via bound Tor/I2P SOCKS5 proxy"
                            showLanOption -> "Contains local LAN IP — do not post publicly"
                            else -> "Zero IP, zero .onion — shares PQ public keys offline"
                        },
                        thumbnailSize = 48.dp,
                        accentColor = badgeColor,
                        testTag = "${testTagPrefix}_tiny_qr",
                        expandDialogTestTag = "${testTagPrefix}_expanded_qr_dialog"
                    )
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val label = when {
                                isVerifiedTor -> "DTRA Verified Tor Invite"
                                showLanOption -> "DTRA LAN Local Invite"
                                else -> "DTRA Air-Gap Key Invite"
                            }
                            clipboard.setPrimaryClip(ClipData.newPlainText(label, activeUri))
                            Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_${testTagPrefix}_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            when {
                                isVerifiedTor -> "Copy Verified .onion"
                                showLanOption -> "Copy LAN IP Invite"
                                else -> "Copy Air-Gap Key URI"
                            }
                        )
                    }
                }
            }

            if (!isVerifiedTor) {
                OutlinedButton(
                    onClick = { onConnectOrbot(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}_connect_orbot_button")
                ) {
                    Text("Connect Orbot to Unlock Verified .onion")
                }
            }
        }
    }
}
