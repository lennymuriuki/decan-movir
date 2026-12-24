package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay

/**
 * Fast, non-blocking animated movie opening screen (~1.05s) that runs while cached feed loads
 * underneath. Users can tap anywhere to skip instantly.
 */
@Composable
fun CinemaSplashOverlay(
  visible: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val logoScale = remember { Animatable(0.84f) }
  val contentAlpha = remember { Animatable(0f) }

  LaunchedEffect(visible) {
    if (!visible) return@LaunchedEffect
    contentAlpha.animateTo(1f, animationSpec = tween(240, easing = FastOutSlowInEasing))
    logoScale.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
    delay(460L)
    onDismiss()
  }

  val infinite = rememberInfiniteTransition(label = "splash_glow")
  val glowScale by
    infinite.animateFloat(
      initialValue = 0.92f,
      targetValue = 1.12f,
      animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
      label = "glow_scale",
    )

  AnimatedVisibility(
    visible = visible,
    exit = fadeOut(animationSpec = tween(260)),
    modifier = modifier,
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors =
                listOf(
                  Color(0xFF07090F),
                  Color(0xFF0D111A),
                  Color(0xFF05070B),
                )
            )
          )
          .clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() },
            onClick = onDismiss,
          )
          .testTag("cinema_splash_overlay"),
    ) {
      // Ambient emerald-cyan halo behind launcher mark
      Box(
        modifier =
          Modifier.size(210.dp)
            .scale(glowScale)
            .background(
              Brush.radialGradient(
                colors =
                  listOf(
                    Color(0xFF2EE59D).copy(alpha = 0.22f),
                    Color(0xFF2D7FF9).copy(alpha = 0.12f),
                    Color.Transparent,
                  )
              ),
              shape = CircleShape,
            )
      )

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
          Modifier.alpha(contentAlpha.value)
            .scale(logoScale.value)
            .padding(horizontal = 32.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(24.dp),
          border =
            BorderStroke(
              1.5.dp,
              Brush.linearGradient(
                listOf(Color(0xFF2EE59D), Color(0xFF2D7FF9), Color(0xFFF59E0B))
              ),
            ),
          color = Color(0xFF10141F),
          shadowElevation = 18.dp,
          modifier = Modifier.size(92.dp),
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_decan_launcher),
            contentDescription = "Decan Movie",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
          text = "DECAN MOVIE",
          style =
            MaterialTheme.typography.headlineMedium.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 3.sp,
            ),
          color = Color.White,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
          text = "HD Cinema • Series • Offline",
          style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
          color = Color(0xFF2EE59D).copy(alpha = 0.9f),
        )

        Spacer(modifier = Modifier.height(22.dp))

        LinearProgressIndicator(
          color = Color(0xFF2EE59D),
          trackColor = Color(0xFF1F2633),
          modifier = Modifier.width(148.dp).height(3.dp).clip(CircleShape),
        )
      }
    }
  }
}
