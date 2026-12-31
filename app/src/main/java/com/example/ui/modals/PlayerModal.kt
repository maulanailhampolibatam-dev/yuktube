package com.example.ui.modals

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.DEFAULT_TAGS
import com.example.data.VideoItemDisplay
import com.example.ui.theme.VaultBg
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.YukTubeTheme

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlayerModal(
    display: VideoItemDisplay,
    availableTags: List<String> = DEFAULT_TAGS,
    onToggleWatched: () -> Unit,
    onToggleVault: () -> Unit,
    onSaveEdit: (title: String, note: String, channelName: String, tag: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val item = display.item

    var isEditing by remember(item.id) { mutableStateOf(false) }
    var showInfoSheet by remember(item.id) { mutableStateOf(false) }
    var editTitle by remember(item.id, item.title) { mutableStateOf(item.title) }
    var editNote by remember(item.id, item.note) { mutableStateOf(item.note) }
    var editChannel by remember(item.id, display.channelName) { mutableStateOf(display.channelName) }
    var editTag by remember(item.id, item.tag) { mutableStateOf(item.tag) }

    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val customViewContainerRef = remember { mutableStateOf<FrameLayout?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val appOrigin = remember(context.packageName) {
        "https://${context.packageName}"
    }
    val embedHtml = remember(item.id, item.videoId, item.listId, item.type, appOrigin) {
        item.buildEmbedHtml(origin = appOrigin)
    }

    // Use immersive dark system bars while the full-screen player is open
    DisposableEffect(view) {
        val window = (context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars ?: true
        val prevLightNav = controller?.isAppearanceLightNavigationBars ?: true

        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            controller?.isAppearanceLightStatusBars = prevLightStatus
            controller?.isAppearanceLightNavigationBars = prevLightNav
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            isEditing -> isEditing = false
            showInfoSheet -> showInfoSheet = false
            else -> onDismiss()
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            webViewRef.value?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef.value = null
        }
    }

    YukTubeTheme(darkVaultMode = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                // Full-screen cinema video area (immediately fills entire viewport!)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(android.graphics.Color.BLACK)
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    javaScriptCanOpenWindowsAutomatically = false
                                    setSupportMultipleWindows(false)
                                    loadWithOverviewMode = false
                                    useWideViewPort = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) return
                                        customFullscreenView = view
                                        customViewCallback = callback
                                        customViewContainerRef.value?.apply {
                                            removeAllViews()
                                            addView(
                                                view,
                                                FrameLayout.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                ),
                                            )
                                            visibility = View.VISIBLE
                                        }
                                    }

                                    override fun onHideCustomView() {
                                        customViewContainerRef.value?.apply {
                                            removeAllViews()
                                            visibility = View.GONE
                                        }
                                        customFullscreenView = null
                                        customViewCallback?.onCustomViewHidden()
                                        customViewCallback = null
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        if (request?.isForMainFrame == false) return false
                                        val url = request?.url?.toString().orEmpty()
                                        // Keep ONLY embed player URLs inside the WebView.
                                        // Never let m.youtube.com/watch or /shorts hijack the player frame.
                                        val isAllowedEmbed = url == "about:blank" ||
                                            url == appOrigin ||
                                            url == "$appOrigin/" ||
                                            url.contains("youtube.com/embed/") ||
                                            url.contains("youtube-nocookie.com/embed/") ||
                                            url.contains("googlevideo.com")
                                        if (isAllowedEmbed) return false

                                        // Open external YouTube links cleanly outside the WebView
                                        if (url.startsWith("http://") || url.startsWith("https://")) {
                                            runCatching {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        }
                                        return true
                                    }
                                }
                                loadDataWithBaseURL(
                                    appOrigin,
                                    embedHtml,
                                    "text/html",
                                    "UTF-8",
                                    null,
                                )
                                tag = "${item.id}_${item.videoId}_${item.listId}"
                                webViewRef.value = this
                            }
                        },
                        update = { wv ->
                            val currentTag = wv.tag as? String
                            val nextTag = "${item.id}_${item.videoId}_${item.listId}"
                            if (currentTag != nextTag) {
                                wv.tag = nextTag
                                wv.loadDataWithBaseURL(
                                    appOrigin,
                                    embedHtml,
                                    "text/html",
                                    "UTF-8",
                                    null,
                                )
                            }
                        },
                    )

                    // Sleek top translucent bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.72f),
                                    1f to Color.Transparent,
                                )
                            )
                            .safeDrawingPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .testTag("player_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                tint = Color.White,
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = item.contentType.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultCrimson,
                                )
                                if (display.channelName.isNotBlank()) {
                                    Text(
                                        text = "• ${display.channelName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.75f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (item.isHiddenInVault) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = "Ruang Rahasia",
                                        tint = VaultEmerald,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.externalUrl)))
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .testTag("player_open_external"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = "Buka di YouTube",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Compact, clean dark bottom control dock (zero text truncation!)
                Surface(
                    color = VaultBg.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerDockAction(
                                icon = if (item.isWatched) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                label = if (item.isWatched) "Selesai" else "Tandai",
                                tint = if (item.isWatched) VaultEmerald else Color.White,
                                onClick = onToggleWatched,
                                modifier = Modifier.testTag("player_watched_button"),
                            )
                            PlayerDockAction(
                                icon = Icons.Outlined.Info,
                                label = "Info",
                                tint = if (showInfoSheet) VaultCrimson else Color.White,
                                onClick = {
                                    isEditing = false
                                    showInfoSheet = !showInfoSheet
                                },
                            )
                            PlayerDockAction(
                                icon = Icons.Outlined.Edit,
                                label = "Edit",
                                tint = if (isEditing) VaultCrimson else Color.White,
                                onClick = {
                                    showInfoSheet = false
                                    isEditing = !isEditing
                                },
                            )
                            PlayerDockAction(
                                icon = if (item.isHiddenInVault) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                                label = if (item.isHiddenInVault) "Publik" else "Rahasia",
                                tint = if (item.isHiddenInVault) VaultEmerald else Color.White,
                                onClick = onToggleVault,
                                modifier = Modifier.testTag("player_vault_toggle"),
                            )
                            PlayerDockAction(
                                icon = Icons.Outlined.DeleteOutline,
                                label = "Hapus",
                                tint = Color(0xFFFB7185),
                                onClick = onDelete,
                                modifier = Modifier.testTag("player_delete_button"),
                            )
                        }
                    }
                }
            }

            // Expandable Info / Edit Drawer overlay above the dock
            AnimatedVisibility(
                visible = showInfoSheet || isEditing,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 78.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (isEditing) "Edit Video" else "Detail Video",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            IconButton(
                                onClick = {
                                    showInfoSheet = false
                                    isEditing = false
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Tutup panel",
                                    tint = Color.White.copy(alpha = 0.7f),
                                )
                            }
                        }

                        if (!isEditing) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (display.channelName.isNotBlank()) {
                                    Text(
                                        text = display.channelName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.75f),
                                    )
                                }
                                if (item.tag.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.White.copy(alpha = 0.1f),
                                    ) {
                                        Text(
                                            text = item.tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            if (item.note.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.06f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = item.note,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                label = { Text("Judul Video") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = editChannel,
                                onValueChange = { editChannel = it },
                                label = { Text("Channel") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                availableTags.forEach { tag ->
                                    FilterChip(
                                        selected = editTag.equals(tag, ignoreCase = true),
                                        onClick = { editTag = tag },
                                        label = { Text(tag, maxLines = 1) },
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = editNote,
                                onValueChange = { editNote = it },
                                label = { Text("Catatan") },
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { isEditing = false },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Batal")
                                }
                                Button(
                                    onClick = {
                                        onSaveEdit(editTitle, editNote, editChannel, editTag)
                                        isEditing = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = VaultCrimson),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Simpan")
                                }
                            }
                        }
                    }
                }
            }

            // Native HTML5 custom fullscreen video container (when user clicks YT fullscreen icon)
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        visibility = View.GONE
                        customViewContainerRef.value = this
                    }
                },
            )
        }
    }
}

@Composable
private fun PlayerDockAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint.copy(alpha = 0.92f),
            maxLines = 1,
        )
    }
}
