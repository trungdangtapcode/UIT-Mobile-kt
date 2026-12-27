package vn.edu.uit.mobile.designsystem

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Move the indicator in the draw phase. The actual hit targets and selected semantics never move. */
@Composable
fun Modifier.selectionBar(index: Int, count: Int, top: Boolean = false): Modifier {
    val color = MaterialTheme.colorScheme.primary
    val position = animateFloatAsState(index.toFloat(), tween(180, easing = FastOutSlowInEasing), label = "Selected item")
    return drawWithContent {
        drawContent()
        val slot = size.width / count
        val bar = if (top) 28.dp.toPx() else slot * .7f
        val height = if (top) 3.dp.toPx() else 2.dp.toPx()
        val center = (position.value + .5f) * slot
        val x = if (layoutDirection == LayoutDirection.Ltr) center else size.width - center
        drawRect(color, Offset(x - bar / 2, if (top) 0f else size.height - height), Size(bar, height))
    }
}

/** Seven equal cells with the same gap as the day row. Keep text readable while the frame moves. */
@Composable
fun Modifier.daySelection(index: Int): Modifier {
    val color = MaterialTheme.colorScheme.primary
    val position = animateFloatAsState(index.toFloat(), tween(160, easing = FastOutSlowInEasing), label = "Schedule date")
    return drawWithCache {
        val gap = 4.dp.roundToPx().toFloat()
        val stride = (size.width + gap) / 7f
        val cell = TechnicalShapes.Control.createOutline(Size((stride - gap).coerceAtLeast(0f), size.height), layoutDirection, this)
        val border = Stroke(width = 1.dp.toPx())
        onDrawBehind {
            val slot = if (layoutDirection == LayoutDirection.Ltr) position.value else 6f - position.value
            translate(left = slot * stride) {
                drawOutline(cell, color.copy(alpha = .13f))
                val arrival = (1f - abs(position.value - index) * 2f).coerceIn(0f, 1f)
                drawOutline(cell, color.copy(alpha = arrival), style = border)
            }
        }
    }
}

/**
 * Animate the new content only. A second lazy list would keep old actions, image
 * requests and accessibility nodes alive until the outgoing transition finishes.
 */
@Composable
fun <T> rememberPaneMotion(target: T, vertical: Boolean = false, direction: (T, T) -> Int): Modifier {
    var previous by remember { mutableStateOf(target) }
    val offset = remember(target) {
        val start = if (previous == target || !ValueAnimator.areAnimatorsEnabled()) 0 else direction(previous, target)
        Animatable(start.toFloat())
    }
    SideEffect { previous = target }
    LaunchedEffect(offset) {
        if (offset.value != 0f) offset.animateTo(0f, tween(180, easing = LinearOutSlowInEasing))
    }
    val layoutDirection = LocalLayoutDirection.current
    return Modifier.graphicsLayer {
        if (vertical) {
            translationY = 8.dp.toPx() * offset.value
        } else {
            translationX = 12.dp.toPx() * offset.value * if (layoutDirection == LayoutDirection.Ltr) 1 else -1
        }
        alpha = 1f - .25f * abs(offset.value)
    }
}
