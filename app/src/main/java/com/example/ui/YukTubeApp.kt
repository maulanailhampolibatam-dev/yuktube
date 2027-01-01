package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.VideoItemDisplay
import com.example.ui.components.PinVerifyDialog
import com.example.ui.components.SpotlightBoundsRegistry
import com.example.ui.components.SpotlightTourOverlay
import com.example.ui.components.TourStep
import com.example.ui.components.tourTarget
import com.example.ui.modals.AddLinkModal
import com.example.ui.modals.PlayerModal
import com.example.ui.screens.AppSelectorScreen
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.HiddenVaultScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LauncherHomeScreen
import com.example.ui.screens.PinSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.YukTubeTheme

@Composable
fun YukTubeApp(
    viewModel: YukTubeViewModel,
    isHomeLauncher: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSharedUrl by viewModel.pendingSharedUrl.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var showAddModal by remember { mutableStateOf(false) }
    var addModalInitialUrl by remember { mutableStateOf("") }
    var activePlayerVideoId by remember { mutableStateOf<Long?>(null) }

    val tourRegistry = remember { SpotlightBoundsRegistry() }
    val tourSteps = TourStep.entries
    var tourStepIndex by remember { mutableIntStateOf(0) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(pendingSharedUrl) {
        val shared = pendingSharedUrl
        if (!shared.isNullOrBlank()) {
            addModalInitialUrl = viewModel.consumePendingSharedUrl().orEmpty()
            showAddModal = true
        }
    }

    val activePlayerDisplay: VideoItemDisplay? = remember(activePlayerVideoId, state.allPublicVideos, state.vaultVideos) {
        val id = activePlayerVideoId ?: return@remember null
        state.allPublicVideos.firstOrNull { it.item.id == id }
            ?: state.vaultVideos.firstOrNull { it.item.id == id }
    }

    val hiddenApps = remember(state.installedApps, state.hiddenPackages) {
        state.installedApps.filter { it.packageName in state.hiddenPackages }
    }
    val visibleApps = remember(state.installedApps, state.hiddenPackages) {
        state.installedApps.filter { it.packageName !in state.hiddenPackages }
    }

    // If launched as Android's Default Home Launcher (HomeActivity), render LauncherHomeScreen as root
    if (isHomeLauncher && state.vaultOverlay == VaultOverlay.None) {
        LauncherHomeScreen(
            visibleApps = visibleApps,
            isDefaultLauncher = state.isDefaultLauncher,
            bannerDismissed = state.defaultLauncherBannerDismissed,
            showDoubleTapHint = state.showDoubleTapHint,
            isPreviewMode = false,
            isAppsLoading = state.isAppsLoading,
            homePressCounter = state.homePressCounter,
            onLaunchApp = viewModel::launchApp,
            onOpenAppInfo = viewModel::openAppInfo,
            onUninstallApp = viewModel::uninstallApp,
            onHideApp = viewModel::hideSingleApp,
            onLaunchShortcut = viewModel::launchEssentialShortcut,
            onOpenYukTube = viewModel::openYukTubeMain,
            onDoubleTapVault = viewModel::requestOpenVault,
            onOpenDefaultLauncherSettings = viewModel::openDefaultLauncherSettings,
            onDismissBanner = viewModel::dismissDefaultLauncherBanner,
        )
        PinVerifyDialog(
            state = state.pinDialog,
            onDigit = viewModel::onVerifyPinDigit,
            onBackspace = viewModel::onVerifyPinBackspace,
            onDismiss = viewModel::dismissPinDialog,
        )
        return
    }

    // Determine if the live spotlight product tour should float above the real UI
    val showSpotlightTour = !isHomeLauncher &&
        state.vaultOverlay == VaultOverlay.None &&
        !showAddModal &&
        activePlayerDisplay == null &&
        !state.pinDialog.visible &&
        ((state.settingsLoaded && !state.guideCompleted) || state.showGuideReplay)

    val activeTourStep = tourSteps[tourStepIndex.coerceIn(0, tourSteps.lastIndex)]

    LaunchedEffect(state.showGuideReplay, state.settingsLoaded, state.guideCompleted) {
        if ((state.settingsLoaded && !state.guideCompleted) || state.showGuideReplay) {
            tourStepIndex = 0
            currentTab = tourSteps.first().requiredTab
        }
    }

    LaunchedEffect(showSpotlightTour, activeTourStep) {
        if (showSpotlightTour && currentTab != activeTourStep.requiredTab) {
            currentTab = activeTourStep.requiredTab
        }
    }

    fun finishTour(returnHome: Boolean = true) {
        viewModel.completeInitialGuide()
        if (returnHome) {
            currentTab = AppTab.HOME
        }
    }

    fun advanceTourStep() {
        if (tourStepIndex < tourSteps.lastIndex) {
            val nextIdx = tourStepIndex + 1
            tourStepIndex = nextIdx
            currentTab = tourSteps[nextIdx].requiredTab
        } else {
            finishTour(returnHome = true)
        }
    }

    YukTubeTheme(darkVaultMode = false) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (val overlay = state.vaultOverlay) {
                VaultOverlay.None -> {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = WindowInsets.safeDrawing,
                        containerColor = MaterialTheme.colorScheme.background,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        floatingActionButton = {
                            if (currentTab == AppTab.HOME) {
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        addModalInitialUrl = ""
                                        showAddModal = true
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    text = { Text(stringResource(R.string.action_paste_link)) },
                                    modifier = Modifier
                                        .tourTarget(tourRegistry, TourStep.ADD_LINK_FAB)
                                        .testTag("fab_add_link"),
                                )
                            }
                        },
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val icon = when (tab) {
                                        AppTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                                        AppTab.CHANNELS -> if (selected) Icons.Rounded.Subscriptions else Icons.Outlined.Subscriptions
                                        AppTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
                                    }
                                    val tourStepForTab = when (tab) {
                                        AppTab.CHANNELS -> TourStep.TAB_CHANNELS
                                        AppTab.SETTINGS -> TourStep.TAB_SETTINGS
                                        AppTab.HOME -> null
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = { Icon(icon, contentDescription = tab.label) },
                                        label = { Text(tab.label, maxLines = 1) },
                                        modifier = Modifier
                                            .then(
                                                if (tourStepForTab != null) {
                                                    Modifier.tourTarget(tourRegistry, tourStepForTab)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .testTag("nav_${tab.name.lowercase()}"),
                                    )
                                }
                            }
                        },
                    ) { innerPadding ->
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "tab_transition",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) { tab ->
                            when (tab) {
                                AppTab.HOME -> HomeScreen(
                                    state = state,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onSelectTag = viewModel::selectTagFilter,
                                    onClearChannelFilter = { viewModel.setChannelFilterExplicit(null) },
                                    onToggleHideWatched = viewModel::setHideWatched,
                                    onResetFilters = viewModel::resetFilters,
                                    onOpenVideo = { activePlayerVideoId = it.item.id },
                                    onToggleWatched = { viewModel.toggleWatched(it.item) },
                                    onOpenAddLink = {
                                        addModalInitialUrl = ""
                                        showAddModal = true
                                    },
                                    onOpenVault = viewModel::requestOpenVault,
                                    tourRegistry = tourRegistry,
                                )
                                AppTab.CHANNELS -> ChannelsScreen(
                                    state = state,
                                    onSelectChannel = { channelId ->
                                        viewModel.setChannelFilterExplicit(channelId)
                                        currentTab = AppTab.HOME
                                    },
                                    onAddManualChannel = viewModel::addChannel,
                                    onImportChannelUrl = { parsed, name, tag ->
                                        viewModel.importChannelFromUrl(parsed, name, tag)
                                    },
                                    onSyncChannel = viewModel::syncChannel,
                                    onSyncAll = viewModel::syncAllChannels,
                                    onDeleteChannel = viewModel::deleteChannel,
                                )
                                AppTab.SETTINGS -> SettingsScreen(
                                    state = state,
                                    onOpenVault = viewModel::requestOpenVault,
                                    onOpenPinSetup = { changing -> viewModel.openPinSetup(changing) },
                                    onOpenLauncherPreview = viewModel::openLauncherPreview,
                                    onOpenDefaultLauncherSettings = viewModel::openDefaultLauncherSettings,
                                    onOpenGuide = viewModel::openGuideReplay,
                                    onToggleShowDoubleTapHint = viewModel::setShowDoubleTapHint,
                                    onToggleHideWatched = viewModel::setHideWatched,
                                    onLoadExamples = viewModel::loadSampleExamples,
                                    onDeleteExamples = viewModel::deleteAllExamples,
                                    onClearAllData = viewModel::clearAllData,
                                    onExportJson = viewModel::exportJson,
                                    onImportJson = viewModel::importJson,
                                    tourRegistry = tourRegistry,
                                )
                            }
                        }
                    }
                }

                is VaultOverlay.PinSetup -> PinSetupScreen(
                    isChangingPin = overlay.isChangingPin,
                    onPinConfirmed = { pin -> viewModel.savePin(pin, overlay.isChangingPin) },
                    onBack = viewModel::backFromVaultSubscreen,
                )

                VaultOverlay.HiddenVault -> HiddenVaultScreen(
                    hiddenApps = hiddenApps,
                    vaultVideos = state.vaultVideos,
                    onLaunchApp = viewModel::launchApp,
                    onManageApps = viewModel::openAppSelector,
                    onOpenVideo = { activePlayerVideoId = it.item.id },
                    onToggleVideoWatched = { viewModel.toggleWatched(it.item) },
                    onChangePin = { viewModel.openPinSetup(isChangingPin = true) },
                    onOpenLauncher = viewModel::openLauncherPreview,
                    onLockAndExit = viewModel::closeVaultOverlay,
                )

                VaultOverlay.AppSelector -> AppSelectorScreen(
                    installedApps = state.installedApps,
                    initialHiddenPackages = state.hiddenPackages,
                    isLoading = state.isAppsLoading,
                    onSave = viewModel::saveHiddenPackages,
                    onBack = viewModel::backFromVaultSubscreen,
                )

                VaultOverlay.LauncherPreview -> LauncherHomeScreen(
                    visibleApps = visibleApps,
                    isDefaultLauncher = state.isDefaultLauncher,
                    bannerDismissed = state.defaultLauncherBannerDismissed,
                    showDoubleTapHint = state.showDoubleTapHint,
                    isPreviewMode = true,
                    isAppsLoading = state.isAppsLoading,
                    homePressCounter = state.homePressCounter,
                    onLaunchApp = viewModel::launchApp,
                    onOpenAppInfo = viewModel::openAppInfo,
                    onUninstallApp = viewModel::uninstallApp,
                    onHideApp = viewModel::hideSingleApp,
                    onLaunchShortcut = viewModel::launchEssentialShortcut,
                    onOpenYukTube = viewModel::closeVaultOverlay,
                    onDoubleTapVault = viewModel::requestOpenVault,
                    onOpenDefaultLauncherSettings = viewModel::openDefaultLauncherSettings,
                    onDismissBanner = viewModel::dismissDefaultLauncherBanner,
                    onExitPreview = viewModel::closeVaultOverlay,
                )
            }

            if (showAddModal) {
                AddLinkModal(
                    initialUrl = addModalInitialUrl,
                    channels = state.channels,
                    availableTags = state.availableTags,
                    isSyncing = state.isSyncing,
                    onSaveVideo = { parsed, title, note, chName, tag, isHidden ->
                        viewModel.addVideo(
                            parsed = parsed,
                            title = title,
                            note = note,
                            channelName = chName,
                            tag = tag,
                            isHiddenInVault = isHidden,
                            onComplete = { showAddModal = false },
                        )
                    },
                    onImportChannel = { parsed, customName, tag ->
                        viewModel.importChannelFromUrl(parsed, customName, tag) { success ->
                            if (success) showAddModal = false
                        }
                    },
                    onDismiss = { showAddModal = false },
                )
            }

            activePlayerDisplay?.let { display ->
                PlayerModal(
                    display = display,
                    onToggleWatched = { viewModel.toggleWatched(display.item) },
                    onDismiss = { activePlayerVideoId = null },
                )
            }

            PinVerifyDialog(
                state = state.pinDialog,
                onDigit = viewModel::onVerifyPinDigit,
                onBackspace = viewModel::onVerifyPinBackspace,
                onDismiss = viewModel::dismissPinDialog,
            )

            SpotlightTourOverlay(
                visible = showSpotlightTour,
                activeStep = activeTourStep,
                registry = tourRegistry,
                onSpotlightTap = { step ->
                    when (step) {
                        TourStep.SETTINGS_VAULT_CARD -> finishTour(returnHome = false)
                        else -> advanceTourStep()
                    }
                },
                onNext = { advanceTourStep() },
                onSkip = { finishTour(returnHome = false) },
            )
        }
    }
}
