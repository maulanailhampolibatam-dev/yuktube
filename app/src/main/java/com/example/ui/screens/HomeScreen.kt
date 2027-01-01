package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.VideoItemDisplay
import com.example.ui.YukTubeUiState
import com.example.ui.components.SpotlightBoundsRegistry
import com.example.ui.components.TourStep
import com.example.ui.components.VideoCard
import com.example.ui.components.YukTubeWordmark
import com.example.ui.components.tourTarget
import com.example.ui.theme.YukDoneGreen

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: YukTubeUiState,
    onSearchChange: (String) -> Unit,
    onSelectTag: (String?) -> Unit,
    onClearChannelFilter: () -> Unit,
    onToggleHideWatched: (Boolean) -> Unit,
    onResetFilters: () -> Unit,
    onOpenVideo: (VideoItemDisplay) -> Unit,
    onToggleWatched: (VideoItemDisplay) -> Unit,
    onOpenAddLink: () -> Unit,
    onOpenVault: () -> Unit,
    tourRegistry: SpotlightBoundsRegistry? = null,
    modifier: Modifier = Modifier,
) {
    val selectedChannelName = state.channels
        .firstOrNull { it.channel.id == state.selectedChannelId }
        ?.channel?.name
    val hasActiveFilter = state.selectedChannelId != null ||
        state.selectedTag != null ||
        state.searchQuery.isNotBlank()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Brand Header (Double-tap wordmark or empty area opens Ruang Rahasia!)
        item(key = "home_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .combinedClickable(
                        onClick = {},
                        onDoubleClick = onOpenVault,
                    )
                    .padding(vertical = 4.dp)
                    .tourTarget(tourRegistry, TourStep.HOME_HEADER_VAULT)
                    .testTag("home_header_double_tap"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    YukTubeWordmark()
                    if (state.showDoubleTapHint) {
                        Text(
                            text = "Ketuk 2× judul untuk Ruang Rahasia",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 44.dp),
                        )
                    }
                }

                // Discreet Vault Trigger Button
                IconButton(
                    onClick = onOpenVault,
                    modifier = Modifier.testTag("home_vault_button"),
                ) {
                    Icon(
                        imageVector = if (state.hasPin) Icons.Outlined.Lock else Icons.Outlined.Shield,
                        contentDescription = "Buka Ruang Rahasia",
                        tint = if (state.hasPin) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // Clean Stats Overview Strip
        item(key = "stats_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatPillCard(
                    label = "Total",
                    value = state.totalCount.toString(),
                    accentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatPillCard(
                    label = "Belum",
                    value = state.unwatchedCount.toString(),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                StatPillCard(
                    label = "Selesai",
                    value = state.watchedCount.toString(),
                    accentColor = YukDoneGreen,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Search Field
        item(key = "search_bar") {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Cari judul, catatan, atau channel…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Hapus pencarian",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(tourRegistry, TourStep.SEARCH_BAR)
                    .testTag("home_search_input"),
            )
        }

        // Filter Chips Row
        item(key = "filter_chips") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = state.hideWatched,
                        onClick = { onToggleHideWatched(!state.hideWatched) },
                        label = { Text("Belum Ditonton", maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.testTag("chip_hide_watched"),
                    )
                    state.availableTags.forEach { tag ->
                        FilterChip(
                            selected = state.selectedTag.equals(tag, ignoreCase = true),
                            onClick = { onSelectTag(tag) },
                            label = { Text(tag, maxLines = 1) },
                        )
                    }
                }

                AnimatedVisibility(visible = selectedChannelName != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Channel: ${selectedChannelName.orEmpty()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            TextButton(onClick = onClearChannelFilter) {
                                Text("Hapus Filter")
                            }
                        }
                    }
                }
            }
        }

        // Video Feed or Clean Empty State
        if (state.filteredVideos.isEmpty()) {
            item(key = "empty_state") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(64.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        Text(
                            text = if (hasActiveFilter || state.hideWatched) {
                                "Tidak Ada Video yang Cocok"
                            } else {
                                "Daftar Tontonan Masih Kosong"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (hasActiveFilter || state.hideWatched) {
                                "Coba ubah kata kunci atau reset filter yang sedang aktif."
                            } else {
                                "Tempel link YouTube favoritmu untuk ditonton tenang tanpa gangguan algoritma."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (hasActiveFilter || state.hideWatched) {
                            Button(onClick = {
                                onResetFilters()
                                onToggleHideWatched(false)
                            }) {
                                Text("Reset Filter")
                            }
                        } else {
                            Button(onClick = onOpenAddLink) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_paste_link))
                            }
                        }
                    }
                }
            }
        } else {
            items(
                items = state.filteredVideos,
                key = { it.item.id },
            ) { display ->
                VideoCard(
                    display = display,
                    onOpen = { onOpenVideo(display) },
                    onToggleWatched = { onToggleWatched(display) },
                )
            }
        }
    }
}

@Composable
private fun StatPillCard(
    label: String,
    value: String,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
