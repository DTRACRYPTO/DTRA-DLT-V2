package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.DltViewModel
import com.example.ui.components.MerkleProofDialog
import com.example.ui.components.ProtectedImageNftDialog
import com.example.ui.screens.AuditScreen
import com.example.ui.screens.ContractsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.MarketEscrowScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.theme.DtraQuantumTheme
import kotlinx.serialization.Serializable

@Serializable
object UploadRoute

@Serializable
object MarketRoute

@Serializable
object LedgerRoute

@Serializable
object ContractsRoute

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
                DtraQuantumApp()
            }
        }
    }
}

@Composable
fun DtraQuantumApp(viewModel: DltViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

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
                route = ContractsRoute,
                labelRes = R.string.nav_contracts,
                selectedIcon = Icons.Filled.Security,
                unselectedIcon = Icons.Outlined.Security,
                testTag = "nav_contracts"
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
                        CircularProgressIndicator()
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
                                onLoadSampleCsv = viewModel::loadSampleCsv,
                                onSubmitPreview = viewModel::submitPreviewToMempool,
                                onSealConsensusRound = viewModel::sealPendingRound
                            )
                        }
                        composable<MarketRoute> {
                            MarketEscrowScreen(
                                uiState = uiState,
                                onCaptureItemPhoto = viewModel::sealCapturedItemPhoto,
                                onCreateListing = viewModel::createMarketplaceListing,
                                onBuyWithEscrow = viewModel::buyWithBitcoinStyleEscrow,
                                onMarkDelivered = viewModel::markEscrowDelivered,
                                onApproveAndReleaseWithPgp = viewModel::approveAndReleaseEscrowWithPgp,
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
                                onTransferSafeth = viewModel::submitSafethTransfer,
                                onMintNft = viewModel::issueDappProvenanceCertificate,
                                onTransferNft = viewModel::transferDatasetNft,
                                onInspectNft = viewModel::inspectProtectedNft,
                                onBuildExportJson = viewModel::buildExportSnapshotJson
                            )
                        }
                        composable<ContractsRoute> {
                            ContractsScreen(
                                uiState = uiState,
                                onExecuteCall = viewModel::executeSmartContractCall,
                                onIssueDappCertificate = viewModel::issueDappProvenanceCertificate,
                                onResetBaseline = viewModel::resetContractBaseline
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
                                onRunKemHandshake = viewModel::runKemHandshakeTest
                            )
                        }
                    }
                }
            }
        }
    }
}
