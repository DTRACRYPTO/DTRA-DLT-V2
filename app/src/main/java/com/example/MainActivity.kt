package com.example

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.example.ui.components.IncognitoInputScope
import com.example.ui.components.MerkleProofDialog
import com.example.ui.components.PrivacyLockGate
import com.example.ui.components.ProtectedImageNftDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletOnboardingScreen
import com.example.ui.screens.AuditScreen
import com.example.ui.screens.DappsScreen
import com.example.ui.screens.HashDeltaScreen
import com.example.ui.screens.IdentityVaultScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.MarketEscrowScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.TokenLaunchpadScreen
import com.example.ui.screens.TokenSaleScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.QuantumTeal
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
object UploadRoute

@Serializable
object MarketRoute

@Serializable
object DappsRoute

@Serializable
object LedgerRoute

@Serializable
object WalletRoute

@Serializable
object AuditRoute

@Serializable
object MessagesRoute

@Serializable
object IdentityVaultRoute

@Serializable
object HashDeltaRoute

@Serializable
object TokenLaunchpadRoute

@Serializable
object TokenSaleRoute

private data class NavDestinationItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DtraQuantumThemeRoot(application = application)
        }
    }
}

@Composable
private fun DtraQuantumThemeRoot(application: Application) {
    com.example.ui.theme.DtraQuantumTheme {
        val vm: DltViewModel = viewModel(factory = DltViewModel.factory(application))
        DtraQuantumApp(viewModel = vm)
    }
}

@Composable
fun DtraQuantumApp(
    viewModel: DltViewModel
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
                route = DappsRoute,
                labelRes = R.string.nav_dapps,
                selectedIcon = Icons.Filled.Apps,
                unselectedIcon = Icons.Outlined.Apps,
                testTag = "nav_dapps"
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

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val isMessagesScreen = currentDest?.hasRoute(MessagesRoute::class) == true
    val needsSecureScreen = isMessagesScreen || uiState.activeProtectedNft != null || uiState.isAppLocked || uiState.showWalletOnboarding

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, needsSecureScreen) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    viewModel.sweepExpiredMessagesNow()
                    viewModel.probeOrbotProxy(launchOrbotIfNeeded = false)
                    com.example.ui.SecureWindowGuard.setScreenshotBlocked(context.findActivity(), needsSecureScreen)
                }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppBackgrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

        // Protect RAM-only private messages and protected NFT views against screenshots & recents snapshots
        DisposableEffect(needsSecureScreen) {
            val activity = context.findActivity()
            com.example.ui.SecureWindowGuard.setScreenshotBlocked(activity, needsSecureScreen)
            onDispose {
                com.example.ui.SecureWindowGuard.setScreenshotBlocked(activity, false)
            }
        }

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
                    displayName = uiState.userDisplayName.ifBlank { "Sovereign Peer" },
                    onlineNodes = uiState.onlineValidatorCount,
                    totalNodes = uiState.validators.size,
                    peerCount = uiState.sharedPeerCount,
                    directTcpCount = uiState.p2pMeshStatus.connectedPeerCount,
                    unreadChatCount = uiState.unreadChatCount,
                    onOpenMessages = {
                        navController.navigate(MessagesRoute) {
                            launchSingleTop = true
                        }
                    },
                    onOpenIdentityVault = {
                        navController.navigate(IdentityVaultRoute) {
                            launchSingleTop = true
                        }
                    }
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
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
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
                                text = "Starting Sovereign P2P Mesh & DTRA-DLT...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    IncognitoInputScope {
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
                                    onRegeneratePgpKey = viewModel::rotatePgpAndRingKeys,
                                    onInspectNft = viewModel::inspectProtectedNftById,
                                    onTogglePriceApi = viewModel::togglePriceOracleApi,
                                    onTogglePriceApiLanExposure = viewModel::setAllowPriceApiLanExposure,
                                    onOpenWebsiteBrowser = viewModel::openWebsiteInBrowser
                                )
                            }
                            composable<DappsRoute> {
                                DappsScreen(
                                    uiState = uiState,
                                    onOpenMarket = { navigateToTab(MarketRoute) },
                                    onOpenMessages = {
                                        navController.navigate(MessagesRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenWallet = { navigateToTab(WalletRoute) },
                                    onOpenUpload = { navigateToTab(UploadRoute) },
                                    onOpenIdentityVault = {
                                        navController.navigate(IdentityVaultRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenHashDelta = {
                                        navController.navigate(HashDeltaRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenTokenLaunchpad = {
                                        navController.navigate(TokenLaunchpadRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenTokenSale = {
                                        navController.navigate(TokenSaleRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onRunHashDeltaOneClick = { viewModel.runHashDeltaOnDtra() },
                                    onOpenWebsiteBrowser = viewModel::openWebsiteInBrowser,
                                    onLaunchAllContracts = viewModel::launchAllSmartContracts,
                                    onDeployCustomContract = viewModel::deployCustomEncryptedContract,
                                    onTestEncryptedContract = viewModel::testEncryptedContractExecution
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
                                    onSetPrivacyDefaultOn = viewModel::setPrivacyDefaultOn,
                                    onRefreshPurchaseQuotes = viewModel::refreshPurchaseQuotes,
                                    onNewPurchaseOrderId = viewModel::generateNewPurchaseOrderId,
                                    onVerifyOnChainPurchase = viewModel::verifyOnChainTokenPurchase,
                                    onLaunchTokensAndContracts = viewModel::launchAllTokensAndContracts,
                                    onLaunchNativeTokens = viewModel::launchNativeTokens,
                                    onDeployAllContracts = viewModel::launchAllSmartContracts,
                                    onResetAndRedeployContracts = viewModel::resetAndRedeploySmartContracts,
                                    onMintSafethCash = viewModel::mintAdditionalSafethCash,
                                    onSendFromTreasury = viewModel::sendFromAdminTreasuryControlWallet,
                                    onOpenIdentityVault = {
                                        navController.navigate(IdentityVaultRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenTokenLaunchpad = {
                                        navController.navigate(TokenLaunchpadRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenHashDelta = {
                                        navController.navigate(HashDeltaRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenTokenSale = {
                                        navController.navigate(TokenSaleRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onListOnDex = viewModel::listTokenOnHashDeltaDex,
                                    onBuildRecoveryKey = viewModel::buildFullRecoveryKey,
                                    onExportRecoveryFile = viewModel::exportRecoveryKeyToFile,
                                    onRestoreFromKey = viewModel::restoreWalletFromRecoveryKey,
                                    onRestoreFromFile = viewModel::restoreWalletFromFile,
                                    onClearRecoveryFeedback = viewModel::clearRecoveryFeedback,
                                    onConnectOrbot = viewModel::probeOrbotProxy,
                                    onSetTransportPolicy = viewModel::setTransportPolicy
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
                                    onConnectP2pPeer = viewModel::connectToP2pPeer,
                                    onRefreshLanDiscovery = viewModel::refreshLanPeerDiscovery,
                                    onConnectOrbot = viewModel::probeOrbotProxy,
                                    onSetStrictTorOnly = viewModel::setStrictTorOnly,
                                    onSetTransportPolicy = viewModel::setTransportPolicy,
                                    onSetSuppressMdns = viewModel::setSuppressMdnsDiscovery,
                                    onSetCoverTrafficEnabled = viewModel::setCoverTrafficEnabled,
                                    onConfigurePrivacyLock = viewModel::configurePrivacyLock,
                                    onDisablePrivacyLock = viewModel::disablePrivacyLock,
                                    onLockAppNow = viewModel::lockAppNow,
                                    onBootstrapRingPool = { viewModel.bootstrapRingPool(25) },
                                    onLaunchAllContracts = viewModel::launchAllSmartContracts,
                                    onDeployCustomContract = viewModel::deployCustomEncryptedContract,
                                    onTestEncryptedContract = viewModel::testEncryptedContractExecution,
                                    onOpenWallet = { navigateToTab(WalletRoute) }
                                )
                            }
                        composable<MessagesRoute> {
                            MessagesScreen(
                                uiState = uiState,
                                onSelectPeer = viewModel::selectChatPeer,
                                onConnectP2pPeer = viewModel::connectToP2pPeer,
                                onSetChatTtl = viewModel::setChatTtl,
                                onSetBurnAfterRead = viewModel::setChatBurnAfterRead,
                                onSendEphemeralMessage = viewModel::sendEphemeralPgpMessage,
                                onEraseMessageNow = viewModel::eraseEphemeralMessageNow,
                                onWipeConversationNow = viewModel::wipeConversationNow,
                                onPanicWipeAll = viewModel::panicWipeAllMessagesWithTeamFee,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<IdentityVaultRoute> {
                            IdentityVaultScreen(
                                uiState = uiState,
                                onSwitchIdentity = viewModel::switchLocalIdentity,
                                onCreateIdentity = viewModel::createLocalIdentity,
                                onUpdateIdentityAlias = viewModel::updateActiveIdentityAlias,
                                onRotateKeys = viewModel::rotatePgpAndRingKeys,
                                onExportBackupJson = viewModel::exportIdentityBackupJson,
                                onPinGenesisAdminKey = viewModel::pinActiveIdentityAsTreasuryAdmin,
                                onBuildRecoveryKey = viewModel::buildFullRecoveryKey,
                                onExportRecoveryFile = viewModel::exportRecoveryKeyToFile,
                                onRestoreFromKey = viewModel::restoreWalletFromRecoveryKey,
                                onRestoreFromFile = viewModel::restoreWalletFromFile,
                                onClearRecoveryFeedback = viewModel::clearRecoveryFeedback,
                                onConnectOrbot = viewModel::probeOrbotProxy,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<HashDeltaRoute> {
                            HashDeltaScreen(
                                uiState = uiState,
                                onEnsureApiStarted = viewModel::ensureExchangeApiStarted,
                                onListTokenOnDex = viewModel::listTokenOnHashDeltaDex,
                                onFillDexOrder = viewModel::fillHashDeltaDexOrder,
                                onCancelDexOrder = viewModel::cancelHashDeltaDexOrder,
                                onBuildOrderBookJson = viewModel::buildApiOrderBookJson,
                                onBuildTokensJson = viewModel::buildApiTokensJson,
                                onBuildPricesJson = viewModel::buildApiPricesJson,
                                onBuildSummaryJson = viewModel::buildApiSummaryJson,
                                onRunOneClickHashDelta = { viewModel.runHashDeltaOnDtra() },
                                onRunCustomHashDelta = { base, tgt, lbl ->
                                    viewModel.runHashDeltaOnDtra(
                                        baselineInput = base,
                                        targetInput = tgt,
                                        operationLabel = lbl
                                    )
                                },
                                onOpenTokenLaunchpad = {
                                    navController.navigate(TokenLaunchpadRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<TokenLaunchpadRoute> {
                            TokenLaunchpadScreen(
                                uiState = uiState,
                                onLaunchToken = viewModel::launchCompanyOrUserToken,
                                onMintCustomToken = viewModel::mintCompanyOrUserToken,
                                onOpenHashDelta = {
                                    navController.navigate(HashDeltaRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<TokenSaleRoute> {
                            TokenSaleScreen(
                                uiState = uiState,
                                onRefreshQuotes = { allowDirect ->
                                    viewModel.refreshPurchaseQuotes(allowClearnetQuoteFeed = allowDirect)
                                },
                                onNewOrderId = viewModel::generateNewPurchaseOrderId,
                                onVerifyOnChainPurchase = viewModel::verifyOnChainTokenPurchase,
                                onBack = { navController.popBackStack() }
                            )
                        }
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

        if (!uiState.isInitializing && uiState.showWalletOnboarding && !uiState.isAppLocked) {
            WalletOnboardingScreen(
                uiState = uiState,
                onConfirmNewWallet = viewModel::completeWalletOnboarding,
                onRegenerateKeys = viewModel::regenerateOnboardingWallet,
                onRestoreFromKey = viewModel::restoreWalletFromRecoveryKey,
                onRestoreFromFile = viewModel::restoreWalletFromFile,
                onClearFeedback = viewModel::clearRecoveryFeedback
            )
        }

        if (uiState.isAppLocked) {
            PrivacyLockGate(
                biometricEnabled = uiState.isBiometricLockEnabled,
                onSubmitPin = viewModel::unlockWithPin,
                onBiometricSuccess = viewModel::unlockWithBiometric
            )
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
    directTcpCount: Int,
    unreadChatCount: Int,
    onOpenMessages: () -> Unit,
    onOpenIdentityVault: () -> Unit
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
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Hub,
                    contentDescription = "Sovereign P2P DTRA Mesh",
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
                        text = "$peerCount Peer(s) ($directTcpCount TCP) • $onlineNodes/${totalNodes.coerceAtLeast(4)} Nodes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                StatusPill(
                    text = "P2P MESH",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
                IconButton(
                    onClick = onOpenMessages,
                    modifier = Modifier.testTag("open_messages_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadChatCount > 0) {
                                Badge {
                                    Text(unreadChatCount.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChatBubble,
                            contentDescription = "Ephemeral PGP Private Chat",
                            tint = QuantumTeal
                        )
                    }
                }
                IconButton(
                    onClick = onOpenIdentityVault,
                    modifier = Modifier.testTag("open_identity_vault_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ManageAccounts,
                        contentDescription = "Sovereign P2P Identity Vault",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
