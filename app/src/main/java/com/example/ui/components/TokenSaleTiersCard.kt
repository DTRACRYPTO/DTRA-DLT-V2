package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTokenSaleTiers
import com.example.dlt.EvaluatedSaleTier
import com.example.dlt.SaleTierStatus
import com.example.dlt.TokenSaleScheduleSnapshot
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.QuantumTeal
import com.example.ui.theme.QuantumTealContainer
import java.math.RoundingMode
import java.util.Locale

@Composable
fun TokenSaleTiersCard(
    schedule: TokenSaleScheduleSnapshot,
    modifier: Modifier = Modifier
) {
    val active = schedule.activeTier
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("token_sale_tiers_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = QuantumTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Timed Sale Tiers (2 Weeks Each)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Auto-switches when the 2-week timer ends or allocation sells out",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = if (active != null) "${active.spec.label.uppercase(Locale.US)} LIVE" else "SALE ENDED",
                    containerColor = if (active != null) EmeraldContainer else AmberContainer,
                    contentColor = if (active != null) EmeraldVerified else AmberWarning
                )
            }

            if (active != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = QuantumTealContainer,
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("token_sale_active_countdown_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Current Price (${active.spec.label})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(Locale.US, "\$%.2f / DTRA", active.spec.priceUsd),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = QuantumTeal
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (active.spec.tierNumber < 4) "Auto-Switches In" else "Tier 4 Closes In",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DtraTokenSaleTiers.formatCountdown(schedule.countdownMillis),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldVerified,
                                modifier = Modifier.testTag("token_sale_countdown_text")
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                schedule.tiers.forEach { tier ->
                    TierProgressRow(tier = tier)
                }
            }
        }
    }
}

@Composable
private fun TierProgressRow(tier: EvaluatedSaleTier) {
    val isActive = tier.status == SaleTierStatus.ACTIVE
    val (badgeText, badgeBg, badgeFg) = when (tier.status) {
        SaleTierStatus.ACTIVE -> Triple("ACTIVE", EmeraldContainer, EmeraldVerified)
        SaleTierStatus.UPCOMING -> Triple("NEXT", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        SaleTierStatus.ENDED_TIME -> Triple("ENDED", AmberContainer, AmberWarning)
        SaleTierStatus.SOLD_OUT -> Triple("SOLD OUT", AmberContainer, AmberWarning)
    }

    val allocationLabel = if (tier.spec.fixedAllocationTokens != null) {
        "${DtraTokenRegistry.formatWholeUnits(tier.allocationTokens)} DTRA"
    } else {
        "Remaining (${DtraTokenRegistry.formatWholeUnits(tier.allocationTokens)} DTRA)"
    }
    val remainingWhole = tier.remainingTokens.setScale(0, RoundingMode.DOWN).toBigInteger()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) EmeraldContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) QuantumTeal else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("token_sale_tier_row_${tier.spec.tierNumber}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${tier.spec.label} • ${String.format(Locale.US, "\$%.2f", tier.spec.priceUsd)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isActive) QuantumTeal else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusPill(
                        text = badgeText,
                        containerColor = badgeBg,
                        contentColor = badgeFg
                    )
                }
                Text(
                    text = "2 wks",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Supply: $allocationLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${DtraTokenRegistry.formatWholeUnits(remainingWhole)} left",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (isActive) EmeraldVerified else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LinearProgressIndicator(
                progress = { tier.progressFraction },
                color = if (isActive) QuantumTeal else MaterialTheme.colorScheme.outline,
                trackColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
            )
        }
    }
}
