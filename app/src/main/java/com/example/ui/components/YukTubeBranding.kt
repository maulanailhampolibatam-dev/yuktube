package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.YukCrimsonDark

private val YouTubeBrandRed = Color(0xFFFF0000)

@Composable
fun YukTubeBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_yuktube_icon)
    } else {
        null
    }

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(size * 0.28f),
        color = Color.White,
        border = BorderStroke(0.5.dp, Color(0xFFE5E7EB)),
    ) {
        AsyncImage(
            model = R.drawable.img_yuktube_icon,
            contentDescription = "Logo YukTube",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun YukTubeWordmark(
    modifier: Modifier = Modifier,
    darkMode: Boolean = false,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        YukTubeBrandMark(size = 36.dp)
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = if (darkMode) Color.White else MaterialTheme.colorScheme.onBackground)) {
                    append("Yuk")
                }
                withStyle(SpanStyle(color = YouTubeBrandRed)) {
                    append("Tube")
                }
            },
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            letterSpacing = (-0.5).sp,
        )
    }
}

@Composable
fun VaultShieldBadge(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(
                Brush.linearGradient(
                    colors = listOf(MaterialTheme.colorScheme.primary, YukCrimsonDark),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.56f),
        )
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(size * 0.24f),
        )
    }
}

@Composable
fun CopyrightFooter(
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    Text(
        text = if (compact) stringResource(R.string.copyright_compact) else stringResource(R.string.copyright_notice),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}
