package com.palan.hisaab.ui.guide

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.palan.hisaab.ui.theme.GreenReceived
import com.palan.hisaab.ui.theme.RedSpent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Small looping animations that show each idea instead of describing it. Every demo is driven by
// one clock (0..1, repeating) and works out where each piece should be from it.

@Composable
private fun rememberLoop(durationMs: Int): State<Float> {
    val transition = rememberInfiniteTransition(label = "guideLoop")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing)),
        label = "t"
    )
}

private fun seg(t: Float, a: Float, b: Float): Float = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun ease(x: Float): Float = FastOutSlowInEasing.transform(x)

@Composable
private fun DemoStage(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** A mock account / entry row, drawn the way the real ones look. */
@Composable
private fun MockRow(
    title: String,
    amount: String,
    modifier: Modifier = Modifier,
    amountColor: Color = MaterialTheme.colorScheme.onSurface,
    leading: Color = MaterialTheme.colorScheme.primary,
    pinned: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(30.dp).clip(CircleShape).background(leading.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) { Text(title.take(1), color = leading, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        Text(title, modifier = Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
        if (pinned) Icon(Icons.Filled.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp).size(14.dp))
        Spacer(Modifier.weight(1f))
        Text(amount, color = amountColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Accounts appear one by one, and Me gets pinned to the top. */
@Composable
fun AccountsDemo() {
    val t by rememberLoop(5200)
    DemoStage {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("Me", "₹0", true), Triple("Rudra", "₹1,500", false), Triple("Anjar Fashion", "₹4,200", false)).forEachIndexed { i, (name, amount, isMe) ->
                val p = ease(seg(t, 0.04f + 0.14f * i, 0.22f + 0.14f * i))
                val fadeOut = 1f - seg(t, 0.93f, 1f)
                MockRow(
                    title = name,
                    amount = amount,
                    pinned = isMe && t > 0.55f,
                    modifier = Modifier.graphicsLayer { alpha = p * fadeOut; translationY = (1f - p) * 40f }
                )
            }
        }
    }
}

/** Received → Spent toggles, an amount is typed, Save is pressed and the entry lands in the list. */
@Composable
fun EntryDemo() {
    val t by rememberLoop(6200)
    val spent = ease(seg(t, 0.2f, 0.3f))
    val typed = "₹450".take((seg(t, 0.36f, 0.56f) * 4).toInt().coerceIn(0, 4))
    val press = if (t in 0.62f..0.68f) 0.92f else 1f
    val landed = ease(seg(t, 0.72f, 0.86f))
    DemoStage {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(4.dp)
            ) {
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(lerp(GreenReceived.copy(alpha = 0.25f), Color.Transparent, spent)).padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Received", color = GreenReceived, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(lerp(Color.Transparent, RedSpent.copy(alpha = 0.25f), spent)).padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Spent", color = if (spent > 0.5f) RedSpent else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) { Text(if (typed.isEmpty()) "Amount" else typed, color = if (typed.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) }
                Box(
                    modifier = Modifier.padding(start = 8.dp).scale(press).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary).padding(horizontal = 16.dp, vertical = 10.dp)
                ) { Text("Save", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
            MockRow(
                title = "Tea",
                amount = "- ₹450",
                amountColor = RedSpent,
                leading = RedSpent,
                modifier = Modifier.graphicsLayer { alpha = landed * (1f - seg(t, 0.95f, 1f)); translationY = (1f - landed) * 24f }
            )
        }
    }
}

/** A row drags right (settle), snaps back, drags left (delete), snaps back. */
@Composable
fun SwipeDemo() {
    val t by rememberLoop(6000)
    val maxDrag = 76f
    val dragX = maxDrag * ease(seg(t, 0.08f, 0.28f)) - maxDrag * ease(seg(t, 0.38f, 0.48f)) -
        maxDrag * ease(seg(t, 0.55f, 0.75f)) + maxDrag * ease(seg(t, 0.85f, 0.95f))
    val strength = (abs(dragX) / maxDrag).coerceIn(0f, 1f)
    val toRight = dragX >= 0f
    val color = if (toRight) GreenReceived else RedSpent
    DemoStage {
        Box(modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.18f * strength))
                    .padding(horizontal = 18.dp),
                horizontalArrangement = if (toRight) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(modifier = Modifier.graphicsLayer { alpha = strength }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (toRight) Icons.Filled.Check else Icons.Filled.Delete, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                    Text(if (toRight) "  Settle" else "  Delete", color = color, fontWeight = FontWeight.Bold)
                }
            }
            MockRow(
                title = "Vegetables",
                amount = "- ₹320",
                amountColor = RedSpent,
                leading = RedSpent,
                modifier = Modifier.height(52.dp).offset(x = dragX.dp)
            )
        }
    }
}

/** A total is cut into equal shares, then each person's share is ticked off as they pay. */
@Composable
fun SplitDemo() {
    val t by rememberLoop(6500)
    val w2 = ease(seg(t, 0.1f, 0.34f)).coerceAtLeast(0.001f)
    val w3 = ease(seg(t, 0.18f, 0.42f)).coerceAtLeast(0.001f)
    val colors = listOf(MaterialTheme.colorScheme.primary, Color(0xFF29B6F6), Color(0xFF66BB6A))
    val names = listOf("Me", "Rudra", "Manish")
    val shown = seg(t, 0.4f, 0.5f)
    DemoStage {
        Column(modifier = Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Dinner  ₹900", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.weight(1f).height(38.dp).background(colors[0]))
                Box(Modifier.weight(w2).height(38.dp).background(colors[1]))
                Box(Modifier.weight(w3).height(38.dp).background(colors[2]))
            }
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = shown }, horizontalArrangement = Arrangement.SpaceEvenly) {
                names.forEachIndexed { i, name ->
                    val tick = ease(seg(t, 0.55f + 0.14f * i, 0.63f + 0.14f * i))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(name, style = MaterialTheme.typography.labelLarge)
                        Text("₹300", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = GreenReceived,
                            modifier = Modifier.padding(top = 6.dp).size(22.dp).scale(tick).graphicsLayer { alpha = tick }
                        )
                    }
                }
            }
        }
    }
}

/** A press-and-hold ring on a row selects it, and the selection actions pop into the bar. */
@Composable
fun SelectDemo() {
    val t by rememberLoop(5600)
    val ring = seg(t, 0.12f, 0.4f)
    val selected = ease(seg(t, 0.4f, 0.48f))
    val tint = MaterialTheme.colorScheme.primary
    DemoStage {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("1 selected", fontWeight = FontWeight.Bold, modifier = Modifier.graphicsLayer { alpha = selected })
                Spacer(Modifier.weight(1f))
                listOf(Icons.Filled.Share, Icons.Filled.PushPin, Icons.Filled.Delete).forEachIndexed { i, icon ->
                    val pop = ease(seg(t, 0.46f + 0.07f * i, 0.54f + 0.07f * i))
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(start = 12.dp).size(20.dp).scale(pop))
                }
            }
            listOf("Mummy" to "₹9,529", "Rudra" to "₹1,500", "papa" to "₹1,820").forEachIndexed { i, (name, amount) ->
                val isTarget = i == 1
                Box {
                    MockRow(title = name, amount = amount)
                    if (isTarget) {
                        Box(
                            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.22f * selected))
                        )
                        Icon(
                            Icons.Filled.CheckCircle, contentDescription = null, tint = tint,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 70.dp).size(18.dp).scale(selected)
                        )
                        // The finger: a ring that grows and fades while it "holds".
                        if (t in 0.12f..0.42f) {
                            Box(
                                modifier = Modifier.align(Alignment.Center)
                                    .size((24 + 36 * ring).dp)
                                    .border(2.dp, tint.copy(alpha = 1f - ring * 0.7f), CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Everything stays on the phone: a lock in the middle, your files and photos circling it. */
@Composable
fun SafeDemo() {
    val t by rememberLoop(7000)
    val pulse = 1f + 0.08f * sin(t * 2f * PI.toFloat() * 3f)
    val icons = listOf(Icons.Filled.Description, Icons.Filled.PhotoCamera, Icons.Filled.Backup)
    DemoStage {
        Box(
            modifier = Modifier.size(width = 96.dp, height = 150.dp).clip(RoundedCornerShape(22.dp))
                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp).scale(pulse))
        }
        icons.forEachIndexed { i, icon ->
            val angle = t * 2f * PI.toFloat() + i * (2f * PI.toFloat() / 3f)
            Box(
                modifier = Modifier
                    .offset(x = (cos(angle) * 96f).dp, y = (sin(angle) * 62f).dp)
                    .size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) }
        }
    }
}

/** An open entry is settled and moves from Active to Cleared. */
@Composable
fun SettleDemo() {
    val t by rememberLoop(5400)
    val moved = ease(seg(t, 0.4f, 0.55f))
    val activeLit = 1f - moved
    val inActive = 1f - ease(seg(t, 0.32f, 0.46f))
    val inCleared = ease(seg(t, 0.52f, 0.66f))
    val tick = ease(seg(t, 0.28f, 0.36f))
    DemoStage {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Active" to activeLit, "Cleared" to moved).forEach { (label, lit) ->
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f * lit))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, fontWeight = if (lit > 0.5f) FontWeight.Bold else FontWeight.Medium) }
                }
            }
            Box(modifier = Modifier.height(48.dp)) {
                MockRow(
                    title = "Rudra",
                    amount = "₹500",
                    amountColor = GreenReceived,
                    leading = GreenReceived,
                    modifier = Modifier.graphicsLayer { alpha = inActive; translationX = -moved * 24f }
                )
                MockRow(
                    title = "Rudra",
                    amount = "₹500",
                    amountColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    leading = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { alpha = inCleared * 0.7f * (1f - seg(t, 0.94f, 1f)); translationX = (1f - inCleared) * 24f }
                )
                Icon(
                    Icons.Filled.CheckCircle, contentDescription = null, tint = GreenReceived,
                    modifier = Modifier.align(Alignment.Center).size(30.dp).scale(tick).graphicsLayer { alpha = tick * (1f - seg(t, 0.4f, 0.48f)) }
                )
            }
        }
    }
}
