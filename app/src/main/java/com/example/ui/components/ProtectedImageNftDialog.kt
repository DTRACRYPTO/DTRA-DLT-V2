package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.crypto.ImageNftVault
import com.example.dlt.DtraDataNft
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal

@Composable
fun ProtectedImageNftDialog(
    nft: DtraDataNft,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bitmap = remember(nft.imagePath) {
        ImageNftVault.loadFullBitmap(nft.imagePath)
    }
    val textMeasurer = rememberTextMeasurer()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        // Enforce OS-level FLAG_SECURE on BOTH the Dialog window and host Activity window
        // so screenshots, screen recordings, and recents snapshots are blocked while viewing.
        val dialogView = LocalView.current
        DisposableEffect(dialogView, context) {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            val activityWindow = context.findActivity()?.window
            val activityHadSecure = activityWindow?.let {
                (it.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
            } ?: false

            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

            onDispose {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (!activityHadSecure) {
                    activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 24.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, QuantumTeal.copy(alpha = 0.75f))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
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
                            imageVector = Icons.Filled.NoPhotography,
                            contentDescription = "Screenshot blocked",
                            tint = EmeraldVerified
                        )
                        Column {
                            Text(
                                text = nft.title,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${nft.tokenId} • ${nft.productCategory} • ${nft.copyrightNotice}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_protected_nft_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close protected NFT viewer"
                        )
                    }
                }

                StatusPill(
                    text = "FLAG_SECURE ACTIVE • SCREENSHOTS & RECORDING BLOCKED",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianBg)
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Screenshot-protected Image NFT ${nft.tokenId}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = QuantumTeal,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }

                    // Cryptographic owner, product & © Safeth Ministries watermark overlay
                    val watermarkText = "${nft.tokenId} • ${nft.copyrightNotice} • ${nft.ownerAddress.take(12)}"
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val measured = textMeasurer.measure(
                            text = watermarkText,
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.28f),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        rotate(degrees = -22f) {
                            val stepX = measured.size.width + 64f
                            val stepY = measured.size.height + 54f
                            var y = -size.height * 0.4f
                            while (y < size.height * 1.4f) {
                                var x = -size.width * 0.4f
                                while (x < size.width * 1.4f) {
                                    drawText(measured, topLeft = Offset(x, y))
                                    x += stepX
                                }
                                y += stepY
                            }
                        }
                    }

                    Surface(
                        color = ObsidianBg.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = EmeraldVerified,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${nft.copyrightNotice} • Private App Vault",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                MonospaceFieldRow("Product NFT ID", nft.tokenId)
                MonospaceFieldRow("Product Category", nft.productCategory)
                MonospaceFieldRow("Copyright", nft.copyrightNotice)
                MonospaceFieldRow("Owner Wallet", nft.ownerAddress)
                MonospaceFieldRow("Image SHA3-256", (nft.imageSha3 ?: nft.merkleRootSha3).take(26) + "...")
                MonospaceFieldRow("PQC Signature", nft.pqcSignaturePrefix)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close Vault")
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
