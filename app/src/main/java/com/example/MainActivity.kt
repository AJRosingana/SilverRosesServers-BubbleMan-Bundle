package com.example

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bubble.BubbleLaunchResult
import com.example.bubble.BubbleNotificationHelper
import com.example.ui.screens.ArbiterOverviewScreen
import com.example.ui.screens.ComputeEngineScreen
import com.example.ui.screens.PolicyAuditScreen
import com.example.ui.screens.SplitScreenWorkbenchScreen
import com.example.ui.theme.BubbleScopeTheme
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModel.onPrimaryAttached(
            taskId = taskId,
            isInMultiWindow = isInMultiWindowMode,
        )
        refreshSystemCapabilities()

        setContent {
            BubbleScopeTheme {
                BubbleScopeRoot(
                    viewModel = viewModel,
                    onRefreshCapabilities = { refreshSystemCapabilities() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onPrimaryAttached(
            taskId = taskId,
            isInMultiWindow = isInMultiWindowMode,
        )
        refreshSystemCapabilities()
    }

    override fun onPause() {
        super.onPause()
        viewModel.onPrimaryPaused()
    }

    override fun onMultiWindowModeChanged(
        isInMultiWindowMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        viewModel.onMultiWindowChanged(
            isInMultiWindow = isInMultiWindowMode,
            widthDp = newConfig.screenWidthDp,
            heightDp = newConfig.screenHeightDp,
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        viewModel.onMultiWindowChanged(
            isInMultiWindow = isInMultiWindowMode,
            widthDp = newConfig.screenWidthDp,
            heightDp = newConfig.screenHeightDp,
        )
    }

    private fun refreshSystemCapabilities() {
        viewModel.refreshSystemStatus(
            bubblesEnabled = BubbleNotificationHelper.areSystemBubblesEnabled(this),
            notificationsGranted = BubbleNotificationHelper.isNotificationsGranted(this),
        )
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val Destinations = listOf(
    NavDestination(
        tab = AppTab.ARBITER,
        labelRes = R.string.nav_arbiter,
        selectedIcon = Icons.Filled.Shield,
        unselectedIcon = Icons.Outlined.Shield,
        testTag = "nav_tab_arbiter",
    ),
    NavDestination(
        tab = AppTab.SPLIT_SCREEN,
        labelRes = R.string.nav_split,
        selectedIcon = Icons.Filled.Splitscreen,
        unselectedIcon = Icons.Outlined.Splitscreen,
        testTag = "nav_tab_split",
    ),
    NavDestination(
        tab = AppTab.COMPUTE,
        labelRes = R.string.nav_compute,
        selectedIcon = Icons.Filled.Memory,
        unselectedIcon = Icons.Outlined.Memory,
        testTag = "nav_tab_compute",
    ),
    NavDestination(
        tab = AppTab.POLICY,
        labelRes = R.string.nav_policy,
        selectedIcon = Icons.Filled.Policy,
        unselectedIcon = Icons.Outlined.Policy,
        testTag = "nav_tab_policy",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BubbleScopeRoot(
    viewModel: MainViewModel,
    onRefreshCapabilities: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Ensure hardware/gesture Back returns from secondary tabs to Arbiter home
    BackHandler(enabled = state.selectedTab != AppTab.ARBITER) {
        viewModel.selectTab(AppTab.ARBITER)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onRefreshCapabilities()
        if (granted) {
            when (val result = BubbleNotificationHelper.launchSystemBubble(context)) {
                is BubbleLaunchResult.Posted -> viewModel.onSystemBubblePosted(result.bubblesEnabledInSystem)
                BubbleLaunchResult.PermissionRequired ->
                    viewModel.showBanner("Notification permission is required to post Android Bubbles.")
                is BubbleLaunchResult.Failed -> viewModel.showBanner(result.reason)
            }
        } else {
            viewModel.showBanner("Notification permission denied. You can still test the isolated Bubble Sandbox window.")
        }
    }

    fun triggerSystemBubble() {
        if (!BubbleNotificationHelper.isNotificationsGranted(context) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        when (val result = BubbleNotificationHelper.launchSystemBubble(context)) {
            is BubbleLaunchResult.Posted -> {
                onRefreshCapabilities()
                viewModel.onSystemBubblePosted(result.bubblesEnabledInSystem)
            }
            BubbleLaunchResult.PermissionRequired -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            is BubbleLaunchResult.Failed -> viewModel.showBanner(result.reason)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = if (state.policy.strictNonSupersedingGuard) {
                                    "Guard Armed • ${state.totalOpsPerSecond} ops/s"
                                } else {
                                    "Guard Off • ${state.totalOpsPerSecond} ops/s"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.policy.strictNonSupersedingGuard) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Destinations.forEach { dest ->
                            val selected = state.selectedTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Destinations.forEach { dest ->
                            val selected = state.selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 960.dp),
                    ) {
                        AnimatedVisibility(
                            visible = state.bannerMessage != null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            state.bannerMessage?.let { message ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { viewModel.dismissBanner() },
                                            modifier = Modifier.testTag("dismiss_banner_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Dismiss notification banner",
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ActiveTabContent(
                            state = state,
                            onLaunchSystemBubble = ::triggerSystemBubble,
                            onOpenIsolatedBubble = {
                                BubbleNotificationHelper.openIsolatedBubbleWindow(
                                    context = context,
                                    launchAdjacent = false,
                                )
                            },
                            onLaunchAdjacentSplit = {
                                BubbleNotificationHelper.openIsolatedBubbleWindow(
                                    context = context,
                                    launchAdjacent = true,
                                )
                            },
                            onOpenBubbleSettings = {
                                BubbleNotificationHelper.openSystemBubbleSettings(context)
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            viewModel = viewModel,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveTabContent(
    state: MainUiState,
    onLaunchSystemBubble: () -> Unit,
    onOpenIsolatedBubble: () -> Unit,
    onLaunchAdjacentSplit: () -> Unit,
    onOpenBubbleSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    when (state.selectedTab) {
        AppTab.ARBITER -> ArbiterOverviewScreen(
            state = state,
            onLaunchSystemBubble = onLaunchSystemBubble,
            onOpenIsolatedBubble = onOpenIsolatedBubble,
            onSimulateLowerPermissiveClose = viewModel::simulateLowerPermissiveBubbleClose,
            onOpenBubbleSettings = onOpenBubbleSettings,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onViewFullTrace = { viewModel.selectTab(AppTab.POLICY) },
            modifier = modifier,
        )
        AppTab.SPLIT_SCREEN -> SplitScreenWorkbenchScreen(
            state = state,
            onLaunchAdjacentSplitPane = onLaunchAdjacentSplit,
            onAddPrimaryNote = viewModel::addPrimaryNote,
            onSpawnComputeJob = viewModel::spawnComputeJob,
            modifier = modifier,
        )
        AppTab.COMPUTE -> ComputeEngineScreen(
            state = state,
            onSpawnJob = viewModel::spawnComputeJob,
            onToggleJob = viewModel::toggleComputeJob,
            onRemoveJob = viewModel::removeComputeJob,
            onPauseAll = viewModel::pauseAllCompute,
            onResumeAll = viewModel::resumeAllCompute,
            modifier = modifier,
        )
        AppTab.POLICY -> PolicyAuditScreen(
            state = state,
            onUpdatePolicy = viewModel::updatePolicy,
            onClearTrace = viewModel::clearAuditLog,
            modifier = modifier,
        )
    }
}
