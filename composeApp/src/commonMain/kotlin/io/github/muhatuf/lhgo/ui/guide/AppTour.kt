package io.github.muhatuf.lhgo.ui.guide

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.platform.PlatformBackHandler
import io.github.muhatuf.lhgo.ui.components.CappedFontScale
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.theme.Bad
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.ui.theme.Warn
import kotlin.math.abs

/*
 * The first-launch tour. The app dims and a light glides from tab to tab,
 * each tab opening behind it, with a few words on what it holds. It starts
 * with a welcome (and the choice of language) and ends on the guide's button
 * in Pratique, where "I want to…" waits (GuideScreen.kt). Shown once; the
 * guide plays it again.
 */

/** Whether the tour has been seen, or skipped, on this phone. */
object AppGuide {
    private const val FILE = "guide"
    fun seen(): Boolean = LocalStore.read(FILE) == "seen"
    fun markSeen() = LocalStore.write(FILE, "seen")
}

/** Where the things the tour points at are on screen, by name ("tab:now"…, "guide"). */
object TourTargets {
    internal val bounds = mutableStateMapOf<String, Rect>()
}

/** A modifier telling the tour where this element is, under the name [key]. */
@Composable
fun tourTarget(key: String): Modifier {
    DisposableEffect(key) { onDispose { TourTargets.bounds.remove(key) } }
    return remember(key) {
        Modifier.onGloballyPositioned { c ->
            val r = c.boundsInRoot()
            if (TourTargets.bounds[key] != r) TourTargets.bounds[key] = r
        }
    }
}

/** The tabs, in order: the tour's name for each, its icon and colour. */
internal val GuideTabs = listOf(
    Triple("now", Icons.Rounded.WbSunny, Warn),
    Triple("move", Icons.Rounded.DirectionsBus, Manche),
    Triple("discover", Icons.Rounded.TravelExplore, Good),
    Triple("explore", Icons.Rounded.Explore, Escale),
    Triple("essentials", Icons.Rounded.HealthAndSafety, Bad),
)

private class Step(
    /** What it points at ([TourTargets]); null: a card in the middle. */
    val target: String?,
    /** The tab open behind it. */
    val tab: String,
    val icon: ImageVector,
    val colour: Color,
    val title: String,
    val text: String,
    val tip: String? = null,
)

@Composable
private fun steps(): List<Step> {
    fun tab(i: Int, title: String, text: String, tip: String? = null): Step {
        val (name, icon, colour) = GuideTabs[i]
        return Step("tab:$name", name, icon, colour, title, text, tip)
    }
    return listOf(
        Step(null, "now", Icons.Rounded.WbSunny, Manche,
            t("Bienvenue au Havre !", "Welcome to Le Havre!"),
            t("LH GO, c'est la ville dans votre poche : météo et mer, bus en direct, sorties, visites audio et l'essentiel. On fait le tour en 30 secondes ?",
              "LH GO puts the city in your pocket: weather and sea, live buses, things to do, audio tours and the essentials. Shall we take a 30-second tour?")),
        tab(0, t("Maintenant", "Now"),
            t("La ville en ce moment : la météo heure par heure, la pluie qui arrive, la mer, les marées et ce qui se passe aujourd'hui.",
              "The city right now: hourly weather, rain on its way, the sea, the tides and what's on today."),
            t("Touchez une carte pour voir le détail.", "Tap any card for more.")),
        tab(1, t("Bouger", "Move"),
            t("Vos prochains bus et trams en temps réel, la carte en direct, les vélos et trottinettes, les parkings et le carburant le moins cher.",
              "Your next buses and trams in real time, the live map, bikes and scooters, car parks and the cheapest fuel."),
            t("Touchez ☆ sur un arrêt : ses horaires vous attendront sur Maintenant.", "Tap ☆ on a stop: its times will wait for you on Now.")),
        tab(2, t("Découvrir", "Discover"),
            t("Musées, restos, bars, hôtels, boutiques : cherchez par nom ou par envie, voyez ce qui est ouvert, et tout sur la carte.",
              "Museums, restaurants, bars, hotels, shops: search by name or by mood, see what's open, and find it all on the map.")),
        tab(3, t("Sortir", "Go out"),
            t("L'agenda des concerts, expos et festivals, les balades du patrimoine et les visites audio : chaque histoire se lance à votre arrivée, même sans connexion.",
              "Concerts, exhibitions and festivals, heritage walks and audio tours: each story starts as you arrive, even offline."),
            t("En croisière ? Le Mode Escale vous prépare la journée.", "On a cruise? Port of Call mode plans your day.")),
        tab(4, t("Pratique", "Essentials"),
            t("Les urgences en un geste, le défibrillateur ou les toilettes les plus proches, la carte hors ligne, les alertes et la langue.",
              "Emergency numbers in one tap, the nearest defibrillator or toilets, the offline map, alerts and the language.")),
        Step("guide", "essentials", Icons.AutoMirrored.Rounded.MenuBook, Manche,
            t("Bonne visite !", "Enjoy Le Havre!"),
            t("Une question plus tard ? Le guide est ici : « Je veux… » vous mène droit à ce que vous cherchez.",
              "A question later? The guide is right here: \"I want to…\" takes you straight to what you need.")),
    )
}

/**
 * The tour, over the whole app. [onShow] opens a tab ("now", "move"…) behind it;
 * [onGuide] closes it and opens the guide; [onDone] closes it.
 */
@Composable
fun AppTour(
    french: Boolean,
    onLanguage: (Boolean) -> Unit,
    onShow: (String) -> Unit,
    onGuide: () -> Unit,
    onDone: () -> Unit,
) {
    val steps = steps()
    var at by remember { mutableIntStateOf(0) }
    LaunchedEffect(at) { onShow(steps[at].tab) }
    val next: () -> Unit = { if (at < steps.lastIndex) at++ else onDone() }
    PlatformBackHandler(enabled = true, onBack = onDone)

    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val margin = with(density) { 5.dp.toPx() }
        val gap = with(density) { 16.dp.toPx() }
        fun place(step: Step): Rect? = step.target?.let { TourTargets.bounds[it] }?.translate(-origin)?.inflate(margin)

        // The light: on the step's target, or shrunk to nothing in the middle.
        val hole = animateRectAsState(
            place(steps[at]) ?: Rect(Offset(w / 2, h / 2), 0f),
            spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "hole",
        )
        val glow = rememberInfiniteTransition(label = "glow")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "glow")
        val onTarget by rememberUpdatedState(next)
        Canvas(
            Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                // Nothing reaches the app underneath; a tap on the lit tab moves on.
                .pointerInput(Unit) { detectTapGestures { p -> if (hole.value.contains(p)) onTarget() } },
        ) {
            drawRect(Scrim)
            val r = hole.value
            if (r.width > 1f) {
                val corner = 22.dp.toPx()
                drawRoundRect(Color.Black, r.topLeft, r.size, CornerRadius(corner), blendMode = BlendMode.Clear)
                val g = glow.value
                val grow = g * 14.dp.toPx()
                drawRoundRect(
                    Escale.copy(alpha = (1f - g) * 0.9f), Offset(r.left - grow, r.top - grow),
                    Size(r.width + 2 * grow, r.height + 2 * grow), CornerRadius(corner + grow), style = Stroke(3.dp.toPx()),
                )
                drawRoundRect(Color.White, r.topLeft, r.size, CornerRadius(corner), style = Stroke(2.dp.toPx()))
            }
        }

        // The words: above the light when it is low on the screen, below it when high,
        // in the middle when there is none.
        AnimatedContent(
            at, Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(240, delayMillis = 140)) togetherWith fadeOut(tween(120)) },
            label = "card",
        ) { i ->
            val step = steps[i]
            val r = place(step)
            val card = MaterialTheme.colorScheme.surface
            Box(Modifier.fillMaxSize()) {
                val above = r != null && r.center.y > h / 2
                val maxCard = with(density) { 480.dp.toPx() }
                val cardWidth = minOf(w - with(density) { 32.dp.toPx() }, maxCard)
                if (r != null) Canvas(Modifier.fillMaxSize()) {
                    // A little arrow from the card towards the light, kept off the card's round corners.
                    val left = (w - cardWidth) / 2 + 30.dp.toPx()
                    val right = (w + cardWidth) / 2 - 30.dp.toPx()
                    val x = r.center.x.coerceIn(left, right)
                    if (abs(x - r.center.x) < 48.dp.toPx()) {
                        val edge = if (above) r.top - gap else r.bottom + gap
                        val tip = if (above) edge + 11.dp.toPx() else edge - 11.dp.toPx()
                        val half = 11.dp.toPx()
                        drawPath(Path().apply { moveTo(x - half, edge); lineTo(x + half, edge); lineTo(x, tip); close() }, card)
                    }
                }
                val where = when {
                    r == null -> Modifier.align(Alignment.Center)
                    above -> Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (h - r.top + gap).toDp() })
                    else -> Modifier.align(Alignment.TopCenter).padding(top = with(density) { (r.bottom + gap).toDp() })
                }
                TourCard(
                    step, i, steps.size, french, onLanguage,
                    onNext = next, onSkip = onDone, onGuide = onGuide,
                    modifier = where.padding(horizontal = 16.dp).widthIn(max = 480.dp).fillMaxWidth(),
                )
            }
        }
    }
}

private val Scrim = Color(0xFF07131D).copy(alpha = 0.74f)

@Composable
private fun TourCard(
    step: Step, i: Int, count: Int, french: Boolean, onLanguage: (Boolean) -> Unit,
    onNext: () -> Unit, onSkip: () -> Unit, onGuide: () -> Unit, modifier: Modifier,
) {
    val first = i == 0
    val last = i == count - 1
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp) {
        CappedFontScale(1.3f) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (first) Welcome()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!first) {
                        IconDot(step.icon, step.colour, size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                    }
                    Column {
                        if (!first && !last) Text(
                            "$i / ${count - 2}", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
                Text(step.text, style = MaterialTheme.typography.bodyLarge)
                step.tip?.let { tip ->
                    Row {
                        Text("💡", modifier = Modifier.padding(end = 6.dp))
                        Text(tip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (first) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(french, { onLanguage(true) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Français") }
                    SegmentedButton(!french, { onLanguage(false) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("English") }
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (last) TextButton(onClick = onGuide) { Text(t("Ouvrir le guide", "Open the guide")) }
                    else TextButton(onClick = onSkip) { Text(t("Passer", "Skip")) }
                    Spacer(Modifier.weight(1f))
                    if (!first && !last) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            repeat(count - 2) { k ->
                                val on = k == i - 1
                                Box(Modifier.size(if (on) 8.dp else 6.dp).clip(CircleShape)
                                    .background(if (on) step.colour else MaterialTheme.colorScheme.outlineVariant))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Button(
                        onClick = onNext,
                        colors = ButtonDefaults.buttonColors(containerColor = if (first || last) Escale else step.colour, contentColor = Color.White),
                    ) {
                        Text(when {
                            first -> t("C'est parti", "Let's go")
                            last -> t("Terminer", "Done")
                            else -> t("Suivant", "Next")
                        })
                    }
                }
            }
        }
    }
}

/** The welcome's picture: the name, and the five tabs the tour will visit. */
@Composable
private fun Welcome() {
    Box(
        Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Manche, Color(0xFF1D6FA3)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "LH GO", color = Color.White,
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 50.sp, lineHeight = 50.sp, letterSpacing = 1.sp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GuideTabs.forEach { (_, icon, colour) ->
                    Box(Modifier.size(30.dp).clip(CircleShape).background(colour), contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(17.dp), tint = Color.White)
                    }
                }
            }
        }
    }
}
