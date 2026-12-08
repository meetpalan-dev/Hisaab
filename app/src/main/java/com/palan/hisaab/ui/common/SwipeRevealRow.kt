package com.palan.hisaab.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What shows underneath a row while it's dragged toward one side: a tinted strip with an icon and label. */
class SwipeReveal(val label: String, val icon: ImageVector, val color: Color)

/**
 * A row that can be dragged sideways to trigger an action. [leftToRight] is revealed when dragging
 * toward the right edge, [rightToLeft] toward the left; a null side can't be dragged at all.
 * Letting go past the trigger distance calls [onTrigger] (true = left-to-right) and the row always
 * springs back — the caller decides what the action does (a delete only opens a confirmation).
 * Horizontal-only, so it never fights the list's vertical scroll or the content's own tap.
 */
@Composable
fun SwipeRevealRow(
    leftToRight: SwipeReveal?,
    rightToLeft: SwipeReveal?,
    onTrigger: (leftToRight: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (leftToRight == null && rightToLeft == null) {
        Box(modifier = modifier) { content() }
        return
    }
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val triggerPx = with(density) { 88.dp.toPx() }
    val maxDragPx = with(density) { 140.dp.toPx() }
    val draggingRight by remember { derivedStateOf { offsetX.value >= 0f } }
    val revealed = if (draggingRight) leftToRight else rightToLeft

    Box(modifier = modifier.fillMaxWidth()) {
        if (revealed != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(revealed.color.copy(alpha = 0.16f))
                    .padding(horizontal = 24.dp),
                contentAlignment = if (draggingRight) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(revealed.icon, contentDescription = null, tint = revealed.color, modifier = Modifier.size(20.dp))
                    Text(revealed.label, color = revealed.color, fontWeight = FontWeight.Bold)
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val lowest = if (rightToLeft != null) -maxDragPx else 0f
                        val highest = if (leftToRight != null) maxDragPx else 0f
                        val clamped = (offsetX.value + delta).coerceIn(lowest, highest)
                        scope.launch { offsetX.snapTo(clamped) }
                    },
                    onDragStopped = {
                        val x = offsetX.value
                        when {
                            x > triggerPx && leftToRight != null -> onTrigger(true)
                            x < -triggerPx && rightToLeft != null -> onTrigger(false)
                        }
                        offsetX.animateTo(0f, animationSpec = tween(180))
                    }
                )
        ) { content() }
    }
}
