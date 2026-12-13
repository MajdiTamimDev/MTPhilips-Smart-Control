package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.UiSkin
import com.example.ui.theme.LocalGlossyPalette
import kotlin.math.PI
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
  val isClassic = palette.uiSkin == UiSkin.CURRENT_APP
  val effectiveRadius = if (isClassic) minOf(cornerRadius, 18.dp) else cornerRadius
  val shape = RoundedCornerShape(effectiveRadius)

  val topColor =
    if (accentTint != null) lerp(palette.cardTop, accentTint, if (isClassic) 0.14f else 0.30f)
    else palette.cardTop
  val bottomColor =
    if (accentTint != null) lerp(palette.cardBottom, accentTint, if (isClassic) 0.08f else 0.15f)
    else palette.cardBottom
  val shadow = accentTint?.copy(alpha = if (isClassic) 0.25f else 0.48f) ?: palette.shadowColor

  val interactionSource = remember { MutableInteractionSource() }
  val baseModifier =
    modifier
      .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
      .shadow(
        elevation = if (isClassic) 4.dp else 11.dp,
        shape = shape,
        ambientColor = shadow,
        spotColor = shadow,
      )
      .clip(shape)
      .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
      .border(
        width = 1.dp,
        brush =
          if (isClassic) {
            Brush.verticalGradient(
              listOf(
                accentTint?.copy(alpha = 0.45f) ?: palette.rimLight,
                accentTint?.copy(alpha = 0.25f) ?: palette.rimLight.copy(alpha = 0.7f),
              ),
            )
          } else {
            Brush.linearGradient(
              colors =
                listOf(
                  palette.rimLight.copy(alpha = 0.55f),
                  palette.rimLight.copy(alpha = 0.10f),
                ),
            )
          },
        shape = shape,
      )
      .then(
        if (!isClassic) {
          Modifier.drawBehind {
            // 3D Spectral glossy top highlight sheen
            drawRoundRect(
              brush =
                Brush.verticalGradient(
                  colors = listOf(palette.topSpecular, Color.Transparent),
                  startY = 0f,
                  endY = size.height * 0.38f,
                ),
              cornerRadius = CornerRadius(effectiveRadius.toPx(), effectiveRadius.toPx()),
            )
          }
        } else {
          Modifier
        },
      )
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
  iconTint: Color = contentColor,
  active: Boolean = false,
  horizontalLayout: Boolean = false,
) {
  val palette = LocalGlossyPalette.current
  val isClassic = palette.uiSkin == UiSkin.CURRENT_APP
  val shape = RoundedCornerShape(if (isClassic) 16.dp else 24.dp)
  val interactionSource = remember { MutableInteractionSource() }

  val fillBrush =
    if (isClassic) {
      Brush.verticalGradient(listOf(gradientTop, lerp(gradientTop, gradientBottom, if (active) 0.72f else 0.45f)))
    } else {
      Brush.verticalGradient(listOf(gradientTop, gradientBottom))
    }

  val borderBrush =
    when {
      active ->
        Brush.verticalGradient(
          listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.35f)),
        )
      isClassic ->
        Brush.verticalGradient(listOf(palette.rimLight, palette.rimLight.copy(alpha = 0.6f)))
      else ->
        Brush.verticalGradient(
          listOf(Color.White.copy(alpha = 0.58f), Color.White.copy(alpha = 0.14f)),
        )
    }

  Box(
    modifier =
      modifier
        .testTag(testTagName)
        .minimumInteractiveComponentSize()
        .shadow(
          elevation = if (active) 14.dp else if (isClassic) 4.dp else 10.dp,
          shape = shape,
          ambientColor = gradientTop.copy(alpha = if (active) 0.68f else if (isClassic) 0.28f else 0.48f),
          spotColor = gradientTop.copy(alpha = if (active) 0.68f else if (isClassic) 0.28f else 0.48f),
        )
        .clip(shape)
        .background(fillBrush)
        .border(
          width = if (active) 1.6.dp else if (isClassic) 1.dp else 1.2.dp,
          brush = borderBrush,
          shape = shape,
        )
        .then(
          if (!isClassic || active) {
            Modifier.drawBehind {
              drawRect(
                brush =
                  Brush.verticalGradient(
                    colors =
                      listOf(
                        Color.White.copy(alpha = if (active) 0.36f else 0.25f),
                        Color.Transparent,
                      ),
                    startY = 0f,
                    endY = size.height * 0.48f,
                  ),
              )
            }
          } else {
            Modifier
          },
        )
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(bounded = true, color = Color.White),
          role = Role.Button,
          onClick = onClick,
        )
        .padding(horizontal = 8.dp, vertical = 8.dp),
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
          tint = iconTint,
          modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = label,
          color = contentColor,
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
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
          tint = iconTint,
          modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = label,
          color = contentColor,
          fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
          fontSize = 13.sp,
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
  onClick: (() -> Unit)? = null,
) {
  val palette = LocalGlossyPalette.current
  val transition = rememberInfiniteTransition(label = "visualizer")
  val phase by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "phase",
    )

  GlossyCard(
    modifier = modifier,
    cornerRadius = 20.dp,
    onClick = onClick,
    testTagName = "media_spectral_waveform",
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
      val barCount = 24
      val gap = size.width / (barCount * 2.1f)
      val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3.dp.toPx())
      val midY = size.height / 2f

      // Subtle center spectral horizon glow line
      drawLine(
        brush =
          Brush.horizontalGradient(
            listOf(
              palette.accentPrimary.copy(alpha = 0.15f),
              palette.themeStep2.copy(alpha = 0.40f),
              palette.accentSecondary.copy(alpha = 0.15f),
            ),
          ),
        start = Offset(0f, midY),
        end = Offset(size.width, midY),
        strokeWidth = 1.5.dp.toPx(),
      )

      for (i in 0 until barCount) {
        val ratio = i.toFloat() / (barCount - 1).coerceAtLeast(1)
        val envelope = 0.55f + 0.45f * sin(ratio * PI.toFloat())
        val wave =
          if (isActive) {
            0.22f + 0.72f * ((sin(phase + i * 0.48f) + 1f) * 0.5f) * envelope
          } else {
            0.16f + 0.24f * ((sin(i * 0.7f) + 1f) * 0.5f) * envelope
          }
        val barH = (size.height * wave).coerceAtLeast(6.dp.toPx())
        val x = i * (barWidth + gap)
        val top = midY - barH / 2f
        val barTopColor = lerp(palette.accentPrimary, palette.themeStep2, ratio)
        val barBottomColor = lerp(palette.themeStep2, palette.accentSecondary, ratio)
        drawRoundRect(
          brush = Brush.verticalGradient(listOf(barTopColor, barBottomColor)),
          topLeft = Offset(x, top),
          size = Size(barWidth, barH),
          cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
      }
    }
  }
}
