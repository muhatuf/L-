package io.github.muhatuf.lhgo.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.explore.BackBar
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Manche

/*
 * The app guide (Pratique → Guide): the tour again, and "I want to…": what
 * people come for, each with where it is and a tap to go there.
 */

/**
 * Where a task leads: a tab ("now", "move", "discover", "essentials"), a tab
 * of Sortir ("explore:0" agenda, ":1" walks, ":2" locals) or a page ("tides",
 * "evening", "escale", "postcard", "map", "map:1950").
 */
private class Task(val emoji: String, val what: String, val how: String, val go: String)

private class Group(val tab: Int, val name: String, val tasks: List<Task>)

@Composable
private fun groups(): List<Group> = listOf(
    Group(0, t("Maintenant", "Now"), listOf(
        Task("🌧️", t("…savoir s'il va pleuvoir", "…know if it's going to rain"),
            t("Sous la météo : la pluie des deux prochaines heures, quart d'heure par quart d'heure.",
              "Under the weather: rain over the next two hours, quarter by quarter."), "now"),
        Task("🌊", t("…voir les marées", "…check the tides"),
            t("Touchez la carte des marées : la courbe du jour et la tenue du plein.",
              "Tap the tides card: the day's curve and Le Havre's long high water."), "tides"),
        Task("🌙", t("…une idée pour ce soir", "…find something for tonight"),
            t("Les sorties du soir et les restos ouverts, sur une seule page.",
              "Tonight's events and the restaurants still open, on one page."), "evening"),
        Task("📮", t("…envoyer une carte postale", "…send a postcard"),
            t("Votre photo devient une carte postale : votre mot au dos, la météo et la marée du jour sur le cachet.",
              "Your photo becomes a postcard: your words on the back, the day's weather and tide on the postmark."), "postcard"),
    )),
    Group(1, t("Bouger", "Move"), listOf(
        Task("🚌", t("…prendre le bus ou le tram", "…catch a bus or tram"),
            t("Les prochains passages autour de vous, en temps réel. Touchez ☆ pour garder un arrêt.",
              "The next departures around you, in real time. Tap ☆ to keep a stop."), "move"),
        Task("🗺️", t("…voir les bus sur la carte", "…see the buses on a map"),
            t("La carte en direct : les bus et trams qui roulent, et les arrêts.",
              "The live map: buses and trams on the move, and the stops."), "map"),
        Task("⛽", t("…me garer ou faire le plein", "…park or fill up"),
            t("Plus bas dans Bouger : parkings, bornes de recharge et carburant le moins cher.",
              "Further down Move: car parks, chargers and the cheapest fuel."), "move"),
    )),
    Group(2, t("Découvrir", "Discover"), listOf(
        Task("🍽️", t("…trouver un resto, un bar, un musée", "…find a restaurant, a bar, a museum"),
            t("Cherchez par nom ou par envie, et filtrez ce qui est ouvert.",
              "Search by name or by mood, and filter what's open."), "discover"),
    )),
    Group(3, t("Sortir", "Go out"), listOf(
        Task("🎭", t("…savoir ce qui se passe", "…see what's on"),
            t("L'agenda : concerts, expos, festivals. Un geste pour l'ajouter à votre agenda.",
              "The agenda: concerts, exhibitions, festivals. One tap adds one to your calendar."), "explore:0"),
        Task("🎧", t("…faire une visite audio", "…take an audio tour"),
            t("Balades → Visites audio. Lancez-la et marchez : chaque histoire démarre à votre arrivée, même sans connexion.",
              "Walks → Audio tours. Start it and walk: each story begins as you arrive, even offline."), "explore:1"),
        Task("🕰️", t("…voir Le Havre d'autrefois", "…see Le Havre in the past"),
            t("Sur la carte, touchez « 1950 ». Pendant les visites audio, touchez la photo « Autrefois », puis « Refaire la photo » pour la comparer à la vôtre.",
              "On the map, tap \"1950\". During the audio tours, tap the \"Back then\" picture, then \"Retake it today\" to compare it with yours."), "map:1950"),
        Task("🚢", t("…profiter d'une escale", "…make the most of a cruise stop"),
            t("Le Mode Escale vous fait un programme selon votre heure de retour à bord.",
              "Port of Call mode plans your day around your all-aboard time."), "escale"),
        Task("📷", t("…partager une photo du Havre", "…share a photo of Le Havre"),
            t("Havrais : publiez une photo ou une histoire (compte gratuit).",
              "Locals: post a photo or a story (free account)."), "explore:2"),
    )),
    Group(4, t("Pratique", "Essentials"), listOf(
        Task("🆘", t("…appeler les secours", "…call for help"),
            t("15, 17, 18 et 112 en un geste, et le défibrillateur le plus proche.",
              "15, 17, 18 and 112 in one tap, and the nearest defibrillator."), "essentials"),
        Task("📴", t("…utiliser l'app sans connexion", "…use the app offline"),
            t("Hors ligne : gardez la carte sur le téléphone (22 Mo). Les visites audio marchent déjà sans réseau.",
              "Offline: keep the map on your phone (22 MB). The audio tours already work with no signal."), "essentials"),
        Task("🌐", t("…changer de langue", "…change the language"),
            t("Langue : français ou anglais, en un geste.", "Language: French or English, in one tap."), "essentials"),
    )),
)

/** Where the list was, so that coming back from a task finds it there. */
private var kept = 0 to 0

/** The guide: [onTour] plays the tour again, [onGo] goes where a task leads (see [Task.go]). */
@Composable
fun GuideScreen(bottomPadding: PaddingValues, onBack: () -> Unit, onTour: () -> Unit, onGo: (String) -> Unit) {
    val groups = groups()
    val list = rememberLazyListState(kept.first, kept.second)
    DisposableEffect(list) { onDispose { kept = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset } }
    Column(Modifier.fillMaxSize()) {
        BackBar(t("Guide de l'app", "App guide"), onBack)
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(Manche, Color(0xFF1D6FA3))))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(t("Nouveau ici ?", "New here?"), color = Color.White,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(t("La visite guidée montre les cinq onglets en 30 secondes.",
                           "The guided tour shows you the five tabs in 30 seconds."),
                        color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onTour, colors = ButtonDefaults.buttonColors(containerColor = Escale, contentColor = Color.White)) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(t("Revoir la visite", "Take the tour"))
                    }
                }
            }
            item {
                Text(t("Je veux…", "I want to…"), style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
            }
            groups.forEach { g ->
                item(key = "g${g.tab}") {
                    val (_, icon, colour) = GuideTabs[g.tab]
                    Row(Modifier.padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconDot(icon, colour, size = 28.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                items(g.tasks, key = { "${g.tab}:${it.what}" }) { task ->
                    LCard(onClick = { onGo(task.go) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(task.emoji, fontSize = 24.sp, modifier = Modifier.widthIn(min = 36.dp))
                            Column(Modifier.weight(1f)) {
                                Text(task.what, style = MaterialTheme.typography.titleSmall)
                                Text(task.how, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
