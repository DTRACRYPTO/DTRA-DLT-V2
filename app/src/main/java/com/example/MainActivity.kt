package com.example

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.notifications.DepositAlert
import com.example.notifications.DepositNotificationHelper
import com.example.ui.DltViewModel
import com.example.ui.components.MerkleProofDialog
import com.example.ui.components.ProtectedImageNftDialog
import com.example.ui.components.StatusPill
import com.example.ui.screens.AuditScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.MarketEscrowScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.DtraQuantumTheme
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.QuantumTeal
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
object UploadRoute

@Serializable
object MarketRoute

@Serializable
object LedgerRoute

@Serializable
object WalletRoute

@Serializable
object AuditRoute

private data class NavDestinationItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DtraQuantumTheme {
                DtraAuthRoot()
            }
        }
    }
}

@Composable
fun DtraAuthRoot() {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onSignedIn = {
                currentUser = auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            val context = LocalContext.current
            val app = context.applicationContext as Application
            val coroutineScope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            val resolvedEmail = user.email?.takeIf { it.isNotBlank() }
                ?: user.providerData.firstOrNull { !it.email.isNullOrBlank() }?.email
                ?: ""

            val vm: DltViewModel = viewModel(
                key = user.uid,
                factory = DltViewModel.factory(
                    application = app,
                    uid = user.uid,
                    displayName = user.displayName ?: "",
                    email = resolvedEmail
                )
            )

            DtraQuantumApp(
                viewModel = vm,
                currentUser = user,
                onSignOut = {
                    coroutineScope.launch {
                        withContext(NonCancellable) {
                            vm.prepareSignOut()
                            auth.signOut()
                            runCatching {
                                credentialManager.clearCredentialState(ClearCredentialStateRequest())
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun DtraQuantumApp(
    viewModel: DltViewModel,
    currentUser: FirebaseUser,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        DepositNotificationHelper.ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val navItems = remember {
        listOf(
            NavDestinationItem(
                route = UploadRoute,
                labelRes = R.string.nav_upload,
                selectedIcon = Icons.Filled.CloudUpload,
                unselectedIcon = Icons.Outlined.CloudUpload,
                testTag = "nav_upload"
            ),
            NavDestinationItem(
                route = MarketRoute,
                labelRes = R.string.nav_market,
                selectedIcon = Icons.Filled.Storefront,
                unselectedIcon = Icons.Outlined.Storefront,
                testTag = "nav_market"
            ),
            NavDestinationItem(
                route = LedgerRoute,
                labelRes = R.string.nav_ledger,
                selectedIcon = Icons.Filled.AccountTree,
                unselectedIcon = Icons.Outlined.AccountTree,
                testTag = "nav_ledger"
            ),
            NavDestinationItem(
                route = WalletRoute,
                labelRes = R.string.nav_wallet,
                selectedIcon = Icons.Filled.AccountBalanceWallet,
                unselectedIcon = Icons.Outlined.AccountBalanceWallet,
                testTag = "nav_wallet"
            ),
            NavDestinationItem(
                route = AuditRoute,
                labelRes = R.string.nav_audit,
                selectedIcon = Icons.Filled.FactCheck,
                unselectedIcon = Icons.Outlined.FactCheck,
                testTag = "nav_audit"
            )
        )
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(uiState.activeDepositAlert?.id) {
        if (uiState.activeDepositAlert != null) {
            delay(8_000L)
            viewModel.dismissDepositAlert()
        }
    }

    uiState.activeMerkleVerification?.let { (record, proof) ->
        MerkleProofDialog(
            record = record,
            proof = proof,
            onDismiss = viewModel::dismissMerkleProof
        )
    }

    uiState.activeProtectedNft?.let { protectedNft ->
        ProtectedImageNftDialog(
            nft = protectedNft,
            onDismiss = viewModel::dismissProtectedNft
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDest = navBackStackEntry?.destination

        fun navigateToTab(route: Any) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                SharedNetworkStatusBar(
                    displayName = currentUser.displayName ?: currentUser.email ?: "DTRA Peer",
                    onlineNodes = uiState.onlineValidatorCount,
                    totalNodes = uiState.validators.size,
                    peerCount = uiState.sharedPeerCount,
                    onSignOut = onSignOut
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        navItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            val label = stringResource(item.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        navItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                if (uiState.isInitializing) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = QuantumTeal)
                            Text(
                                text = "Syncing shared DTRA-DLT network...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    NavHost(
                        navController = navController,
                        startDestination = UploadRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<UploadRoute> {
                            UploadScreen(
                                uiState = uiState,
                                onSelectPlatform = viewModel::selectPlatform,
                                onSelectSigner = viewModel::selectSignerNode,
                                onImportCsvUri = { uri -> viewModel.importCsvFromUri(context, uri) },
                                onSubmitPreview = viewModel::submitPreviewToMempool,
                                onSealConsensusRound = viewModel::sealPendingRound
                            )
                        }
                        composable<MarketRoute> {
                            MarketEscrowScreen(
                                uiState = uiState,
                                onCaptureItemPhoto = viewModel::sealCapturedItemPhoto,
                                onUploadItemPhoto = { uri -> viewModel.sealUploadedProductPhoto(context, uri) },
                                onGenerateProductArt = viewModel::generateProductArtworkForListing,
                                onCreateListing = viewModel::createMarketplaceListing,
                                onRemoveListing = viewModel::removeMarketplaceListing,
                                onBuyWithEscrow = viewModel::buyWithBitcoinStyleEscrow,
                                onUpdateTracking = viewModel::updateEscrowTrackingDelivered,
                                onSubmitFeedback = viewModel::submitEscrowFeedback,
                                onRefundEscrow = viewModel::refundEscrow,
                                onRegeneratePgpKey = viewModel::regenerateUserPgpKey,
                                onInspectNft = viewModel::inspectProtectedNftById
                            )
                        }
                        composable<LedgerRoute> {
                            LedgerScreen(
                                uiState = uiState,
                                onVerifyMerkleProof = viewModel::verifyRecordMerkleProof,
                                onEncryptBuyerPackage = viewModel::encryptBuyerPackage,
                                onMintProductNft = viewModel::mintProductNft,
                                onTransferNft = viewModel::transferDatasetNft,
                                onInspectNft = viewModel::inspectProtectedNft,
                                onBuildExportJson = viewModel::buildExportSnapshotJson
                            )
                        }
                        composable<WalletRoute> {
                            WalletScreen(
                                uiState = uiState,
                                onTransferSafeth = viewModel::submitSafethTransfer,
                                onRotateDtraAddress = viewModel::rotateRandomDtraAddress,
                                onRefreshPurchaseQuotes = viewModel::refreshPurchaseQuotes,
                                onNewPurchaseOrderId = viewModel::generateNewPurchaseOrderId,
                                onVerifyOnChainPurchase = viewModel::verifyOnChainTokenPurchase,
                                onLaunchNativeTokens = viewModel::launchNativeTokens,
                                onDeployAllContracts = viewModel::launchAllSmartContracts,
                                onMintSafethCash = viewModel::mintAdditionalSafethCash,
                                onSendFromTreasury = viewModel::sendFromAdminTreasuryControlWallet
                            )
                        }
                        composable<AuditRoute> {
                            AuditScreen(
                                uiState = uiState,
                                onRunFullAudit = viewModel::runFullChainAudit,
                                onInjectTamper = viewModel::injectTamper,
                                onRestoreRecord = viewModel::restoreRecord,
                                onResetGenesis = viewModel::resetChainToGenesis,
                                onRunBenchmarks = viewModel::runPqcBenchmarks,
                                onToggleNodeOnline = viewModel::toggleNodeOnline,
                                onRotateKemKey = viewModel::rotateNodeKemKey,
                                onRunKemHandshake = viewModel::runKemHandshakeTest,
                                onLaunchAllContracts = viewModel::launchAllSmartContracts,
                                onDeployCustomContract = viewModel::deployCustomEncryptedContract,
                                onTestEncryptedContract = viewModel::testEncryptedContractExecution
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.activeDepositAlert != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            uiState.activeDepositAlert?.let { alert ->
                DepositPopupBanner(
                    alert = alert,
                    onViewWallet = {
                        viewModel.dismissDepositAlert()
                        navigateToTab(WalletRoute)
                    },
                    onDismiss = viewModel::dismissDepositAlert
                )
            }
        }
    }
}

@Composable
private fun DepositPopupBanner(
    alert: DepositAlert,
    onViewWallet: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.5.dp, EmeraldVerified),
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("deposit_popup_notification")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmeraldContainer
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = "Token deposit received",
                    tint = EmeraldVerified,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Deposit Received!",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldVerified
                )
                Text(
                    text = "+${alert.amountFormatted} ${alert.symbol} • Round #${alert.roundNumber}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onViewWallet,
                modifier = Modifier.testTag("deposit_popup_view_wallet_button")
            ) {
                Text("Wallet", color = QuantumTeal)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("deposit_popup_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss deposit alert",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SharedNetworkStatusBar(
    displayName: String,
    onlineNodes: Int,
    totalNodes: Int,
    peerCount: Int,
    onSignOut: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Hub,
                    contentDescription = "Shared DTRA Network",
                    tint = QuantumTeal,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$peerCount Peer(s) • $onlineNodes/${totalNodes.coerceAtLeast(4)} Nodes Synced",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(
                    text = "LIVE SYNC",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.sign_out),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
