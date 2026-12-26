package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private val banjarWaitMessages = listOf(
    "Tunggui lah setumat...",
    "Bawa beroko dlu dokumen lagi di polah...",
    "Sabar lah, lagi manggawi berkas pian...",
    "Handak tuntung sudah, hadangi sebentar...",
    "Lagi marapiakan halaman PDF pian..."
)

@Composable
fun GawiProAnimatedLogo(
    sizeDp: Int = 112,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "gawipro_logo_motion")

    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_offset"
    )

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.logo_gawipro)
    } else null

    val orbitBrush = remember {
        Brush.sweepGradient(
            colors = listOf(
                Color.Transparent,
                ElectricBlue.copy(alpha = 0.45f),
                ElectricCyan,
                Color.Transparent
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size((sizeDp + 28).dp)
    ) {
        // Rotating futuristic electric-blue halo arc
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = orbitAngle }
        ) {
            drawArc(
                brush = orbitBrush,
                startAngle = 0f,
                sweepAngle = 250f,
                useCenter = false,
                style = Stroke(width = 7f, cap = StrokeCap.Round)
            )
        }

        // Animated floating & pulsing user GawiPro logo
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp.dp)
                .graphicsLayer {
                    translationY = floatOffset
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
                .clip(CircleShape)
                .background(Color.White)
                .border(2.dp, ElectricCyan.copy(alpha = 0.7f), CircleShape)
                .padding(8.dp)
        ) {
            AsyncImage(
                model = R.drawable.logo_gawipro,
                contentDescription = "Logo GawiPro",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun GawiProBanjarLoadingContent(
    subtitleOverride: String? = null,
    modifier: Modifier = Modifier
) {
    var msgIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2100L)
            msgIndex = (msgIndex + 1) % banjarWaitMessages.size
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(24.dp)
    ) {
        GawiProAnimatedLogo(sizeDp = 108)

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "GawiPro",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            text = "Smart Document. Easy Editing.",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan
        )

        Spacer(modifier = Modifier.height(14.dp))

        AnimatedContent(
            targetState = subtitleOverride ?: banjarWaitMessages[msgIndex],
            transitionSpec = {
                (fadeIn(tween(350)) + slideInVertically { it / 3 }) togetherWith
                    (fadeOut(tween(250)) + slideOutVertically { -it / 3 })
            },
            label = "banjar_wait_text"
        ) { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
fun GawiProLoadingOverlay(
    visible: Boolean,
    subtitleOverride: String? = null,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(NavyAbyss.copy(alpha = 0.88f))
    ) {
        Surface(
            color = NavyElevated,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .padding(24.dp)
                .border(1.dp, ElectricBlue.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
        ) {
            GawiProBanjarLoadingContent(
                subtitleOverride = subtitleOverride,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
fun GawiProSplashScreen(
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0E1D3B),
                        NavyAbyss
                    )
                )
            )
    ) {
        GawiProBanjarLoadingContent()
    }
}
