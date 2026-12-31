package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.EssentialShortcut
import com.example.data.InstalledApp
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.YukTubeTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LauncherHomeScreen(
    visibleApps: List<InstalledApp>,
    isDefaultLauncher: Boolean,
    bannerDismissed: Boolean,
    showDoubleTapHint: Boolean,
    isPreviewMode: Boolean,
    onLaunchApp: (String) -> Unit,
    onLaunchShortcut: (EssentialShortcut) -> Unit,
    onOpenYukTube: () -> Unit,
    onDoubleTapVault: () -> Unit,
    onOpenDefaultLauncherSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onExitPreview: () -> Unit = {},
) {
    if (isPreviewMode) {
        BackHandler(onBack = onExitPreview)
    }

    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var drawerOpen by remember { mutableStateOf(false) }
    var drawerSearch by remember { mutableStateOf("") }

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
        SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("id-ID")).format(Date(currentTime))
    }

    val filteredDrawerApps = remember(visibleApps, drawerSearch) {
        val q = drawerSearch.trim().lowercase()
        if (q.isEmpty()) visibleApps
        else visibleApps.filter { it.label.lowercase().contains(q) }
    }

    // Subtle text shadow keeps clock & labels readable on ANY user wallpaper (light or dark)
    val wallpaperShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.45f),
            offset = Offset(0f, 2f),
            blurRadius = 8f,
        )
    }

    YukTubeTheme(darkVaultMode = true) {
        // Real Home Launcher mode is completely transparent ("bening") so Android's live wallpaper shows through
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isPreviewMode) {
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF1F2937).copy(alpha = 0.86f),
                                    Color(0xFF111827).copy(alpha = 0.92f),
                                )
                            )
                        )
                    } else {
                        Modifier.background(Color.Transparent)
                    }
                ),
        ) {
            // Double-tap anywhere in empty wallpaper space opens Ruang Rahasia silently
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .combinedClickable(
                        onClick = {},
                        onDoubleClick = onDoubleTapVault,
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top area: Minimal Android stock-style clock/date ("At a Glance") + optional preview exit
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
                                    contentDescription = "Kembali ke YukTube",
                                    tint = Color.White,
                                )
                            }
                            Text(
                                text = "Pratinjau Launcher Bening",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Stock Android clean At-a-Glance date & time
                    Text(
                        text = dateText,
                        style = TextStyle(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 18.sp,
                            color = Color.White,
                            shadow = wallpaperShadow,
                        ),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Text(
                        text = timeText,
                        style = TextStyle(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 64.sp,
                            letterSpacing = (-2).sp,
                            color = Color.White,
                            shadow = wallpaperShadow,
                        ),
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )

                    if (showDoubleTapHint) {
                        Text(
                            text = stringResource(R.string.launcher_double_tap_hint),
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                shadow = wallpaperShadow,
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    AnimatedVisibility(visible = !isDefaultLauncher && !bannerDismissed) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF14181F).copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.launcher_set_default_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                Text(
                                    text = stringResource(R.string.launcher_set_default_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onOpenDefaultLauncherSettings) {
                                        Text(stringResource(R.string.launcher_set_default_button))
                                    }
                                    TextButton(onClick = onDismissBanner) {
                                        Text(
                                            stringResource(R.string.launcher_dismiss),
                                            color = Color.White.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom area: Minimal transparent App Drawer handle + Clean Stock-Style Glass Dock
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Minimal drawer pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.24f))
                            .clickable { drawerOpen = true }
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Semua Aplikasi",
                                style = TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                    shadow = wallpaperShadow,
                                ),
                            )
                        }
                    }

                    // Clean translucent stock-Android dock row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DockShortcutButton(
                            icon = Icons.Outlined.Phone,
                            label = stringResource(R.string.launcher_shortcut_phone),
                            shadow = wallpaperShadow,
                            onClick = { onLaunchShortcut(EssentialShortcut.PHONE) },
                        )
                        DockShortcutButton(
                            icon = Icons.Outlined.CameraAlt,
                            label = stringResource(R.string.launcher_shortcut_camera),
                            shadow = wallpaperShadow,
                            onClick = { onLaunchShortcut(EssentialShortcut.CAMERA) },
                        )
                        DockShortcutButton(
                            icon = Icons.Outlined.Language,
                            label = stringResource(R.string.launcher_shortcut_browser),
                            shadow = wallpaperShadow,
                            onClick = { onLaunchShortcut(EssentialShortcut.BROWSER) },
                        )
                        DockShortcutButton(
                            icon = Icons.Rounded.PlayArrow,
                            label = stringResource(R.string.launcher_shortcut_yuktube),
                            accent = true,
                            shadow = wallpaperShadow,
                            onClick = {
                                if (isPreviewMode) onExitPreview() else onOpenYukTube()
                            },
                        )
                    }
                }
            }

            if (drawerOpen) {
                ModalBottomSheet(
                    onDismissRequest = { drawerOpen = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = Color(0xFF14181F).copy(alpha = 0.90f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = drawerSearch,
                            onValueChange = { drawerSearch = it },
                            placeholder = { Text(stringResource(R.string.launcher_drawer_search)) },
                            singleLine = true,
                            shape = RoundedCornerShape(999.dp),
                            leadingIcon = { Icon(Icons.Outlined.Search, null) },
                            trailingIcon = {
                                if (drawerSearch.isNotEmpty()) {
                                    IconButton(onClick = { drawerSearch = "" }) {
                                        Icon(Icons.Outlined.Close, "Hapus")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (filteredDrawerApps.isEmpty()) {
                            Text(
                                text = stringResource(R.string.launcher_no_visible_apps),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 78.dp),
                                contentPadding = PaddingValues(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(420.dp),
                            ) {
                                items(filteredDrawerApps, key = { it.packageName }) { app ->
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                drawerOpen = false
                                                onLaunchApp(app.packageName)
                                            }
                                            .padding(4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.08f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (app.icon != null) {
                                                AsyncImage(
                                                    model = app.icon,
                                                    contentDescription = app.label,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(6.dp),
                                                )
                                            } else {
                                                Icon(Icons.Rounded.Apps, null, tint = Color.White)
                                            }
                                        }
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockShortcutButton(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    shadow: Shadow,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(
                    if (accent) MaterialTheme.colorScheme.primary
                    else Color.White.copy(alpha = 0.22f)
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                shadow = shadow,
            ),
            maxLines = 1,
        )
    }
}
