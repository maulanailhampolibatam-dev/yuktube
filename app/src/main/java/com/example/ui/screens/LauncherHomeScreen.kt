package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import com.example.data.EssentialShortcut
import com.example.data.InstalledApp
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.YukCrimson
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Native-style transparent Android Launcher modeled after the user's screenshots:
 * - Home Screen: transparent over real device wallpaper, clean frosted search pill,
 *   thin light clock & date, 4-column squircle app pages, page dots, and clean 4-icon dock.
 * - App Drawer: crisp frosted light-white surface, rounded search pill, 4-column A-Z app grid.
 * - Long-press on any app icon (Home or Drawer): Buka, Info Aplikasi, Sembunyikan, Uninstall.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherHomeScreen(
    visibleApps: List<InstalledApp>,
    isDefaultLauncher: Boolean,
    bannerDismissed: Boolean,
    showDoubleTapHint: Boolean,
    isPreviewMode: Boolean,
    onLaunchApp: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onUninstallApp: (String) -> Unit,
    onHideApp: (String) -> Unit,
    onLaunchShortcut: (EssentialShortcut) -> Unit,
    onOpenYukTube: () -> Unit,
    onDoubleTapVault: () -> Unit,
    onOpenDefaultLauncherSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    isAppsLoading: Boolean = false,
    homePressCounter: Int = 0,
    onExitPreview: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var drawerOpen by remember { mutableStateOf(false) }
    var drawerSearch by remember { mutableStateOf("") }
    var selectedMenuApp by remember { mutableStateOf<InstalledApp?>(null) }

    val homePages = remember(visibleApps) {
        val pages = visibleApps.chunked(8)
        if (pages.isEmpty()) listOf(emptyList()) else pages
    }
    val pagerState = rememberPagerState(pageCount = { homePages.size.coerceAtMost(6) })

    // Close App Drawer / menus and return to Home page 0 whenever Android Home (circle) button is pressed
    LaunchedEffect(homePressCounter) {
        if (homePressCounter > 0) {
            selectedMenuApp = null
            drawerSearch = ""
            drawerOpen = false
            if (pagerState.currentPage != 0) {
                pagerState.animateScrollToPage(0)
            }
        }
    }

    // Switch status/navigation bar icons to dark when the light App Drawer is open so clock & battery stay readable
    DisposableEffect(drawerOpen, view) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars ?: false
        val prevLightNav = controller?.isAppearanceLightNavigationBars ?: false
        controller?.isAppearanceLightStatusBars = drawerOpen
        controller?.isAppearanceLightNavigationBars = drawerOpen
        onDispose {
            controller?.isAppearanceLightStatusBars = prevLightStatus
            controller?.isAppearanceLightNavigationBars = prevLightNav
        }
    }

    BackHandler(enabled = drawerOpen || isPreviewMode) {
        if (drawerOpen) {
            drawerOpen = false
            drawerSearch = ""
        } else if (isPreviewMode) {
            onExitPreview()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = System.currentTimeMillis()
            delay(15_000)
        }
    }

    val timeText = remember(currentTime) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(currentTime))
    }
    val dateText = remember(currentTime) {
        SimpleDateFormat("EEEE, d MMM", Locale.forLanguageTag("id-ID")).format(Date(currentTime))
    }

    val filteredDrawerApps = remember(visibleApps, drawerSearch) {
        val q = drawerSearch.trim().lowercase()
        if (q.isEmpty()) visibleApps
        else visibleApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.42f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isPreviewMode) {
                    Modifier.background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF8AA4C8),
                                Color(0xFF475C8F),
                                Color(0xFF9AC5CE),
                            )
                        )
                    )
                } else {
                    Modifier.background(Color.Transparent)
                }
            ),
    ) {
        // HOME SCREEN (transparent over real system wallpaper)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .combinedClickable(
                    onClick = {},
                    onDoubleClick = onDoubleTapVault,
                )
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top area: Preview back bar (if preview) + Search pill
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isPreviewMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onExitPreview) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = "Pratinjau Launcher",
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = Color.White,
                                shadow = textShadow,
                            ),
                        )
                    }
                }

                // Clean frosted white search pill matching screenshot 2
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.88f),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { drawerOpen = true }
                        .testTag("launcher_search_pill"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Cari aplikasi…",
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 15.sp,
                                color = Color(0xFF6B7280),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                AnimatedVisibility(visible = !isDefaultLauncher && !bannerDismissed) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Jadikan Home Default",
                                    style = TextStyle(
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF111827),
                                    ),
                                )
                                Text(
                                    text = "Agar launcher tampil saat tekan tombol Home.",
                                    style = TextStyle(
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 11.sp,
                                        color = Color(0xFF6B7280),
                                    ),
                                )
                            }
                            TextButton(onClick = onDismissBanner) {
                                Text("Nanti", color = Color(0xFF6B7280))
                            }
                            Button(onClick = onOpenDefaultLauncherSettings) {
                                Text("Atur")
                            }
                        }
                    }
                }
            }

            // Middle-bottom stock launcher layout: Clock/Date + 4-col App Grid Pages + Dots + Dock
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Thin light clock & date matching screenshot 2
                Column(modifier = Modifier.padding(horizontal = 6.dp)) {
                    Text(
                        text = timeText,
                        style = TextStyle(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Light,
                            fontSize = 54.sp,
                            letterSpacing = (-1.5).sp,
                            color = Color.White,
                            shadow = textShadow,
                        ),
                    )
                    Text(
                        text = dateText,
                        style = TextStyle(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            color = Color.White.copy(alpha = 0.94f),
                            shadow = textShadow,
                        ),
                    )
                    if (showDoubleTapHint) {
                        Text(
                            text = "Ketuk 2× area kosong untuk Ruang Rahasia",
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.8f),
                                shadow = textShadow,
                            ),
                        )
                    }
                }

                // 4-column Swipeable Home App Pages (2 rows x 4 cols per page like screenshot 2)
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(198.dp),
                ) { pageIndex ->
                    val pageApps = homePages.getOrNull(pageIndex).orEmpty()
                    if (pageApps.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Ketuk 'Semua Aplikasi' di bawah untuk melihat aplikasi",
                                style = TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.9f),
                                    shadow = textShadow,
                                ),
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            val rows = pageApps.chunked(4)
                            rows.forEach { rowApps ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    repeat(4) { slot ->
                                        val app = rowApps.getOrNull(slot)
                                        if (app != null) {
                                            LauncherAppTile(
                                                app = app,
                                                labelColor = Color.White,
                                                labelShadow = textShadow,
                                                onClick = { onLaunchApp(app.packageName) },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectedMenuApp = app
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Page Indicator Dots + Subtle App Drawer Handle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pagerState.pageCount > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(pagerState.pageCount) { i ->
                                Box(
                                    modifier = Modifier
                                        .size(if (i == pagerState.currentPage) 7.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (i == pagerState.currentPage) Color.White
                                            else Color.White.copy(alpha = 0.45f)
                                        )
                                )
                            }
                        }
                    }
                }

                // Clean App Drawer trigger pill
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { drawerOpen = true }
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("launcher_open_drawer_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Semua Aplikasi",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Semua Aplikasi",
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.92f),
                                shadow = textShadow,
                            ),
                        )
                    }
                }

                // Bottom Dock: 4 clean squircle icons sitting directly on wallpaper (like screenshot 2)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DockSquircleIcon(
                        icon = Icons.Rounded.Call,
                        backgroundColor = Color(0xFF22C55E),
                        contentDescription = "Telepon",
                        onClick = { onLaunchShortcut(EssentialShortcut.PHONE) },
                    )
                    DockSquircleIcon(
                        icon = Icons.Rounded.ChatBubble,
                        backgroundColor = Color(0xFF3B82F6),
                        contentDescription = "Pesan",
                        onClick = { onLaunchShortcut(EssentialShortcut.MESSAGES) },
                    )
                    DockSquircleIcon(
                        icon = Icons.Rounded.CameraAlt,
                        backgroundColor = Color(0xFFE5E7EB),
                        iconTint = Color(0xFF1F2937),
                        contentDescription = "Kamera",
                        onClick = { onLaunchShortcut(EssentialShortcut.CAMERA) },
                    )
                    DockSquircleIcon(
                        icon = Icons.Rounded.PlayArrow,
                        backgroundColor = YukCrimson,
                        contentDescription = "YukTube",
                        onClick = {
                            if (isPreviewMode) onExitPreview() else onOpenYukTube()
                        },
                    )
                }
            }
        }

        // LIGHT SOLID APP DRAWER (zero overdraw ghosting, crisp dark status bar icons, ultra-smooth scrolling)
        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF6F7F9))
                    .safeDrawingPadding(),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Clean white rounded search bar
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        OutlinedTextField(
                            value = drawerSearch,
                            onValueChange = { drawerSearch = it },
                            placeholder = {
                                Text(
                                    text = "Cari aplikasi",
                                    color = Color(0xFF9CA3AF),
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = Color(0xFF2563EB),
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        if (drawerSearch.isNotEmpty()) {
                                            drawerSearch = ""
                                        } else {
                                            drawerOpen = false
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Tutup",
                                        tint = Color(0xFF6B7280),
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White,
                                focusedTextColor = Color(0xFF111827),
                                unfocusedTextColor = Color(0xFF111827),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (filteredDrawerApps.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isAppsLoading) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = YukCrimson,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(32.dp),
                                    )
                                    Text(
                                        text = "Memuat aplikasi…",
                                        color = Color(0xFF6B7280),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            } else {
                                Text(
                                    text = "Aplikasi tidak ditemukan",
                                    color = Color(0xFF6B7280),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(
                                items = filteredDrawerApps,
                                key = { it.packageName },
                                contentType = { "app_tile" },
                            ) { app ->
                                LauncherAppTile(
                                    app = app,
                                    labelColor = Color(0xFF374151),
                                    labelShadow = null,
                                    onClick = {
                                        drawerOpen = false
                                        drawerSearch = ""
                                        onLaunchApp(app.packageName)
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedMenuApp = app
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Long-press native-style App Options Dialog (Open, Info, Hide to Vault, Uninstall!)
        selectedMenuApp?.let { app ->
            Dialog(onDismissRequest = { selectedMenuApp = null }) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF3F4F6),
                                modifier = Modifier.size(44.dp),
                            ) {
                                if (app.iconBitmap != null) {
                                    Image(
                                        bitmap = app.iconBitmap,
                                        contentDescription = app.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize().padding(4.dp),
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Apps, null, tint = Color(0xFF6B7280))
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = TextStyle(
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color(0xFF111827),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (app.isSystemApp) "Aplikasi sistem" else "Aplikasi terpasang",
                                    style = TextStyle(
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 12.sp,
                                        color = Color(0xFF6B7280),
                                    ),
                                )
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color(0xFFE5E7EB),
                        )

                        AppMenuRow(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            label = "Buka Aplikasi",
                            tint = Color(0xFF111827),
                            onClick = {
                                selectedMenuApp = null
                                onLaunchApp(app.packageName)
                            },
                        )
                        AppMenuRow(
                            icon = Icons.Outlined.Info,
                            label = "Info Aplikasi",
                            tint = Color(0xFF111827),
                            onClick = {
                                selectedMenuApp = null
                                onOpenAppInfo(app.packageName)
                            },
                        )
                        AppMenuRow(
                            icon = Icons.Outlined.VisibilityOff,
                            label = "Sembunyikan ke Ruang Rahasia",
                            tint = Color(0xFF111827),
                            onClick = {
                                selectedMenuApp = null
                                onHideApp(app.packageName)
                            },
                        )
                        if (!app.isSystemApp) {
                            AppMenuRow(
                                icon = Icons.Outlined.DeleteOutline,
                                label = "Uninstall Aplikasi",
                                tint = Color(0xFFDC2626),
                                onClick = {
                                    selectedMenuApp = null
                                    onUninstallApp(app.packageName)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LauncherAppTile(
    app: InstalledApp,
    labelColor: Color,
    labelShadow: Shadow?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (app.iconBitmap != null) {
                Image(
                    bitmap = app.iconBitmap,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = Color(0xFF9CA3AF),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Text(
            text = app.label,
            style = TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = labelColor,
                shadow = labelShadow,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DockSquircleIcon(
    icon: ImageVector,
    backgroundColor: Color,
    contentDescription: String,
    iconTint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(58.dp)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(backgroundColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun AppMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = tint,
            ),
        )
    }
}
