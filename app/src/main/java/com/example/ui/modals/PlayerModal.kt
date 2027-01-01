package com.example.ui.modals

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenLockLandscape
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.VideoItemDisplay
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.YukTubeTheme

private class YukTubePlayerBridge(
    private val mainHandler: Handler,
    private val onDriftChangedCallback: (Boolean) -> Unit,
    private val onVideoEndedCallback: (Boolean) -> Unit,
) {
    @JavascriptInterface
    fun onDriftChanged(drifted: Boolean) {
        mainHandler.post { onDriftChangedCallback(drifted) }
    }

    @JavascriptInterface
    fun onVideoEnded(ended: Boolean) {
        mainHandler.post { onVideoEndedCallback(ended) }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun PlayerModal(
    display: VideoItemDisplay,
    onToggleWatched: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isCurrentlyLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val item = display.item

    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val customViewContainerRef = remember { mutableStateOf<FrameLayout?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var userForcedOrientation by remember { mutableStateOf<Int?>(null) }

    // Tracks if user clicked a recommended video inside YouTube's bottom shelf or reached end-screen
    var hasDriftedFromOriginal by remember(item.id) { mutableStateOf(false) }
    var isVideoEnded by remember(item.id) { mutableStateOf(false) }

    val appOrigin = remember(context.packageName) {
        "https://${context.packageName}"
    }
    val embedHtml = remember(item.id, item.videoId, item.listId, item.type, appOrigin) {
        item.buildEmbedHtml(origin = appOrigin)
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    fun returnToOriginalVideo() {
        val wv = webViewRef.value ?: return
        isVideoEnded = false
        hasDriftedFromOriginal = false
        wv.evaluateJavascript("window.yukReturnToOriginal && window.yukReturnToOriginal()") { result ->
            if (result != "true") {
                wv.loadDataWithBaseURL(
                    appOrigin,
                    embedHtml,
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
        }
    }

    fun replayCurrentVideo() {
        val wv = webViewRef.value ?: return
        isVideoEnded = false
        wv.evaluateJavascript("window.yukReplay && window.yukReplay()") { result ->
            if (result != "true") {
                wv.loadDataWithBaseURL(
                    appOrigin,
                    embedHtml,
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
        }
    }

    // Enable immersive system bars & sensor rotation while player is open; restore on exit
    DisposableEffect(view, activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars ?: true
        val prevLightNav = controller?.isAppearanceLightNavigationBars ?: true
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            activity?.requestedOrientation = prevOrientation
            controller?.show(WindowInsetsCompat.Type.systemBars())
            controller?.isAppearanceLightStatusBars = prevLightStatus
            controller?.isAppearanceLightNavigationBars = prevLightNav
        }
    }

    // Back button returns to the original video if user clicked a recommendation; otherwise exits player
    BackHandler {
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            hasDriftedFromOriginal -> {
                returnToOriginalVideo()
            }
            webViewRef.value?.canGoBack() == true -> {
                webViewRef.value?.goBack()
            }
            else -> onDismiss()
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            webViewRef.value?.apply {
                removeJavascriptInterface("YukTubeBridge")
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
                .background(Color.Black),
        ) {
            // Pure full-bleed embedded player (no access to external YouTube app/site)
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
                        addJavascriptInterface(
                            YukTubePlayerBridge(
                                mainHandler = mainHandler,
                                onDriftChangedCallback = { drifted ->
                                    hasDriftedFromOriginal = drifted
                                    if (drifted) isVideoEnded = false
                                },
                                onVideoEndedCallback = { ended ->
                                    isVideoEnded = ended
                                },
                            ),
                            "YukTubeBridge",
                        )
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
                                // Always allow iframe sub-resources needed for playback
                                if (request?.isForMainFrame == false) return false
                                val url = request?.url?.toString().orEmpty()
                                val isAllowedEmbed = url == "about:blank" ||
                                    url == appOrigin ||
                                    url == "$appOrigin/" ||
                                    url.contains("youtube.com/embed/") ||
                                    url.contains("youtube-nocookie.com/embed/") ||
                                    url.contains("googlevideo.com")
                                // Block all redirects to YouTube app / m.youtube.com / external browser
                                return !isAllowedEmbed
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
                        hasDriftedFromOriginal = false
                        isVideoEnded = false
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

            // Clean end-of-video overlay so YouTube's bottom recommendation shelf doesn't trap users
            AnimatedVisibility(
                visible = isVideoEnded && !hasDriftedFromOriginal,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "Video Selesai",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { replayCurrentVideo() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                            ) {
                                Icon(Icons.Rounded.Replay, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Putar Ulang")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (!item.isWatched) onToggleWatched()
                                    onDismiss()
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            ) {
                                Text("Selesai & Tutup", color = Color.White)
                            }
                        }
                    }
                }
            }

            // Minimal translucent top bar: Back, Title, Return to Original (when drifted), Watched, Rotate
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = {
                        if (hasDriftedFromOriginal) {
                            returnToOriginalVideo()
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .testTag("player_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (hasDriftedFromOriginal) "Kembali ke Video Awal" else "Kembali",
                        tint = Color.White,
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasDriftedFromOriginal) "Kembali ke: ${item.title}" else item.title,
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
                            text = if (hasDriftedFromOriginal) "Rekomendasi" else item.contentType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFF4D4D),
                        )
                        if (display.channelName.isNotBlank() && !hasDriftedFromOriginal) {
                            Text(
                                text = "• ${display.channelName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.76f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Always-reachable 1-tap Return/Replay original video button
                IconButton(
                    onClick = { returnToOriginalVideo() },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (hasDriftedFromOriginal) Color(0xFFFF0000)
                            else Color.Black.copy(alpha = 0.52f)
                        )
                        .testTag("player_return_original_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Kembali ke Video Utama",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }

                // Compact Watched toggle
                IconButton(
                    onClick = onToggleWatched,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .testTag("player_watched_button"),
                ) {
                    Icon(
                        imageVector = if (item.isWatched) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (item.isWatched) "Selesai ditonton" else "Tandai selesai",
                        tint = if (item.isWatched) VaultEmerald else Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Toggle Portrait <-> Landscape orientation cleanly
                IconButton(
                    onClick = {
                        val next = if (isCurrentlyLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                        userForcedOrientation = next
                        activity?.requestedOrientation = next
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .testTag("player_rotate_button"),
                ) {
                    Icon(
                        imageVector = when (userForcedOrientation) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> Icons.Rounded.ScreenLockLandscape
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT -> Icons.Rounded.ScreenLockPortrait
                            else -> Icons.Rounded.ScreenRotation
                        },
                        contentDescription = if (isCurrentlyLandscape) "Ubah ke Potret" else "Ubah ke Lanskap",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Prominent floating "Kembali ke Video Utama" pill whenever viewer navigates to a recommendation
            AnimatedVisibility(
                visible = hasDriftedFromOriginal,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(bottom = 20.dp),
            ) {
                Surface(
                    onClick = { returnToOriginalVideo() },
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFFFF0000),
                    shadowElevation = 6.dp,
                    modifier = Modifier.testTag("player_back_to_original_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Kembali ke Video Utama",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }
            }

            // Native HTML5 custom fullscreen container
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
