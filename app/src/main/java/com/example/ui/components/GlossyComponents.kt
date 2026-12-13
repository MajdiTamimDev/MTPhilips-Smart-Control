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
  horizontalLayout: Boolean = false,
) {
  val palette = LocalGlossyPalette.current
  val isClassic = palette.uiSkin == UiSkin.CURRENT_APP
  val shape = RoundedCornerShape(if (isClassic) 16.dp else 24.dp)
  val interactionSource = remember { MutableInteractionSource() }

  val fillBrush =
    if (isClassic) {
      Brush.verticalGradient(listOf(gradientTop, lerp(gradientTop, gradientBottom, 0.45f)))
    } else {
      Brush.verticalGradient(listOf(gradientTop, gradientBottom))
    }

  Box(
    modifier =
      modifier
        .testTag(testTagName)
        .minimumInteractiveComponentSize()
        .shadow(
          elevation = if (isClassic) 4.dp else 12.dp,
          shape = shape,
          ambientColor = gradientTop.copy(alpha = if (isClassic) 0.28f else 0.55f),
          spotColor = gradientTop.copy(alpha = if (isClassic) 0.28f else 0.55f),
        )
        .clip(shape)
        .background(fillBrush)
        .border(
          width = if (isClassic) 1.dp else 1.2.dp,
          brush =
            if (isClassic) {
              Brush.verticalGradient(listOf(palette.rimLight, palette.rimLight.copy(alpha = 0.6f)))
            } else {
              Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.58f), Color.White.copy(alpha = 0.14f)),
              )
            },
          shape = shape,
        )
        .then(
          if (!isClassic) {
            Modifier.drawBehind {
              drawRect(
                brush =
                  Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.45f,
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
        .padding(horizontal = 10.dp, vertical = 8.dp),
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
          tint = contentColor,
          modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(5.dp))
        Text(
          text = label,
          color = contentColor,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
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

  GlossyCard(modifier = modifier, cornerRadius = 20.dp) {
    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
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
              listOf(palette.accentPrimary, palette.accentSecondary),
            ),
          topLeft = Offset(x, top),
          size = Size(barWidth, barH),
          cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
      }
    }
  }
}
