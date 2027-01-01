package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppRepository
import com.example.data.ChannelEntity
import com.example.data.ChannelWithCount
import com.example.data.DEFAULT_TAGS
import com.example.data.EssentialShortcut
import com.example.data.InstalledApp
import com.example.data.ParsedYouTubeLink
import com.example.data.TubeBoxDatabase
import com.example.data.TubeBoxRepository
import com.example.data.UmpetinPreferences
import com.example.data.VideoItemDisplay
import com.example.data.VideoItemEntity
import com.example.data.YouTubeContentType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    HOME("Beranda"),
    CHANNELS("Channel"),
    SETTINGS("Pengaturan"),
}

sealed interface VaultOverlay {
    data object None : VaultOverlay
    data class PinSetup(val isChangingPin: Boolean = false) : VaultOverlay
    data object HiddenVault : VaultOverlay
    data object AppSelector : VaultOverlay
    data object LauncherPreview : VaultOverlay
}

data class PinDialogState(
    val visible: Boolean = false,
    val enteredPin: String = "",
    val errorText: String? = null,
    val failedAttempts: Int = 0,
    val shakeTrigger: Int = 0,
    val lockoutSecondsRemaining: Int = 0,
)

data class YukTubeUiState(
    // TubeBox core state
    val channels: List<ChannelWithCount> = emptyList(),
    val allPublicVideos: List<VideoItemDisplay> = emptyList(),
    val filteredVideos: List<VideoItemDisplay> = emptyList(),
    val vaultVideos: List<VideoItemDisplay> = emptyList(),
    val availableTags: List<String> = DEFAULT_TAGS,
    val selectedChannelId: Long? = null,
    val selectedTag: String? = null,
    val searchQuery: String = "",
    val hideWatched: Boolean = false,
    val totalCount: Int = 0,
    val unwatchedCount: Int = 0,
    val watchedCount: Int = 0,
    val exampleCount: Int = 0,
    val hasLinkedChannels: Boolean = false,
    val isSyncing: Boolean = false,
    val syncingChannelId: Long? = null,
    // Umpetin vault & launcher state
    val settingsLoaded: Boolean = false,
    val vaultOverlay: VaultOverlay = VaultOverlay.None,
    val hasPin: Boolean = false,
    val guideCompleted: Boolean = true,
    val showGuideReplay: Boolean = false,
    val installedApps: List<InstalledApp> = emptyList(),
    val hiddenPackages: Set<String> = emptySet(),
    val isAppsLoading: Boolean = false,
    val isDefaultLauncher: Boolean = false,
    val defaultLauncherBannerDismissed: Boolean = false,
    val showDoubleTapHint: Boolean = false,
    val homePressCounter: Int = 0,
    val pinDialog: PinDialogState = PinDialogState(),
)

private data class VideoFilterTuple(
    val channelId: Long?,
    val tag: String?,
    val query: String,
)

private data class VaultLocalState(
    val overlay: VaultOverlay = VaultOverlay.None,
    val installedApps: List<InstalledApp> = emptyList(),
    val isAppsLoading: Boolean = false,
    val isDefaultLauncher: Boolean = false,
    val showGuideReplay: Boolean = false,
    val homePressCounter: Int = 0,
    val pinDialog: PinDialogState = PinDialogState(),
)

class YukTubeViewModel(application: Application) : AndroidViewModel(application) {
    private val videoRepo: TubeBoxRepository
    private val vaultPrefs = UmpetinPreferences(application)
    private val appRepo = AppRepository(application)

    private val selectedChannelId = MutableStateFlow<Long?>(null)
    private val selectedTag = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val isSyncing = MutableStateFlow(false)
    private val syncingChannelId = MutableStateFlow<Long?>(null)

    private val vaultLocal = MutableStateFlow(VaultLocalState())
    private var lockoutJob: Job? = null
    private var pendingAfterPinSetup: (() -> Unit)? = null

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages = _toastMessages.asSharedFlow()

    private val _pendingSharedUrl = MutableStateFlow<String?>(null)
    val pendingSharedUrl: StateFlow<String?> = _pendingSharedUrl

    init {
        val db = TubeBoxDatabase.getInstance(application)
        videoRepo = TubeBoxRepository(db.dao(), application)
        viewModelScope.launch {
            videoRepo.seedExamplesIfFirstLaunch()
        }
        refreshAppsAndLauncherRole()
    }

    private val filtersFlow = combine(selectedChannelId, selectedTag, searchQuery) { ch, tag, q ->
        VideoFilterTuple(ch, tag, q)
    }

    private val syncFlow = combine(isSyncing, syncingChannelId) { s, chId -> s to chId }

    private val videoCoreFlow = combine(
        videoRepo.channelsFlow,
        videoRepo.videosFlow,
        videoRepo.hideWatched,
        filtersFlow,
        syncFlow,
    ) { channels, videos, hideWatched, filters, (syncing, syncChId) ->
        val channelNameMap = channels.associate { it.id to it.name }
        val publicVideos = videos.filter { !it.isHiddenInVault }
        val privateVideos = videos.filter { it.isHiddenInVault }

        val countsByChannel = publicVideos.groupBy { it.channelId }
        val channelWithCounts = channels.map { ch ->
            val list = countsByChannel[ch.id].orEmpty()
            ChannelWithCount(
                channel = ch,
                totalCount = list.size,
                unwatchedCount = list.count { !it.isWatched },
            )
        }

        val allPublicDisplay = publicVideos.map { v ->
            VideoItemDisplay(
                item = v,
                channelName = v.channelId?.let { channelNameMap[it] }.orEmpty(),
            )
        }

        val vaultDisplay = privateVideos.map { v ->
            VideoItemDisplay(
                item = v,
                channelName = v.channelId?.let { channelNameMap[it] }.orEmpty(),
            )
        }

        val q = filters.query.trim().lowercase()
        val filtered = allPublicDisplay.filter { display ->
            val matchesChannel = filters.channelId == null || display.item.channelId == filters.channelId
            val matchesTag = filters.tag == null || display.item.tag.equals(filters.tag, ignoreCase = true)
            val matchesWatched = !hideWatched || !display.item.isWatched
            val matchesQuery = q.isEmpty() ||
                display.item.title.lowercase().contains(q) ||
                display.item.note.lowercase().contains(q) ||
                display.channelName.lowercase().contains(q) ||
                display.item.tag.lowercase().contains(q)
            matchesChannel && matchesTag && matchesWatched && matchesQuery
        }

        val dynamicTags = (DEFAULT_TAGS + publicVideos.map { it.tag.trim() }.filter { it.isNotEmpty() }).distinct()

        YukTubeUiState(
            channels = channelWithCounts,
            allPublicVideos = allPublicDisplay,
            filteredVideos = filtered,
            vaultVideos = vaultDisplay,
            availableTags = dynamicTags,
            selectedChannelId = filters.channelId,
            selectedTag = filters.tag,
            searchQuery = filters.query,
            hideWatched = hideWatched,
            totalCount = publicVideos.size,
            unwatchedCount = publicVideos.count { !it.isWatched },
            watchedCount = publicVideos.count { it.isWatched },
            exampleCount = publicVideos.count { it.isExample },
            hasLinkedChannels = channels.any { !it.youtubeChannelId.isNullOrBlank() },
            isSyncing = syncing,
            syncingChannelId = syncChId,
        )
    }

    val uiState: StateFlow<YukTubeUiState> = combine(
        videoCoreFlow,
        vaultPrefs.settingsFlow,
        vaultLocal,
    ) { core, settings, local ->
        core.copy(
            settingsLoaded = true,
            vaultOverlay = local.overlay,
            hasPin = settings.hasPin,
            guideCompleted = settings.guideCompleted,
            showGuideReplay = local.showGuideReplay,
            hiddenPackages = settings.hiddenPackages,
            defaultLauncherBannerDismissed = settings.defaultLauncherBannerDismissed,
            showDoubleTapHint = settings.showDoubleTapHint,
            installedApps = local.installedApps,
            isAppsLoading = local.isAppsLoading,
            isDefaultLauncher = local.isDefaultLauncher,
            homePressCounter = local.homePressCounter,
            pinDialog = local.pinDialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = YukTubeUiState(),
    )

    // --- TubeBox Actions ---

    fun setPendingSharedUrl(url: String?) {
        _pendingSharedUrl.value = url
    }

    fun consumePendingSharedUrl(): String? {
        val current = _pendingSharedUrl.value
        _pendingSharedUrl.value = null
        return current
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectChannelFilter(channelId: Long?) {
        selectedChannelId.value = if (selectedChannelId.value == channelId) null else channelId
    }

    fun setChannelFilterExplicit(channelId: Long?) {
        selectedChannelId.value = channelId
    }

    fun selectTagFilter(tag: String?) {
        selectedTag.value = if (selectedTag.value == tag) null else tag
    }

    fun setHideWatched(hide: Boolean) {
        videoRepo.setHideWatched(hide)
    }

    fun resetFilters() {
        selectedChannelId.value = null
        selectedTag.value = null
        searchQuery.value = ""
    }

    fun addVideo(
        parsed: ParsedYouTubeLink,
        title: String,
        note: String,
        channelName: String,
        tag: String,
        isHiddenInVault: Boolean = false,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            if (isHiddenInVault && !vaultPrefs.settingsFlow.first().hasPin) {
                pendingAfterPinSetup = {
                    viewModelScope.launch {
                        videoRepo.addVideo(parsed, title, note, channelName, tag, isHiddenInVault = true)
                        emitToast("Disimpan ke Ruang Rahasia")
                        onComplete()
                    }
                }
                emitToast("Buat PIN dulu untuk menyimpan video ke Ruang Rahasia")
                vaultLocal.update { it.copy(overlay = VaultOverlay.PinSetup(isChangingPin = false)) }
                return@launch
            }
            videoRepo.addVideo(parsed, title, note, channelName, tag, isHiddenInVault)
            emitToast(
                if (isHiddenInVault) "Tersimpan di Ruang Rahasia"
                else "Tersimpan ke Beranda YukTube"
            )
            onComplete()
        }
    }

    fun importChannelFromUrl(
        parsed: ParsedYouTubeLink,
        customChannelName: String,
        tag: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            val outcome = videoRepo.importChannelFromUrl(parsed, customChannelName, tag)
            isSyncing.value = false
            if (outcome.errorMessage != null) {
                emitToast(outcome.errorMessage)
                onComplete(false)
            } else {
                val msg = if (outcome.addedCount > 0) {
                    "Channel ${outcome.channelName} ditambahkan · ${outcome.addedCount} video baru"
                } else {
                    "Channel ${outcome.channelName} terhubung · semua video sudah ada"
                }
                emitToast(msg)
                onComplete(true)
            }
        }
    }

    fun syncChannel(channel: ChannelEntity) {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            syncingChannelId.value = channel.id
            val outcome = videoRepo.syncExistingChannel(channel)
            isSyncing.value = false
            syncingChannelId.value = null
            if (outcome.errorMessage != null) {
                emitToast(outcome.errorMessage)
            } else if (outcome.addedCount > 0) {
                emitToast("${outcome.addedCount} video baru dari ${outcome.channelName}")
            } else {
                emitToast("${outcome.channelName} sudah terbaru")
            }
        }
    }

    fun syncAllChannels() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            val outcomes = videoRepo.syncAllLinkedChannels()
            isSyncing.value = false
            if (outcomes.isEmpty()) {
                emitToast("Belum ada channel YouTube terhubung")
                return@launch
            }
            val addedTotal = outcomes.sumOf { it.addedCount }
            val failedCount = outcomes.count { it.errorMessage != null }
            val msg = when {
                addedTotal > 0 && failedCount == 0 -> "$addedTotal video baru disinkronkan dari ${outcomes.size} channel"
                addedTotal > 0 -> "$addedTotal video baru · $failedCount channel gagal disinkronkan"
                failedCount == outcomes.size -> outcomes.firstNotNullOfOrNull { it.errorMessage } ?: "Gagal sinkronisasi"
                else -> "Semua channel sudah terbaru"
            }
            emitToast(msg)
        }
    }

    fun updateVideoDetails(
        item: VideoItemEntity,
        title: String,
        note: String,
        channelName: String,
        tag: String,
        isHiddenInVault: Boolean = item.isHiddenInVault,
    ) {
        viewModelScope.launch {
            if (isHiddenInVault && !item.isHiddenInVault && !vaultPrefs.settingsFlow.first().hasPin) {
                emitToast("Buat PIN di Pengaturan terlebih dahulu untuk menyembunyikan video")
                return@launch
            }
            videoRepo.updateVideoDetails(item, title, note, channelName, tag, isHiddenInVault)
            emitToast("Perubahan disimpan")
        }
    }

    fun toggleWatched(item: VideoItemEntity) {
        viewModelScope.launch {
            videoRepo.toggleWatched(item)
            emitToast(if (!item.isWatched) "Ditandai selesai" else "Ditandai belum ditonton")
        }
    }

    fun toggleVideoVaultStatus(item: VideoItemEntity) {
        viewModelScope.launch {
            val targetHidden = !item.isHiddenInVault
            if (targetHidden && !vaultPrefs.settingsFlow.first().hasPin) {
                emitToast("Atur PIN Ruang Rahasia dulu sebelum menyembunyikan video")
                vaultLocal.update { it.copy(overlay = VaultOverlay.PinSetup(isChangingPin = false)) }
                return@launch
            }
            videoRepo.setHiddenInVault(item, targetHidden)
            emitToast(
                if (targetHidden) "Video dipindahkan ke Ruang Rahasia"
                else "Video dikembalikan ke Beranda"
            )
        }
    }

    fun deleteVideo(item: VideoItemEntity) {
        viewModelScope.launch {
            videoRepo.deleteVideo(item)
            emitToast("Item dihapus")
        }
    }

    fun addChannel(name: String) {
        viewModelScope.launch {
            val clean = name.trim()
            if (clean.isEmpty()) return@launch
            videoRepo.addChannel(clean)
            emitToast("Channel \"$clean\" ditambahkan")
        }
    }

    fun renameChannel(channel: ChannelEntity, newName: String) {
        viewModelScope.launch {
            videoRepo.renameChannel(channel, newName)
            emitToast("Nama channel diperbarui")
        }
    }

    fun deleteChannel(channel: ChannelEntity, deleteItemsInside: Boolean) {
        viewModelScope.launch {
            if (selectedChannelId.value == channel.id) {
                selectedChannelId.value = null
            }
            videoRepo.deleteChannel(channel, deleteItemsInside)
            emitToast("Channel dihapus")
        }
    }

    fun loadSampleExamples() {
        viewModelScope.launch {
            videoRepo.loadSampleExamples()
            emitToast("Item contoh dimuat kembali")
        }
    }

    fun deleteAllExamples() {
        viewModelScope.launch {
            videoRepo.deleteAllExamples()
            emitToast("Semua item contoh dihapus")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            selectedChannelId.value = null
            selectedTag.value = null
            searchQuery.value = ""
            videoRepo.clearAllData()
            emitToast("Semua data lokal dibersihkan")
        }
    }

    suspend fun exportJson(): String = videoRepo.exportJson()

    fun importJson(rawJson: String, replaceExisting: Boolean, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val (count, error) = videoRepo.importJson(rawJson, replaceExisting)
            if (error != null) {
                onResult(false, error)
            } else {
                val msg = "$count item berhasil dipulihkan"
                emitToast(msg)
                onResult(true, msg)
            }
        }
    }

    // --- Umpetin Vault & Launcher Actions ---

    fun refreshAppsAndLauncherRole() {
        viewModelScope.launch {
            val cached = appRepo.getCachedApps()
            vaultLocal.update {
                it.copy(
                    installedApps = if (it.installedApps.isEmpty() && cached.isNotEmpty()) cached else it.installedApps,
                    isAppsLoading = cached.isEmpty() && it.installedApps.isEmpty(),
                    isDefaultLauncher = appRepo.isDefaultLauncher(),
                )
            }
            val apps = appRepo.loadInstalledApps(
                forceRefresh = false,
                onPartialList = { partial ->
                    vaultLocal.update {
                        it.copy(
                            installedApps = partial,
                            isAppsLoading = false,
                        )
                    }
                },
            )
            vaultLocal.update {
                it.copy(
                    installedApps = apps,
                    isAppsLoading = false,
                    isDefaultLauncher = appRepo.isDefaultLauncher(),
                )
            }
        }
    }

    fun requestOpenVault() {
        viewModelScope.launch {
            val hasPin = vaultPrefs.settingsFlow.first().hasPin
            if (!hasPin) {
                emitToast("Buat PIN 4 digit untuk mengaktifkan Ruang Rahasia")
                vaultLocal.update { it.copy(overlay = VaultOverlay.PinSetup(isChangingPin = false)) }
            } else {
                openPinVerifyDialog()
            }
        }
    }

    fun openPinSetup(isChangingPin: Boolean = false) {
        vaultLocal.update { it.copy(overlay = VaultOverlay.PinSetup(isChangingPin = isChangingPin)) }
    }

    fun savePin(pin: String, isChangingPin: Boolean) {
        viewModelScope.launch {
            vaultPrefs.savePin(pin)
            val pending = pendingAfterPinSetup
            pendingAfterPinSetup = null
            if (pending != null) {
                vaultLocal.update { it.copy(overlay = VaultOverlay.None) }
                pending.invoke()
            } else {
                emitToast(if (isChangingPin) "PIN Ruang Rahasia diperbarui" else "PIN berhasil dibuat")
                vaultLocal.update { it.copy(overlay = VaultOverlay.HiddenVault) }
            }
        }
    }

    fun openPinVerifyDialog() {
        vaultLocal.update { state ->
            state.copy(
                pinDialog = state.pinDialog.copy(
                    visible = true,
                    enteredPin = "",
                    errorText = if (state.pinDialog.lockoutSecondsRemaining > 0) state.pinDialog.errorText else null,
                )
            )
        }
    }

    fun dismissPinDialog() {
        vaultLocal.update { state ->
            state.copy(
                pinDialog = state.pinDialog.copy(
                    visible = false,
                    enteredPin = "",
                    errorText = null,
                )
            )
        }
    }

    fun onVerifyPinDigit(digit: String) {
        val current = vaultLocal.value.pinDialog
        if (current.lockoutSecondsRemaining > 0 || current.enteredPin.length >= 4) return
        val next = current.enteredPin + digit
        vaultLocal.update { state ->
            state.copy(
                pinDialog = state.pinDialog.copy(
                    enteredPin = next,
                    errorText = null,
                )
            )
        }
        if (next.length == 4) {
            verifyCandidatePin(next)
        }
    }

    fun onVerifyPinBackspace() {
        val current = vaultLocal.value.pinDialog
        if (current.lockoutSecondsRemaining > 0 || current.enteredPin.isEmpty()) return
        vaultLocal.update { state ->
            state.copy(
                pinDialog = state.pinDialog.copy(
                    enteredPin = current.enteredPin.dropLast(1),
                    errorText = null,
                )
            )
        }
    }

    private fun verifyCandidatePin(candidate: String) {
        viewModelScope.launch {
            val isValid = vaultPrefs.verifyPin(candidate)
            if (isValid) {
                lockoutJob?.cancel()
                vaultLocal.update {
                    it.copy(
                        overlay = VaultOverlay.HiddenVault,
                        pinDialog = PinDialogState(),
                    )
                }
                refreshAppsAndLauncherRole()
            } else {
                val attempts = vaultLocal.value.pinDialog.failedAttempts + 1
                val shouldLock = attempts >= 5
                val lockSecs = if (shouldLock) 30 else 0
                vaultLocal.update { state ->
                    state.copy(
                        pinDialog = state.pinDialog.copy(
                            enteredPin = "",
                            failedAttempts = attempts,
                            shakeTrigger = state.pinDialog.shakeTrigger + 1,
                            lockoutSecondsRemaining = lockSecs,
                            errorText = if (shouldLock) {
                                "Terlalu banyak percobaan. Tunggu $lockSecs detik."
                            } else {
                                "PIN salah ($attempts/5). Silakan coba lagi."
                            },
                        )
                    )
                }
                if (shouldLock) {
                    startLockoutCountdown(lockSecs)
                }
            }
        }
    }

    private fun startLockoutCountdown(initialSeconds: Int) {
        lockoutJob?.cancel()
        lockoutJob = viewModelScope.launch {
            var remaining = initialSeconds
            while (remaining > 0) {
                delay(1000)
                remaining -= 1
                vaultLocal.update { state ->
                    state.copy(
                        pinDialog = state.pinDialog.copy(
                            lockoutSecondsRemaining = remaining,
                            errorText = if (remaining > 0) "Terlalu banyak percobaan. Tunggu $remaining detik." else null,
                            failedAttempts = if (remaining == 0) 0 else state.pinDialog.failedAttempts,
                        )
                    )
                }
            }
        }
    }

    fun openAppSelector() {
        refreshAppsAndLauncherRole()
        vaultLocal.update { it.copy(overlay = VaultOverlay.AppSelector) }
    }

    fun saveHiddenPackages(packages: Set<String>) {
        viewModelScope.launch {
            vaultPrefs.saveHiddenPackages(packages, markOnboardingComplete = true)
            emitToast("${packages.size} aplikasi disimpan di Ruang Rahasia")
            vaultLocal.update { it.copy(overlay = VaultOverlay.HiddenVault) }
        }
    }

    fun openLauncherPreview() {
        refreshAppsAndLauncherRole()
        vaultLocal.update { it.copy(overlay = VaultOverlay.LauncherPreview) }
    }

    fun closeVaultOverlay() {
        pendingAfterPinSetup = null
        vaultLocal.update { it.copy(overlay = VaultOverlay.None) }
    }

    fun backFromVaultSubscreen() {
        vaultLocal.update { state ->
            val target = when (state.overlay) {
                VaultOverlay.AppSelector -> VaultOverlay.HiddenVault
                is VaultOverlay.PinSetup -> if (state.overlay.isChangingPin) VaultOverlay.HiddenVault else VaultOverlay.None
                else -> VaultOverlay.None
            }
            state.copy(overlay = target)
        }
    }

    fun onHomePressed() {
        dismissPinDialog()
        closeVaultOverlay()
        vaultLocal.update { it.copy(homePressCounter = it.homePressCounter + 1) }
    }

    fun launchApp(packageName: String) {
        if (!appRepo.launchApp(packageName)) {
            emitToast("Aplikasi tidak ditemukan di perangkat ini.")
        }
    }

    fun openAppInfo(packageName: String) {
        if (!appRepo.openAppInfo(packageName)) {
            emitToast("Tidak dapat membuka Info Aplikasi.")
        }
    }

    fun uninstallApp(packageName: String) {
        if (!appRepo.uninstallApp(packageName)) {
            emitToast("Tidak dapat membuka dialog uninstall.")
        }
    }

    fun hideSingleApp(packageName: String) {
        viewModelScope.launch {
            val current = vaultPrefs.settingsFlow.first()
            if (!current.hasPin) {
                pendingAfterPinSetup = {
                    viewModelScope.launch {
                        val updated = vaultPrefs.settingsFlow.first().hiddenPackages + packageName
                        vaultPrefs.saveHiddenPackages(updated, markOnboardingComplete = true)
                        emitToast("Aplikasi disembunyikan ke Ruang Rahasia")
                    }
                }
                emitToast("Buat PIN dulu untuk menyembunyikan aplikasi")
                vaultLocal.update { it.copy(overlay = VaultOverlay.PinSetup(isChangingPin = false)) }
                return@launch
            }
            vaultPrefs.saveHiddenPackages(current.hiddenPackages + packageName, markOnboardingComplete = true)
            emitToast("Aplikasi disembunyikan ke Ruang Rahasia")
        }
    }

    fun launchEssentialShortcut(shortcut: EssentialShortcut) {
        if (!appRepo.launchEssentialShortcut(shortcut)) {
            emitToast("Tidak dapat membuka pintasan ini.")
        }
    }

    fun openYukTubeMain() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, com.example.MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { ctx.startActivity(intent) }
    }

    fun openDefaultLauncherSettings() {
        if (!appRepo.openDefaultLauncherSettings()) {
            emitToast("Buka Pengaturan perangkat > Aplikasi Default > Layar Utama")
        }
    }

    fun dismissDefaultLauncherBanner() {
        viewModelScope.launch {
            vaultPrefs.setBannerDismissed(true)
        }
    }

    fun setShowDoubleTapHint(show: Boolean) {
        viewModelScope.launch {
            vaultPrefs.setShowDoubleTapHint(show)
        }
    }

    fun completeInitialGuide() {
        viewModelScope.launch {
            vaultPrefs.setGuideCompleted(true)
            vaultLocal.update { it.copy(showGuideReplay = false) }
        }
    }

    fun openGuideReplay() {
        vaultLocal.update { it.copy(showGuideReplay = true) }
    }

    private fun emitToast(message: String) {
        _toastMessages.tryEmit(message)
    }
}
