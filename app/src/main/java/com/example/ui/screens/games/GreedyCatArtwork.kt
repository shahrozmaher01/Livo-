package com.example.ui.screens.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GreedyCatFood
import com.example.data.model.GreedyCatMood
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Animated cartoon Greedy Cat character drawn smoothly in Jetpack Compose Canvas.
 */
@Composable
fun AnimatedGreedyCatCharacter(
  mood: GreedyCatMood,
  modifier: Modifier = Modifier
) {
  val inf = rememberInfiniteTransition(label = "cat_anim")
  val earWiggle by inf.animateFloat(
    initialValue = -5f,
    targetValue = 5f,
    animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "ear_wiggle"
  )
  val tailSwing by inf.animateFloat(
    initialValue = -16f,
    targetValue = 18f,
    animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "tail_swing"
  )
  val bounce by inf.animateFloat(
    initialValue = 0f,
    targetValue = when (mood) {
      GreedyCatMood.CELEBRATING -> -8f
      GreedyCatMood.EATING -> -5f
      GreedyCatMood.EXCITED -> -4f
      else -> -2f
    },
    animationSpec = infiniteRepeatable(
      tween(if (mood == GreedyCatMood.CELEBRATING) 300 else 650, easing = FastOutSlowInEasing),
      RepeatMode.Reverse
    ),
    label = "cat_bounce"
  )
  val blinkPhase by inf.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
    label = "blink"
  )
  val isBlinking = blinkPhase > 0.92f

  Canvas(
    modifier = modifier.semantics {
      contentDescription = "Animated Greedy Cat character (${mood.name.lowercase()})"
    }
  ) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f + bounce * (h / 120f)
    val unit = min(w, h)

    // Wagging striped tail behind cat
    rotate(degrees = tailSwing, pivot = Offset(cx + unit * 0.14f, cy + unit * 0.25f)) {
      val tailPath = Path().apply {
        moveTo(cx + unit * 0.14f, cy + unit * 0.25f)
        cubicTo(
          cx + unit * 0.42f, cy + unit * 0.24f,
          cx + unit * 0.46f, cy + unit * 0.02f,
          cx + unit * 0.34f, cy - unit * 0.05f
        )
      }
      drawPath(
        path = tailPath,
        color = Color(0xFFF97316),
        style = Stroke(width = unit * 0.085f, cap = StrokeCap.Round)
      )
      drawCircle(Color(0xFFFFEDD5), radius = unit * 0.042f, center = Offset(cx + unit * 0.34f, cy - unit * 0.05f))
    }

    // Chubby body & cream belly
    drawOval(
      brush = Brush.verticalGradient(listOf(Color(0xFFFB923C), Color(0xFFEA580C))),
      topLeft = Offset(cx - unit * 0.26f, cy + unit * 0.02f),
      size = Size(unit * 0.52f, unit * 0.36f)
    )
    drawOval(
      color = Color(0xFFFFF7ED),
      topLeft = Offset(cx - unit * 0.16f, cy + unit * 0.10f),
      size = Size(unit * 0.32f, unit * 0.25f)
    )

    // Ears with gentle wiggle
    rotate(earWiggle, pivot = Offset(cx - unit * 0.20f, cy - unit * 0.18f)) {
      val leftEar = Path().apply {
        moveTo(cx - unit * 0.30f, cy - unit * 0.08f)
        lineTo(cx - unit * 0.27f, cy - unit * 0.38f)
        lineTo(cx - unit * 0.07f, cy - unit * 0.23f)
        close()
      }
      drawPath(leftEar, color = Color(0xFFFB923C))
      val leftInner = Path().apply {
        moveTo(cx - unit * 0.26f, cy - unit * 0.12f)
        lineTo(cx - unit * 0.24f, cy - unit * 0.31f)
        lineTo(cx - unit * 0.12f, cy - unit * 0.21f)
        close()
      }
      drawPath(leftInner, color = Color(0xFFFDA4AF))
    }
    rotate(-earWiggle, pivot = Offset(cx + unit * 0.20f, cy - unit * 0.18f)) {
      val rightEar = Path().apply {
        moveTo(cx + unit * 0.30f, cy - unit * 0.08f)
        lineTo(cx + unit * 0.27f, cy - unit * 0.38f)
        lineTo(cx + unit * 0.07f, cy - unit * 0.23f)
        close()
      }
      drawPath(rightEar, color = Color(0xFFFB923C))
      val rightInner = Path().apply {
        moveTo(cx + unit * 0.26f, cy - unit * 0.12f)
        lineTo(cx + unit * 0.24f, cy - unit * 0.31f)
        lineTo(cx + unit * 0.12f, cy - unit * 0.21f)
        close()
      }
      drawPath(rightInner, color = Color(0xFFFDA4AF))
    }

    // Round cartoon cat head
    drawOval(
      brush = Brush.verticalGradient(listOf(Color(0xFFFDBA74), Color(0xFFF97316))),
      topLeft = Offset(cx - unit * 0.33f, cy - unit * 0.28f),
      size = Size(unit * 0.66f, unit * 0.50f)
    )
    // Cream muzzle patch
    drawOval(
      color = Color(0xFFFFFBEB),
      topLeft = Offset(cx - unit * 0.16f, cy - unit * 0.04f),
      size = Size(unit * 0.32f, unit * 0.20f)
    )

    // Forehead tabby stripes
    for (i in -1..1) {
      drawLine(
        color = Color(0xFFC2410C),
        start = Offset(cx + i * unit * 0.065f, cy - unit * 0.26f),
        end = Offset(cx + i * unit * 0.045f, cy - unit * 0.18f),
        strokeWidth = unit * 0.024f,
        cap = StrokeCap.Round
      )
    }

    // Rosy cheeks
    drawCircle(Color(0xFFF43F5E).copy(alpha = 0.38f), radius = unit * 0.055f, center = Offset(cx - unit * 0.20f, cy + unit * 0.03f))
    drawCircle(Color(0xFFF43F5E).copy(alpha = 0.38f), radius = unit * 0.055f, center = Offset(cx + unit * 0.20f, cy + unit * 0.03f))

    // Expressive eyes
    val eyeY = cy - unit * 0.06f
    val eyeOffsetX = unit * 0.135f
    when {
      mood == GreedyCatMood.CELEBRATING || mood == GreedyCatMood.EATING || isBlinking -> {
        listOf(-eyeOffsetX, eyeOffsetX).forEach { ox ->
          val arc = Path().apply {
            moveTo(cx + ox - unit * 0.055f, eyeY)
            quadraticTo(cx + ox, eyeY - unit * 0.06f, cx + ox + unit * 0.055f, eyeY)
          }
          drawPath(arc, Color(0xFF1E1B4B), style = Stroke(width = unit * 0.028f, cap = StrokeCap.Round))
        }
      }
      mood == GreedyCatMood.OOPS -> {
        listOf(-eyeOffsetX, eyeOffsetX).forEach { ox ->
          drawLine(Color(0xFF1E1B4B), Offset(cx + ox - unit * 0.04f, eyeY - unit * 0.04f), Offset(cx + ox + unit * 0.04f, eyeY + unit * 0.04f), strokeWidth = unit * 0.025f, cap = StrokeCap.Round)
          drawLine(Color(0xFF1E1B4B), Offset(cx + ox + unit * 0.04f, eyeY - unit * 0.04f), Offset(cx + ox - unit * 0.04f, eyeY + unit * 0.04f), strokeWidth = unit * 0.025f, cap = StrokeCap.Round)
        }
      }
      else -> {
        listOf(-eyeOffsetX, eyeOffsetX).forEach { ox ->
          drawCircle(Color(0xFF1E1B4B), radius = unit * 0.058f, center = Offset(cx + ox, eyeY))
          drawCircle(Color.White, radius = unit * 0.022f, center = Offset(cx + ox - unit * 0.018f, eyeY - unit * 0.020f))
          drawCircle(Color.White.copy(alpha = 0.7f), radius = unit * 0.010f, center = Offset(cx + ox + unit * 0.018f, eyeY + unit * 0.018f))
        }
      }
    }

    // Pink button nose
    val nosePath = Path().apply {
      moveTo(cx - unit * 0.032f, cy + unit * 0.01f)
      lineTo(cx + unit * 0.032f, cy + unit * 0.01f)
      lineTo(cx, cy + unit * 0.048f)
      close()
    }
    drawPath(nosePath, Color(0xFFFB7185))

    // Expressive mouth
    when (mood) {
      GreedyCatMood.EATING, GreedyCatMood.CELEBRATING, GreedyCatMood.EXCITED -> {
        drawOval(
          color = Color(0xFF9F1239),
          topLeft = Offset(cx - unit * 0.055f, cy + unit * 0.052f),
          size = Size(unit * 0.11f, unit * 0.085f)
        )
        drawOval(
          color = Color(0xFFFDA4AF),
          topLeft = Offset(cx - unit * 0.035f, cy + unit * 0.095f),
          size = Size(unit * 0.07f, unit * 0.038f)
        )
      }
      GreedyCatMood.OOPS -> {
        val frown = Path().apply {
          moveTo(cx - unit * 0.045f, cy + unit * 0.10f)
          quadraticTo(cx, cy + unit * 0.055f, cx + unit * 0.045f, cy + unit * 0.10f)
        }
        drawPath(frown, Color(0xFF7C2D12), style = Stroke(width = unit * 0.022f, cap = StrokeCap.Round))
      }
      else -> {
        val smile = Path().apply {
          moveTo(cx - unit * 0.055f, cy + unit * 0.065f)
          quadraticTo(cx - unit * 0.022f, cy + unit * 0.105f, cx, cy + unit * 0.065f)
          quadraticTo(cx + unit * 0.022f, cy + unit * 0.105f, cx + unit * 0.055f, cy + unit * 0.065f)
        }
        drawPath(smile, Color(0xFF7C2D12), style = Stroke(width = unit * 0.020f, cap = StrokeCap.Round))
      }
    }

    // Whiskers
    listOf(-1f, 1f).forEach { dir ->
      drawLine(Color(0xFF7C2D12), Offset(cx + dir * unit * 0.16f, cy + unit * 0.02f), Offset(cx + dir * unit * 0.34f, cy - unit * 0.01f), strokeWidth = unit * 0.013f, cap = StrokeCap.Round)
      drawLine(Color(0xFF7C2D12), Offset(cx + dir * unit * 0.16f, cy + unit * 0.06f), Offset(cx + dir * unit * 0.34f, cy + unit * 0.08f), strokeWidth = unit * 0.013f, cap = StrokeCap.Round)
    }

    // Cute paws on platter rim
    drawOval(Color(0xFFFFEDD5), topLeft = Offset(cx - unit * 0.22f, cy + unit * 0.24f), size = Size(unit * 0.13f, unit * 0.09f))
    drawOval(Color(0xFFFFEDD5), topLeft = Offset(cx + unit * 0.09f, cy + unit * 0.24f), size = Size(unit * 0.13f, unit * 0.09f))

    // Red collar + golden bell
    drawLine(
      color = Color(0xFFEF4444),
      start = Offset(cx - unit * 0.16f, cy + unit * 0.18f),
      end = Offset(cx + unit * 0.16f, cy + unit * 0.18f),
      strokeWidth = unit * 0.038f,
      cap = StrokeCap.Round
    )
    drawCircle(Color(0xFFFACC15), radius = unit * 0.042f, center = Offset(cx, cy + unit * 0.20f))

    // Celebration stars
    if (mood == GreedyCatMood.CELEBRATING) {
      listOf(
        Offset(cx - unit * 0.36f, cy - unit * 0.30f),
        Offset(cx + unit * 0.36f, cy - unit * 0.28f),
        Offset(cx - unit * 0.38f, cy + unit * 0.16f),
        Offset(cx + unit * 0.38f, cy + unit * 0.18f)
      ).forEach { pos ->
        drawCircle(Color(0xFFFDE047), radius = unit * 0.032f, center = pos)
      }
    }
  }
}

/**
 * Custom cartoon vector illustrations for each Greedy Cat food/fruit item.
 */
@Composable
fun CartoonFoodIllustration(
  food: GreedyCatFood,
  modifier: Modifier = Modifier
) {
  Canvas(
    modifier = modifier.semantics { contentDescription = food.displayName }
  ) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val u = min(w, h)

    when (food) {
      GreedyCatFood.STRAWBERRY -> drawStrawberry(cx, cy, u)
      GreedyCatFood.WATERMELON -> drawWatermelon(cx, cy, u)
      GreedyCatFood.BANANA -> drawBanana(cx, cy, u)
      GreedyCatFood.GRAPE -> drawGrape(cx, cy, u)
      GreedyCatFood.SUSHI_FISH -> drawFish(cx, cy, u)
      GreedyCatFood.MILK -> drawMilk(cx, cy, u)
      GreedyCatFood.BURGER -> drawBurger(cx, cy, u)
      GreedyCatFood.PIZZA -> drawPizza(cx, cy, u)
      GreedyCatFood.GOLDEN_SALAD -> drawRoyalBowl(cx, cy, u)
    }
  }
}

private fun DrawScope.drawStrawberry(cx: Float, cy: Float, u: Float) {
  val body = Path().apply {
    moveTo(cx, cy + u * 0.34f)
    cubicTo(cx - u * 0.34f, cy + u * 0.14f, cx - u * 0.32f, cy - u * 0.20f, cx, cy - u * 0.20f)
    cubicTo(cx + u * 0.32f, cy - u * 0.20f, cx + u * 0.34f, cy + u * 0.14f, cx, cy + u * 0.34f)
    close()
  }
  drawPath(body, Brush.verticalGradient(listOf(Color(0xFFFB7185), Color(0xFFE11D48))))
  // Crown leaves
  val leaf = Path().apply {
    moveTo(cx - u * 0.20f, cy - u * 0.18f)
    lineTo(cx - u * 0.06f, cy - u * 0.34f)
    lineTo(cx, cy - u * 0.22f)
    lineTo(cx + u * 0.08f, cy - u * 0.35f)
    lineTo(cx + u * 0.20f, cy - u * 0.18f)
    close()
  }
  drawPath(leaf, Color(0xFF22C55E))
  listOf(
    Offset(cx - u * 0.11f, cy - u * 0.04f),
    Offset(cx + u * 0.10f, cy - u * 0.03f),
    Offset(cx, cy + u * 0.08f),
    Offset(cx - u * 0.08f, cy + u * 0.18f),
    Offset(cx + u * 0.08f, cy + u * 0.18f)
  ).forEach { p -> drawCircle(Color(0xFFFEF08A), radius = u * 0.024f, center = p) }
}

private fun DrawScope.drawWatermelon(cx: Float, cy: Float, u: Float) {
  drawArc(
    color = Color(0xFF16A34A),
    startAngle = 15f,
    sweepAngle = 150f,
    useCenter = true,
    topLeft = Offset(cx - u * 0.38f, cy - u * 0.26f),
    size = Size(u * 0.76f, u * 0.68f)
  )
  drawArc(
    color = Color(0xFFECFDF5),
    startAngle = 18f,
    sweepAngle = 144f,
    useCenter = true,
    topLeft = Offset(cx - u * 0.33f, cy - u * 0.22f),
    size = Size(u * 0.66f, u * 0.58f)
  )
  drawArc(
    color = Color(0xFFF43F5E),
    startAngle = 20f,
    sweepAngle = 140f,
    useCenter = true,
    topLeft = Offset(cx - u * 0.29f, cy - u * 0.18f),
    size = Size(u * 0.58f, u * 0.50f)
  )
  listOf(Offset(cx - u * 0.10f, cy + u * 0.08f), Offset(cx, cy + u * 0.15f), Offset(cx + u * 0.10f, cy + u * 0.08f)).forEach {
    drawCircle(Color(0xFF1F2937), radius = u * 0.022f, center = it)
  }
}

private fun DrawScope.drawBanana(cx: Float, cy: Float, u: Float) {
  val p = Path().apply {
    moveTo(cx - u * 0.30f, cy + u * 0.10f)
    quadraticTo(cx - u * 0.02f, cy + u * 0.32f, cx + u * 0.28f, cy - u * 0.22f)
    quadraticTo(cx + u * 0.14f, cy + u * 0.08f, cx - u * 0.22f, cy + u * 0.02f)
    close()
  }
  drawPath(p, Color(0xFFFACC15))
  drawPath(p, Color(0xFFCA8A04), style = Stroke(width = u * 0.025f, join = StrokeJoin.Round))
  drawCircle(Color(0xFF78350F), radius = u * 0.032f, center = Offset(cx + u * 0.28f, cy - u * 0.22f))
}

private fun DrawScope.drawGrape(cx: Float, cy: Float, u: Float) {
  drawLine(Color(0xFF15803D), Offset(cx, cy - u * 0.34f), Offset(cx, cy - u * 0.18f), strokeWidth = u * 0.045f, cap = StrokeCap.Round)
  val berries = listOf(
    Offset(cx - u * 0.14f, cy - u * 0.10f), Offset(cx, cy - u * 0.12f), Offset(cx + u * 0.14f, cy - u * 0.10f),
    Offset(cx - u * 0.10f, cy + u * 0.04f), Offset(cx + u * 0.08f, cy + u * 0.04f),
    Offset(cx, cy + u * 0.19f)
  )
  berries.forEach { pos ->
    drawCircle(Color(0xFF7C3AED), radius = u * 0.11f, center = pos)
    drawCircle(Color(0xFFC4B5FD).copy(alpha = 0.65f), radius = u * 0.035f, center = Offset(pos.x - u * 0.03f, pos.y - u * 0.03f))
  }
}

private fun DrawScope.drawFish(cx: Float, cy: Float, u: Float) {
  val tail = Path().apply {
    moveTo(cx + u * 0.16f, cy)
    lineTo(cx + u * 0.36f, cy - u * 0.16f)
    lineTo(cx + u * 0.36f, cy + u * 0.16f)
    close()
  }
  drawPath(tail, Color(0xFF0EA5E9))
  drawOval(
    brush = Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7))),
    topLeft = Offset(cx - u * 0.32f, cy - u * 0.18f),
    size = Size(u * 0.54f, u * 0.36f)
  )
  drawCircle(Color.White, radius = u * 0.055f, center = Offset(cx - u * 0.18f, cy - u * 0.04f))
  drawCircle(Color(0xFF0F172A), radius = u * 0.026f, center = Offset(cx - u * 0.19f, cy - u * 0.04f))
}

private fun DrawScope.drawMilk(cx: Float, cy: Float, u: Float) {
  drawRoundRect(
    color = Color(0xFFF8FAFC),
    topLeft = Offset(cx - u * 0.18f, cy - u * 0.12f),
    size = Size(u * 0.36f, u * 0.44f),
    cornerRadius = CornerRadius(u * 0.08f, u * 0.08f)
  )
  drawRect(
    color = Color(0xFF38BDF8),
    topLeft = Offset(cx - u * 0.18f, cy + u * 0.05f),
    size = Size(u * 0.36f, u * 0.13f)
  )
  drawRoundRect(
    color = Color(0xFF0284C7),
    topLeft = Offset(cx - u * 0.11f, cy - u * 0.28f),
    size = Size(u * 0.22f, u * 0.12f),
    cornerRadius = CornerRadius(u * 0.04f, u * 0.04f)
  )
}

private fun DrawScope.drawBurger(cx: Float, cy: Float, u: Float) {
  drawArc(
    color = Color(0xFFF59E0B),
    startAngle = 180f,
    sweepAngle = 180f,
    useCenter = true,
    topLeft = Offset(cx - u * 0.30f, cy - u * 0.26f),
    size = Size(u * 0.60f, u * 0.34f)
  )
  drawRoundRect(Color(0xFF22C55E), topLeft = Offset(cx - u * 0.32f, cy - u * 0.05f), size = Size(u * 0.64f, u * 0.07f), cornerRadius = CornerRadius(u * 0.04f, u * 0.04f))
  drawRoundRect(Color(0xFF7C2D12), topLeft = Offset(cx - u * 0.30f, cy + u * 0.03f), size = Size(u * 0.60f, u * 0.10f), cornerRadius = CornerRadius(u * 0.05f, u * 0.05f))
  drawRoundRect(Color(0xFFD97706), topLeft = Offset(cx - u * 0.28f, cy + u * 0.14f), size = Size(u * 0.56f, u * 0.12f), cornerRadius = CornerRadius(u * 0.06f, u * 0.06f))
}

private fun DrawScope.drawPizza(cx: Float, cy: Float, u: Float) {
  val slice = Path().apply {
    moveTo(cx, cy + u * 0.34f)
    lineTo(cx - u * 0.30f, cy - u * 0.20f)
    lineTo(cx + u * 0.30f, cy - u * 0.20f)
    close()
  }
  drawPath(slice, Color(0xFFFACC15))
  drawRoundRect(Color(0xFFD97706), topLeft = Offset(cx - u * 0.32f, cy - u * 0.27f), size = Size(u * 0.64f, u * 0.10f), cornerRadius = CornerRadius(u * 0.05f, u * 0.05f))
  drawCircle(Color(0xFFEF4444), radius = u * 0.065f, center = Offset(cx - u * 0.08f, cy - u * 0.06f))
  drawCircle(Color(0xFFEF4444), radius = u * 0.060f, center = Offset(cx + u * 0.09f, cy + u * 0.01f))
  drawCircle(Color(0xFFEF4444), radius = u * 0.050f, center = Offset(cx, cy + u * 0.14f))
}

private fun DrawScope.drawRoyalBowl(cx: Float, cy: Float, u: Float) {
  drawArc(
    color = Color(0xFFEAB308),
    startAngle = 0f,
    sweepAngle = 180f,
    useCenter = true,
    topLeft = Offset(cx - u * 0.32f, cy - u * 0.06f),
    size = Size(u * 0.64f, u * 0.42f)
  )
  drawCircle(Color(0xFF22C55E), radius = u * 0.11f, center = Offset(cx - u * 0.12f, cy - u * 0.08f))
  drawCircle(Color(0xFFF43F5E), radius = u * 0.10f, center = Offset(cx + u * 0.12f, cy - u * 0.08f))
  drawCircle(Color(0xFF38BDF8), radius = u * 0.11f, center = Offset(cx, cy - u * 0.16f))
  drawCircle(Color(0xFFFEF08A), radius = u * 0.045f, center = Offset(cx, cy - u * 0.26f))
}

/**
 * Interactive radial circular Greedy Cat board with animated spotlight pointer,
 * responsive medallion touch targets (>= 52dp), and central animated cat.
 */
@Composable
fun InteractiveCircularGreedyCatBoard(
  foods: List<GreedyCatFood>,
  selectedFoods: List<GreedyCatFood>,
  targetFoods: List<GreedyCatFood>,
  mood: GreedyCatMood,
  wheelBonusMultiplier: Int,
  isInputEnabled: Boolean,
  onSelectFood: (GreedyCatFood) -> Unit,
  modifier: Modifier = Modifier
) {
  val inf = rememberInfiniteTransition(label = "wheel_glow")
  val spotlightAngle by inf.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
    label = "spotlight"
  )

  BoxWithConstraints(
    contentAlignment = Alignment.Center,
    modifier = modifier.fillMaxWidth()
  ) {
    val boardSize: Dp = minOf(maxWidth, 340.dp).coerceAtLeast(250.dp)
    val itemSize: Dp = (boardSize * 0.205f).coerceIn(52.dp, 68.dp)
    val orbitRadiusDp: Dp = (boardSize - itemSize) * 0.45f
    val centerCatSize: Dp = (boardSize * 0.38f).coerceIn(96.dp, 134.dp)

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(boardSize)
        .testTag("greedy_cat_circular_board")
    ) {
      // Vibrant cartoon platter rings & animated rotating spotlight
      Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Outer carnival wood/gold ring
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color(0xFF2D1B4E), Color(0xFF1A103C), Color(0xFF4C1D95))
          ),
          radius = radius * 0.96f,
          center = center
        )
        drawCircle(
          color = Color(0xFFF59E0B),
          radius = radius * 0.96f,
          center = center,
          style = Stroke(width = 7f)
        )

        // Rotating spotlight sweep slice
        rotate(degrees = spotlightAngle, pivot = center) {
          drawArc(
            brush = Brush.sweepGradient(
              listOf(
                Color.Transparent,
                Color(0xFFFDE047).copy(alpha = 0.24f),
                Color.Transparent
              )
            ),
            startAngle = -20f,
            sweepAngle = 40f,
            useCenter = true,
            topLeft = Offset(center.x - radius * 0.90f, center.y - radius * 0.90f),
            size = Size(radius * 1.80f, radius * 1.80f)
          )
        }

        // Festive bulbs around rim
        for (i in 0 until 18) {
          val rad = (i * 20.0) * PI / 180.0
          val bx = center.x + (radius * 0.96f) * cos(rad).toFloat()
          val by = center.y + (radius * 0.96f) * sin(rad).toFloat()
          val bulbColor = if (i % 2 == 0) Color(0xFFFDE047) else Color(0xFF22D3EE)
          drawCircle(bulbColor, radius = 5.5f, center = Offset(bx, by))
        }

        // Inner plate track
        drawCircle(
          color = Color(0xFF312E81).copy(alpha = 0.65f),
          radius = radius * 0.44f,
          center = center
        )
        drawCircle(
          color = Color(0xFFA78BFA),
          radius = radius * 0.44f,
          center = center,
          style = Stroke(width = 4f)
        )
      }

      // Radial selectable cartoon food/fruit medallions
      foods.forEachIndexed { idx, food ->
        val angleRad = ((-90.0 + (360.0 / foods.size.coerceAtLeast(1)) * idx) * PI) / 180.0
        val dx = (orbitRadiusDp.value * cos(angleRad)).dp
        val dy = (orbitRadiusDp.value * sin(angleRad)).dp

        val selectedCount = selectedFoods.count { it == food }
        val isCravingTarget = food in targetFoods
        val isHighlighted = selectedCount > 0

        val plateColor by animateColorAsState(
          targetValue = when {
            isHighlighted -> Color(food.accentColorHex)
            isCravingTarget -> Color(food.plateBgHex)
            else -> Color(0xFF1E1B4B)
          },
          label = "plate_bg_${food.id}"
        )

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .offset(x = dx, y = dy)
            .size(itemSize)
            .scale(if (isHighlighted) 1.08f else 1f)
            .clip(CircleShape)
            .background(plateColor)
            .border(
              BorderStroke(
                width = if (isHighlighted || isCravingTarget) 2.5.dp else 1.2.dp,
                color = when {
                  isHighlighted -> Color.White
                  isCravingTarget -> Color(0xFFFDE047)
                  else -> Color(0xFF6366F1).copy(alpha = 0.65f)
                }
              ),
              CircleShape
            )
            .clickable(enabled = isInputEnabled) { onSelectFood(food) }
            .testTag("greedy_cat_food_${food.id}")
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(3.dp)
          ) {
            CartoonFoodIllustration(
              food = food,
              modifier = Modifier.size(itemSize * 0.56f)
            )
            Text(
              text = food.displayName,
              color = if (isHighlighted) Color.White else if (isCravingTarget) Color(0xFF1E1B4B) else Color(0xFFE2E8F0),
              fontSize = 8.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          if (selectedCount > 0) {
            Surface(
              shape = CircleShape,
              color = Color(0xFF16A34A),
              border = BorderStroke(1.dp, Color.White),
              modifier = Modifier
                .align(Alignment.TopEnd)
                .size(18.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = if (selectedCount > 1) "$selectedCount" else "✓",
                  color = Color.White,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
            }
          }
        }
      }

      // Center animated Greedy Cat + live multiplier pill
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(centerCatSize)
      ) {
        AnimatedGreedyCatCharacter(
          mood = mood,
          modifier = Modifier.fillMaxSize()
        )
        if (wheelBonusMultiplier > 1) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFFACC15),
            border = BorderStroke(1.dp, Color(0xFF78350F)),
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .offset(y = 6.dp)
          ) {
            Text(
              text = "${wheelBonusMultiplier}× BOOST",
              color = Color(0xFF451A03),
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
          }
        }
      }
    }
  }
}
