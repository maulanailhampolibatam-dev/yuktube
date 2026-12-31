package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.CopyrightFooter
import com.example.ui.components.YukTubeWordmark
import com.example.ui.theme.YukCrimson
import com.example.ui.theme.YukCrimsonDark
import com.example.ui.theme.YukDoneGreen
import com.example.ui.theme.YukDoneGreenSoft

/**
 * Interactive hands-on onboarding guide where new users actually practice:
 * 1) Tapping a video card -> full-screen rotatable mode
 * 2) Double-tapping the YukTube header -> unlocking Ruang Rahasia
 * 3) Long-pressing an app icon -> native Info / Hide / Uninstall menu
 * 4) Real quick-setup buttons (Create PIN, Set Default Home Launcher, Start adding first video)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingGuideScreen(
    hasPin: Boolean,
    isDefaultLauncher: Boolean,
    onSetupPinNow: () -> Unit,
    onOpenHomeDefaultNow: () -> Unit,
    onFinish: (openAddVideoAfter: Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val totalSteps = 4
    var step by remember { mutableIntStateOf(0) }

    // Interactive completion flags for each hands-on task
    var step1Tapped by remember { mutableStateOf(false) }
    var step2DoubleTapped by remember { mutableStateOf(false) }
    var step2HintTaps by remember { mutableIntStateOf(0) }
    var step3MenuOpened by remember { mutableStateOf(false) }
    var step3Completed by remember { mutableStateOf(false) }

    val canAdvance = when (step) {
        0 -> step1Tapped
        1 -> step2DoubleTapped
        2 -> step3Completed
        else -> true
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "Latihan ${step + 1} / $totalSteps",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }

                TextButton(
                    onClick = { onFinish(false) },
                    modifier = Modifier.testTag("guide_skip_button"),
                ) {
                    Text("Lewati")
                }
            }

            // Interactive Step Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                when (step) {
                    0 -> InteractiveStepPlay(
                        completed = step1Tapped,
                        onTapDemo = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            step1Tapped = true
                        },
                    )
                    1 -> InteractiveStepDoubleTap(
                        completed = step2DoubleTapped,
                        singleTapCount = step2HintTaps,
                        onSingleTap = { step2HintTaps += 1 },
                        onDoubleTapSuccess = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            step2DoubleTapped = true
                        },
                    )
                    2 -> InteractiveStepLongPress(
                        menuOpened = step3MenuOpened,
                        completed = step3Completed,
                        onLongPressIcon = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            step3MenuOpened = true
                        },
                        onSelectMenuAction = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            step3Completed = true
                            step3MenuOpened = false
                        },
                    )
                    else -> InteractiveStepReady(
                        hasPin = hasPin,
                        isDefaultLauncher = isDefaultLauncher,
                        onSetupPinNow = onSetupPinNow,
                        onOpenHomeDefaultNow = onOpenHomeDefaultNow,
                    )
                }
            }

            // Bottom Navigation Controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Step Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(totalSteps) { i ->
                        val active = i == step
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 26.dp else 8.dp,
                            animationSpec = spring(),
                            label = "interactive_dot",
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        active -> MaterialTheme.colorScheme.primary
                                        i < step -> YukDoneGreen
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                        )
                    }
                }

                if (step < totalSteps - 1) {
                    Button(
                        onClick = { step += 1 },
                        enabled = canAdvance,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("guide_next_button"),
                    ) {
                        Text(
                            text = if (canAdvance) "Lanjut ke Latihan Berikutnya" else "Selesaikan Aksi di Atas",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Button(
                        onClick = { onFinish(true) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("guide_add_first_video"),
                    ) {
                        Text("Mulai & Tambah Video Pertama")
                    }
                    OutlinedButton(
                        onClick = { onFinish(false) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Masuk ke Beranda Kosong")
                    }
                }

                CopyrightFooter()
            }
        }
    }
}

@Composable
private fun InteractiveStepPlay(
    completed: Boolean,
    onTapDemo: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Coba Ketuk Video",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "YukTube memutar video langsung full screen (potret & lanskap) tanpa keluar ke aplikasi YouTube asli.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Interactive mock video card user must tap
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (completed) Color(0xFF0F1115) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                2.dp,
                if (completed) YukDoneGreen else MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onTapDemo)
                .testTag("guide_tap_video_demo"),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (!completed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(YukCrimson, YukCrimsonDark))
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Ketuk untuk mencoba",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Ketuk kartu ini sekarang",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = "Berhasil! Layar Penuh Siap Diputar",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Gunakan tombol putar di pojok kanan atas pemutar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }

        StepSuccessChip(visible = completed, text = "Mantap! Lanjut ke latihan berikutnya.")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InteractiveStepDoubleTap(
    completed: Boolean,
    singleTapCount: Int,
    onSingleTap: () -> Unit,
    onDoubleTapSuccess: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Coba Ketuk 2× Ruang Rahasia",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Ketuk 2× judul YukTube di Beranda (atau area kosong di Launcher) untuk membuka Ruang Rahasia ber-PIN.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = if (completed) Color(0xFF0F1115) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                2.dp,
                if (completed) YukDoneGreen else MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(22.dp))
                .combinedClickable(
                    onClick = onSingleTap,
                    onDoubleClick = onDoubleTapSuccess,
                )
                .testTag("guide_double_tap_demo"),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (!completed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        YukTubeWordmark()
                        Text(
                            text = if (singleTapCount > 0) {
                                "Ketuk cepat 2× berturut-turut!"
                            } else {
                                "Ketuk 2× kotak ini"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(42.dp),
                        )
                        Text(
                            text = "Ruang Rahasia Terbuka!",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        StepSuccessChip(visible = completed, text = "Keren! Kamu sudah kuasai gestur rahasia.")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InteractiveStepLongPress(
    menuOpened: Boolean,
    completed: Boolean,
    onLongPressIcon: () -> Unit,
    onSelectMenuAction: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Coba Tekan Lama Ikon",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Di Launcher YukTube, tekan lama aplikasi mana saja untuk Info Aplikasi, Sembunyikan, atau Uninstall.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (!menuOpened && !completed) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .combinedClickable(
                        onClick = {},
                        onLongClick = onLongPressIcon,
                    )
                    .padding(horizontal = 32.dp, vertical = 20.dp)
                    .testTag("guide_long_press_demo"),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF3B82F6)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Text(
                        text = "Tekan & Tahan Ikon Ini",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else if (menuOpened && !completed) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Pilih salah satu aksi:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSelectMenuAction)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Info, null, tint = Color(0xFF111827))
                        Text("Info Aplikasi", fontWeight = FontWeight.Medium)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSelectMenuAction)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.VisibilityOff, null, tint = Color(0xFF111827))
                        Text("Sembunyikan ke Ruang Rahasia", fontWeight = FontWeight.Medium)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSelectMenuAction)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, null, tint = Color(0xFFDC2626))
                        Text("Uninstall Aplikasi", color = Color(0xFFDC2626), fontWeight = FontWeight.Medium)
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = YukDoneGreenSoft,
                border = BorderStroke(1.dp, YukDoneGreen),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = YukDoneGreen,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = "Menu Aplikasi Berhasil Dicoba!",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = YukDoneGreen,
                    )
                    Text(
                        text = "Fitur Uninstall & Info langsung membuka dialog asli Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF166534),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveStepReady(
    hasPin: Boolean,
    isDefaultLauncher: Boolean,
    onSetupPinNow: () -> Unit,
    onOpenHomeDefaultNow: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = YukDoneGreen,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = "Semua Siap Digunakan!",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Tidak ada data contoh. Anda bisa langsung mulai menambahkan video pilihan atau mengatur PIN & Launcher sekarang.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onSetupPinNow),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = if (hasPin) YukDoneGreen else MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasPin) "PIN Ruang Rahasia Aktif" else "Buat PIN Ruang Rahasia",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Ketuk untuk mengatur PIN 4 digit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenHomeDefaultNow),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = null,
                    tint = if (isDefaultLauncher) YukDoneGreen else MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isDefaultLauncher) "Launcher Default Aktif" else "Atur Sebagai Home Default",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Gunakan tampilan launcher bening YukTube",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepSuccessChip(
    visible: Boolean,
    text: String,
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn() + fadeIn(),
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = YukDoneGreenSoft,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = YukDoneGreen,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = YukDoneGreen,
                    fontSize = 12.sp,
                )
            }
        }
    }
}
