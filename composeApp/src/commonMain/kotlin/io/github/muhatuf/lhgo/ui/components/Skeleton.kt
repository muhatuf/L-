package io.github.muhatuf.lhgo.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.i18n.t

// Grey stand-ins shaped like what is loading, so a screen has its layout at
// once and nothing jumps when the data lands. They pulse gently, all in step.

private val LocalPulse = compositionLocalOf<State<Float>?> { null }

/** Everything inside pulses together and reads as "Loading" to a screen reader. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "skeleton")
        .animateFloat(1f, 0.45f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "pulse")
    val label = t("Chargement…", "Loading…")
    Box(modifier.semantics(mergeDescendants = true) { contentDescription = label }) {
        CompositionLocalProvider(LocalPulse provides pulse, content = content)
    }
}

/** One grey block. */
@Composable
fun Bone(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp),
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val pulse = LocalPulse.current
    Box(modifier.graphicsLayer { alpha = pulse?.value ?: 1f }.clip(shape).background(color))
}

/** A text line's worth of grey. */
@Composable
fun BoneLine(fraction: Float, height: Dp = 12.dp) = Bone(Modifier.fillMaxWidth(fraction).height(height))

/** A list row: a round icon, a title and a subtitle. */
@Composable
fun BoneRow(titleWidth: Float = 0.6f) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Bone(Modifier.size(38.dp), CircleShape)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            BoneLine(titleWidth, 14.dp)
            BoneLine(titleWidth * 0.6f, 10.dp)
        }
    }
}

/** A card of list rows: the stand-in for any list. */
@Composable
fun ListSkeleton(rows: Int = 4, modifier: Modifier = Modifier) {
    Skeleton(modifier) {
        LCard {
            repeat(rows) { i -> BoneRow(titleWidth = listOf(0.62f, 0.48f, 0.7f, 0.55f)[i % 4]) }
        }
    }
}

/** Departures: a station name, then a few rows of line badge, destination and minutes. */
@Composable
fun DeparturesSkeleton(cards: Int = 2) {
    Skeleton {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(cards) {
                LCard {
                    BoneLine(0.45f, 18.dp)
                    Spacer(Modifier.height(8.dp))
                    repeat(3) { DepartureBones() }
                }
            }
        }
    }
}

/** One departure row's worth of grey, also used inside a favourite stop's card. */
@Composable
fun DepartureBones() {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Bone(Modifier.width(34.dp).height(26.dp), RoundedCornerShape(7.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) { BoneLine(0.7f, 14.dp) }
        Spacer(Modifier.width(12.dp))
        Bone(Modifier.width(44.dp).height(20.dp))
    }
}
