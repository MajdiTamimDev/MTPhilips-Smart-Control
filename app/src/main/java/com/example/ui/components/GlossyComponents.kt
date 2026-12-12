package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalGlossyPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GlossyCard(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 22.dp,
  accentTint: Color? = null,
  onClick: (() -> Unit)? = null,
  testTagName: String? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(cornerRadius)
  val topColor =
    if (accentTint != null) lerp(palette.cardTop, accentTint, 0.28f) else palette.cardTop
  val bottomColor =
    if (accentTint != null) lerp(palette.cardBottom, accentTint, 0.14f) else palette.cardBottom
  val shadow = accentTint?.copy(alpha = 0.45f) ?: palette.shadowColor

  val interactionSource = remember { MutableInteractionSource() }
  val baseModifier =
    modifier
      .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
      .shadow(
        elevation = 10.dp,
        shape = shape,
        ambientColor = shadow,
        spotColor = shadow,
      )
      .clip(shape)
      .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
      .border(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            colors =
              listOf(
                palette.rimLight.copy(alpha = 0.45f),
                palette.rimLight.copy(alpha = 0.08f),
              ),
          ),
        shape = shape,
      )
      .drawBehind {
        // Subtle 3D glossy top highlight sheen
        drawRoundRect(
          brush =
            Brush.verticalGradient(
              colors = listOf(palette.topSpecular, Color.Transparent),
              startY = 0f,
              endY = size.height * 0.36f,
            ),
          cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
        )
      }
      .then(
        if (onClick != null) {
          Modifier.minimumInteractiveComponentSize().clickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true),
            role = Role.Button,
            onClick = onClick,
          )
        } else {
          Modifier
        },
      )

  Box(modifier = baseModifier, content = content)
}

@Composable
fun GlossyBigButton(
  label: String,
  icon: ImageVector,
  gradientTop: Color,
  gradientBottom: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTagName: String,
  contentColor: Color = Color.White,
  horizontalLayout: Boolean = false,
) {
  val shape = RoundedCornerShape(24.dp)
  val interactionSource = remember { MutableInteractionSource() }
  Box(
    modifier =
      modifier
        .testTag(testTagName)
        .minimumInteractiveComponentSize()
        .shadow(
          elevation = 12.dp,
          shape = shape,
          ambientColor = gradientTop.copy(alpha = 0.55f),
          spotColor = gradientTop.copy(alpha = 0.55f),
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(gradientTop, gradientBottom)))
        .border(
          width = 1.2.dp,
          brush =
            Brush.verticalGradient(
              listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.12f)),
            ),
          shape = shape,
        )
        .drawBehind {
          drawRect(
            brush =
              Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = size.height * 0.45f,
              ),
          )
        }
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(bounded = true, color = Color.White),
          role = Role.Button,
          onClick = onClick,
        )
        .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (horizontalLayout) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = contentColor,
          modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = label,
          color = contentColor,
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    } else {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = contentColor,
          modifier = Modifier.size(32.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = label,
          color = contentColor,
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun CarDialGauge(
  label: String,
  percent: Int?,
  isCharging: Boolean,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val isLow = percent != null && percent <= 20
  val activeColor =
    when {
      isLow -> palette.danger
      isCharging -> palette.success
      else -> palette.accentSecondary
    }
  val targetFraction = (percent?.coerceIn(0, 100) ?: 0) / 100f
  val animatedFraction by
    animateFloatAsState(
      targetValue = targetFraction,
      animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
      label = "dialSweep",
    )

  GlossyCard(
    modifier = modifier,
    cornerRadius = 22.dp,
    accentTint = if (isLow) palette.danger else null,
  ) {
    Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val diameter = minOf(size.width, size.height) * 0.84f
        val strokePx = (diameter * 0.11f).coerceAtLeast(6.dp.toPx())
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f + 2.dp.toPx())
        val arcSize = Size(diameter, diameter)

        // Track arc (240 degrees car-speedometer style)
        drawArc(
          color = palette.gaugeTrack,
          startAngle = 150f,
          sweepAngle = 240f,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )

        // Tick marks
        val radius = diameter / 2f
        val center = Offset(topLeft.x + radius, topLeft.y + radius)
        for (i in 0..8) {
          val angleDeg = 150f + (240f / 8f) * i
          val rad = angleDeg * (PI / 180.0)
          val innerR = radius - strokePx * 0.95f
          val outerR = radius - strokePx * 0.55f
          drawLine(
            color = palette.textSecondary.copy(alpha = 0.35f),
            start =
              Offset(
                center.x + (innerR * cos(rad)).toFloat(),
                center.y + (innerR * sin(rad)).toFloat(),
              ),
            end =
              Offset(
                center.x + (outerR * cos(rad)).toFloat(),
                center.y + (outerR * sin(rad)).toFloat(),
              ),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
          )
        }

        // Active sweep arc
        if (percent != null && animatedFraction > 0f) {
          val sweep = 240f * animatedFraction
          drawArc(
            brush =
              Brush.sweepGradient(
                colors = listOf(palette.accentPrimary, activeColor, activeColor),
                center = center,
              ),
            startAngle = 150f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
          )
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        if (isCharging) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = label,
            tint = palette.success,
            modifier = Modifier.size(16.dp),
          )
        }
        Text(
          text = if (percent != null) "$percent%" else "--%",
          color = if (isLow) palette.danger else palette.textPrimary,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 18.sp,
          maxLines = 1,
        )
        Text(
          text = label,
          color = palette.textSecondary,
          fontWeight = FontWeight.SemiBold,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun AnimatedAudioVisualizer(
  isActive: Boolean,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val transition = rememberInfiniteTransition(label = "visualizer")
  val phase by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "phase",
    )

  GlossyCard(modifier = modifier, cornerRadius = 22.dp) {
    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
      val barCount = 18
      val gap = size.width / (barCount * 2f)
      val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3.dp.toPx())
      val midY = size.height / 2f

      for (i in 0 until barCount) {
        val norm =
          if (isActive) {
            0.28f + 0.65f * ((sin(phase + i * 0.55f) + 1f) * 0.5f)
          } else {
            0.20f + 0.15f * ((sin(i * 0.8f) + 1f) * 0.5f)
          }
        val barH = size.height * norm
        val x = i * (barWidth + gap)
        val top = midY - barH / 2f
        drawRoundRect(
          brush =
            Brush.verticalGradient(
              listOf(palette.accentSecondary, palette.accentPrimary),
            ),
          topLeft = Offset(x, top),
          size = Size(barWidth, barH),
          cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
      }
    }
  }
}
