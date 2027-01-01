package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.AppTab
import kotlin.math.roundToInt

enum class TourStep(
    val requiredTab: AppTab,
    val title: String,
    val description: String,
    val tapHint: String,
    val cornerRadiusDp: Float = 18f,
    val paddingDp: Float = 8f,
) {
    ADD_LINK_FAB(
        requiredTab = AppTab.HOME,
        title = "Tambah Video Pilihan",
        description = "Tempel link video, Short, atau channel YouTube. Video langsung diputar layar penuh (potret & lanskap) tanpa keluar ke YouTube asli.",
        tapHint = "Ketuk tombol yang disorot",
        cornerRadiusDp = 22f,
        paddingDp = 8f,
    ),
    HOME_HEADER_VAULT(
        requiredTab = AppTab.HOME,
        title = "Ruang Rahasia Ber-PIN",
        description = "Ketuk 2× judul YukTube atau tekan ikon gembok untuk membuka aplikasi & video yang disembunyikan dengan PIN.",
        tapHint = "Ketuk area judul untuk lanjut",
        cornerRadiusDp = 16f,
        paddingDp = 6f,
    ),
    SEARCH_BAR(
        requiredTab = AppTab.HOME,
        title = "Cari & Saring Cepat",
        description = "Temukan video berdasarkan judul, catatan, atau channel. Gunakan chip filter di bawahnya untuk menyembunyikan yang sudah selesai.",
        tapHint = "Ketuk kolom pencarian untuk lanjut",
        cornerRadiusDp = 18f,
        paddingDp = 6f,
    ),
    TAB_CHANNELS(
        requiredTab = AppTab.HOME,
        title = "Kelola Channel Favorit",
        description = "Ketuk tab Channel untuk menambahkan channel YouTube dan menyinkronkan video terbaru dalam satu tempat.",
        tapHint = "Ketuk tab Channel",
        cornerRadiusDp = 18f,
        paddingDp = 4f,
    ),
    TAB_SETTINGS(
        requiredTab = AppTab.CHANNELS,
        title = "Pengaturan & Backup",
        description = "Ketuk tab Pengaturan untuk membuat PIN, mengaktifkan launcher bening, dan mencadangkan data lokal.",
        tapHint = "Ketuk tab Pengaturan",
        cornerRadiusDp = 18f,
        paddingDp = 4f,
    ),
    SETTINGS_VAULT_CARD(
        requiredTab = AppTab.SETTINGS,
        title = "Launcher Bening & Uninstall",
        description = "Di sini Anda dapat mengaktifkan Mode Launcher transparan. Tekan lama ikon aplikasi mana saja untuk Info, Sembunyikan, atau Uninstall.",
        tapHint = "Ketuk Selesai untuk mulai memakai YukTube",
        cornerRadiusDp = 22f,
        paddingDp = 6f,
    ),
}

@Stable
class SpotlightBoundsRegistry {
    private val boundsMap = mutableStateMapOf<TourStep, Rect>()

    fun update(step: TourStep, rect: Rect) {
        if (rect.width > 0f && rect.height > 0f) {
            boundsMap[step] = rect
        }
    }

    fun get(step: TourStep): Rect? = boundsMap[step]
}

fun Modifier.tourTarget(
    registry: SpotlightBoundsRegistry?,
    step: TourStep,
): Modifier {
    if (registry == null) return this
    return this.onGloballyPositioned { coordinates ->
        registry.update(step, coordinates.boundsInRoot())
    }
}

/**
 * Real interactive spotlight product tour overlay rendered directly above the live app UI.
 * Cuts a glowing rounded spotlight around the active element, blocks stray background taps,
 * and advances when the user taps the highlighted control or the callout action button.
 */
@Composable
fun SpotlightTourOverlay(
    visible: Boolean,
    activeStep: TourStep,
    registry: SpotlightBoundsRegistry,
    onSpotlightTap: (TourStep) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = visible) {
        onSkip()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        val density = LocalDensity.current
        var tooltipHeightPx by remember { mutableIntStateOf(0) }
        var overlayRootOrigin by remember { mutableStateOf(Offset.Zero) }

        val steps = TourStep.entries
        val stepIndex = steps.indexOf(activeStep)
        val isLastStep = stepIndex == steps.lastIndex

        val rawTargetRect = registry.get(activeStep)
        val localTargetRect = remember(rawTargetRect, overlayRootOrigin, activeStep, density) {
            if (rawTargetRect == null) {
                Rect.Zero
            } else {
                val padPx = with(density) { activeStep.paddingDp.dp.toPx() }
                Rect(
                    left = rawTargetRect.left - overlayRootOrigin.x - padPx,
                    top = rawTargetRect.top - overlayRootOrigin.y - padPx,
                    right = rawTargetRect.right - overlayRootOrigin.x + padPx,
                    bottom = rawTargetRect.bottom - overlayRootOrigin.y + padPx,
                )
            }
        }

        val hasValidTarget = localTargetRect.width > 10f && localTargetRect.height > 10f

        val animatedTarget by animateRectAsState(
            targetValue = localTargetRect,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "spotlight_rect",
        )

        val pulseTransition = rememberInfiniteTransition(label = "spotlight_pulse")
        val pulseExpandPx by pulseTransition.animateFloat(
            initialValue = 2f,
            targetValue = 11f,
            animationSpec = infiniteRepeatable(
                animation = tween(1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_expand",
        )
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_alpha",
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    overlayRootOrigin = Offset(b.left, b.top)
                }
                .pointerInput(activeStep, localTargetRect, hasValidTarget) {
                    detectTapGestures { offset ->
                        if (hasValidTarget && localTargetRect.contains(offset)) {
                            onSpotlightTap(activeStep)
                        }
                    }
                }
                .testTag("spotlight_tour_overlay"),
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val containerHeightPx = with(density) { maxHeight.toPx() }
            val horizontalMarginPx = with(density) { 18.dp.toPx() }
            val gapPx = with(density) { 14.dp.toPx() }
            val safeBottomPx = with(density) { 28.dp.toPx() }
            val safeTopPx = with(density) { 44.dp.toPx() }
            val cornerPx = with(density) { activeStep.cornerRadiusDp.dp.toPx() }
            val youtubeRed = Color(0xFFFF0000)

            // Scrim with clear spotlight cutout & pulsing highlight border
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
            ) {
                drawRect(color = Color(0xFF0A0D12).copy(alpha = 0.72f))

                if (hasValidTarget && animatedTarget.width > 4f && animatedTarget.height > 4f) {
                    val clampedLeft = animatedTarget.left.coerceAtLeast(4f)
                    val clampedTop = animatedTarget.top.coerceAtLeast(4f)
                    val clampedRight = animatedTarget.right.coerceAtMost(size.width - 4f)
                    val clampedBottom = animatedTarget.bottom.coerceAtMost(size.height - 4f)
                    val holeSize = Size(
                        width = (clampedRight - clampedLeft).coerceAtLeast(1f),
                        height = (clampedBottom - clampedTop).coerceAtLeast(1f),
                    )
                    val holeOffset = Offset(clampedLeft, clampedTop)

                    // Cutout hole
                    drawRoundRect(
                        color = Color.Transparent,
                        topLeft = holeOffset,
                        size = holeSize,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        blendMode = BlendMode.Clear,
                    )

                    // Crisp inner highlight ring
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.92f),
                        topLeft = holeOffset,
                        size = holeSize,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = 2.dp.toPx()),
                    )

                    // Pulsing YouTube-red outer beacon ring
                    drawRoundRect(
                        color = youtubeRed.copy(alpha = pulseAlpha),
                        topLeft = Offset(
                            holeOffset.x - pulseExpandPx,
                            holeOffset.y - pulseExpandPx,
                        ),
                        size = Size(
                            holeSize.width + pulseExpandPx * 2f,
                            holeSize.height + pulseExpandPx * 2f,
                        ),
                        cornerRadius = CornerRadius(
                            cornerPx + pulseExpandPx * 0.5f,
                            cornerPx + pulseExpandPx * 0.5f,
                        ),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }

            // Compute whether tooltip goes below or above the spotlighted element
            val spaceBelow = if (hasValidTarget) containerHeightPx - localTargetRect.bottom - gapPx - safeBottomPx else 0f
            val placeBelow = if (hasValidTarget) {
                spaceBelow >= (tooltipHeightPx.coerceAtLeast(160)) || localTargetRect.center.y < containerHeightPx * 0.45f
            } else {
                true
            }

            val tooltipYOffsetPx = if (!hasValidTarget) {
                ((containerHeightPx - tooltipHeightPx) / 2f).roundToInt().coerceAtLeast(safeTopPx.roundToInt())
            } else if (placeBelow) {
                (localTargetRect.bottom + gapPx)
                    .coerceAtMost(containerHeightPx - tooltipHeightPx - safeBottomPx)
                    .coerceAtLeast(safeTopPx)
                    .roundToInt()
            } else {
                (localTargetRect.top - gapPx - tooltipHeightPx)
                    .coerceAtLeast(safeTopPx)
                    .roundToInt()
            }

            val targetCenterX = if (hasValidTarget) localTargetRect.center.x else containerWidthPx / 2f
            val arrowHalfWidthPx = with(density) { 10.dp.toPx() }
            val arrowHeightPx = with(density) { 9.dp.toPx() }
            val cardMaxWidthPx = (containerWidthPx - horizontalMarginPx * 2f)
                .coerceAtMost(with(density) { 420.dp.toPx() })
            val cardLeftPx = ((containerWidthPx - cardMaxWidthPx) / 2f).coerceAtLeast(horizontalMarginPx)
            val arrowCenterInCardPx = (targetCenterX - cardLeftPx)
                .coerceIn(with(density) { 28.dp.toPx() }, cardMaxWidthPx - with(density) { 28.dp.toPx() })

            // Directional pointer arrow + sleek tooltip card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, tooltipYOffsetPx) }
                    .padding(horizontal = 18.dp)
                    .onSizeChanged { tooltipHeightPx = it.height },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top arrow when tooltip is below target
                        if (hasValidTarget && placeBelow) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(9.dp),
                            ) {
                                val path = Path().apply {
                                    moveTo(arrowCenterInCardPx, 0f)
                                    lineTo(arrowCenterInCardPx - arrowHalfWidthPx, arrowHeightPx + 1f)
                                    lineTo(arrowCenterInCardPx + arrowHalfWidthPx, arrowHeightPx + 1f)
                                    close()
                                }
                                drawPath(path = path, color = Color.White)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White,
                            shadowElevation = 12.dp,
                            border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("spotlight_tooltip_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    start = 18.dp,
                                    end = 14.dp,
                                    top = 12.dp,
                                    bottom = 16.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Top row: step badge + skip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = youtubeRed.copy(alpha = 0.12f),
                                        ) {
                                            Text(
                                                text = "${stepIndex + 1} / ${steps.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = youtubeRed,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }

                                        // Mini progress dots
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            repeat(steps.size) { i ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(if (i == stepIndex) 7.dp else 5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when {
                                                                i == stepIndex -> youtubeRed
                                                                i < stepIndex -> Color(0xFF16A34A)
                                                                else -> Color(0xFFD1D5DB)
                                                            }
                                                        ),
                                                )
                                            }
                                        }
                                    }

                                    TextButton(
                                        onClick = onSkip,
                                        modifier = Modifier.testTag("tour_skip_button"),
                                    ) {
                                        Text(
                                            text = "Lewati",
                                            color = Color(0xFF6B7280),
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }

                                // Title & explanation
                                Text(
                                    text = activeStep.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF111827),
                                )
                                Text(
                                    text = activeStep.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF4B5563),
                                    lineHeight = 20.sp,
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                // Bottom action row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.TouchApp,
                                            contentDescription = null,
                                            tint = youtubeRed,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = activeStep.tapHint,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF6B7280),
                                            maxLines = 2,
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Button(
                                        onClick = onNext,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = youtubeRed,
                                            contentColor = Color.White,
                                        ),
                                        modifier = Modifier.testTag("tour_next_button"),
                                    ) {
                                        Text(
                                            text = if (isLastStep) "Selesai" else "Lanjut",
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = if (isLastStep) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom arrow when tooltip is above target
                        if (hasValidTarget && !placeBelow) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(9.dp),
                            ) {
                                val path = Path().apply {
                                    moveTo(arrowCenterInCardPx, arrowHeightPx)
                                    lineTo(arrowCenterInCardPx - arrowHalfWidthPx, -1f)
                                    lineTo(arrowCenterInCardPx + arrowHalfWidthPx, -1f)
                                    close()
                                }
                                drawPath(path = path, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
