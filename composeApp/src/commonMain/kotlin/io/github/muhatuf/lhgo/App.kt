package io.github.muhatuf.lhgo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.Trail
import io.github.muhatuf.lhgo.i18n.LangPrefs
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.PlatformBackHandler
import io.github.muhatuf.lhgo.ui.essentials.EssentialsScreen
import io.github.muhatuf.lhgo.ui.explore.EscaleScreen
import io.github.muhatuf.lhgo.ui.explore.EventDetail
import io.github.muhatuf.lhgo.ui.explore.ExploreScreen
import io.github.muhatuf.lhgo.ui.explore.TrailDetail
import io.github.muhatuf.lhgo.ui.guide.AppGuide
import io.github.muhatuf.lhgo.ui.guide.AppTour
import io.github.muhatuf.lhgo.ui.guide.GuideScreen
import io.github.muhatuf.lhgo.ui.guide.tourTarget
import io.github.muhatuf.lhgo.ui.move.MoveScreen
import io.github.muhatuf.lhgo.ui.now.NowScreen
import io.github.muhatuf.lhgo.ui.discover.DiscoverScreen
import io.github.muhatuf.lhgo.ui.discover.PlaceDetail
import io.github.muhatuf.lhgo.data.GuidePlace
import io.github.muhatuf.lhgo.ui.theme.LhgoTheme
import io.github.muhatuf.lhgo.ui.components.CappedFontScale

private enum class Tab { NOW, MOVE, DISCOVER, EXPLORE, ESSENTIALS }

private sealed interface Detail {
    data class EventPage(val event: Event) : Detail
    data class TrailPage(val trail: Trail) : Detail
    data class TourPage(val trail: Trail) : Detail
    data class PlacePage(val place: GuidePlace) : Detail
    data object Evening : Detail
    data object Rainy : Detail
    data object Tides : Detail
    data class MapPage(val layer: String, val past: Boolean = false) : Detail
    data object Guide : Detail
    data object Postcard : Detail
    data object Escale : Detail
    data object Compose : Detail
    data object Account : Detail
    data class Profile(val uid: String) : Detail
    data class Post(val story: io.github.muhatuf.lhgo.data.Story) : Detail
}

/**
 * [start] opens the app on another screen than Now: a tab ("move", "discover",
 * "explore", "essentials") or a page ("map", "map:<layer>", "tides",
 * "evening"). Only the store screenshots use it (docs/store/README.md), so it
 * also keeps the first-launch tour out of their way.
 */
@Composable
fun App(start: String? = null) {
    var french by remember { mutableStateOf(LangPrefs.load()) }
    setSingletonImageLoaderFactory { ctx ->
        ImageLoader.Builder(ctx)
            // Our own client, so image requests identify the app.
            .components {
                add(KtorNetworkFetcherFactory(httpClient = { io.github.muhatuf.lhgo.platform.createHttpClient() }))
                // Community photos kept in Firestore ("fs:photos/<id>"), cached on disk like web images.
                add(io.github.muhatuf.lhgo.ui.stories.StoredPhotoMapper())
                add(io.github.muhatuf.lhgo.ui.stories.StoredPhotoKeyer())
                add(io.github.muhatuf.lhgo.ui.stories.StoredPhotoFetcher.Factory())
            }
            .crossfade(true)
            .build()
    }

    CompositionLocalProvider(LocalFrench provides french) {
        LhgoTheme {
            var tab by remember { mutableStateOf(Tab.entries.firstOrNull { it.name.equals(start, ignoreCase = true) } ?: Tab.NOW) }
            var exploreTab by remember { mutableIntStateOf(0) }
            val stack = remember {
                mutableStateListOf<Detail>().apply {
                    when {
                        start == "map" -> add(Detail.MapPage("transit"))
                        start?.startsWith("map:") == true -> add(Detail.MapPage(start.removePrefix("map:")))
                        start == "tides" -> add(Detail.Tides)
                        start == "evening" -> add(Detail.Evening)
                    }
                }
            }
            fun push(d: Detail) { stack.add(d) }
            fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
            fun show(name: String) {
                stack.clear()
                tab = Tab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Tab.NOW
            }
            // Where the guide's "I want to…" leads (GuideScreen.kt).
            fun go(where: String) {
                when (where) {
                    "tides" -> push(Detail.Tides)
                    "evening" -> push(Detail.Evening)
                    "escale" -> push(Detail.Escale)
                    "postcard" -> push(Detail.Postcard)
                    "map" -> push(Detail.MapPage("transit"))
                    "map:1950" -> push(Detail.MapPage("see", past = true))
                    else -> {
                        where.substringAfter(':', "").toIntOrNull()?.let { exploreTab = it }
                        show(where.substringBefore(':'))
                    }
                }
            }
            // The tour of the tabs, on the first launch (not when opened on a given screen).
            var touring by remember { mutableStateOf(start == null && !AppGuide.seen()) }

            val communityNav = remember {
                io.github.muhatuf.lhgo.ui.stories.CommunityNav(
                    compose = { push(Detail.Compose) },
                    account = { push(Detail.Account) },
                    profile = { uid -> push(Detail.Profile(uid)) },
                    post = { s -> push(Detail.Post(s)) },
                )
            }

            PlatformBackHandler(enabled = stack.isNotEmpty()) { pop() }
            PlatformBackHandler(enabled = stack.isEmpty() && tab != Tab.NOW) { tab = Tab.NOW }
            // The offline map, if one was downloaded: finished and kept current.
            io.github.muhatuf.lhgo.ui.map.OfflineMapUpkeep()

            CompositionLocalProvider(io.github.muhatuf.lhgo.ui.stories.LocalCommunityNav provides communityNav) {
            Box(Modifier.fillMaxSize()) {
            Scaffold(
                // Under the tour, the app is out of reach, for screen readers too.
                modifier = if (touring) Modifier.clearAndSetSemantics {} else Modifier,
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (stack.isEmpty()) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            item(tab == Tab.NOW, Icons.Rounded.WbSunny, t("Maintenant", "Now"), "tab:now") { tab = Tab.NOW }
                            item(tab == Tab.MOVE, Icons.Rounded.DirectionsBus, t("Bouger", "Move"), "tab:move") { tab = Tab.MOVE }
                            item(tab == Tab.DISCOVER, Icons.Rounded.TravelExplore, t("Découvrir", "Discover"), "tab:discover") { tab = Tab.DISCOVER }
                            item(tab == Tab.EXPLORE, Icons.Rounded.Explore, t("Sortir", "Go out"), "tab:explore") { tab = Tab.EXPLORE }
                            item(tab == Tab.ESSENTIALS, Icons.Rounded.HealthAndSafety, t("Pratique", "Essentials"), "tab:essentials") { tab = Tab.ESSENTIALS }
                        }
                    }
                },
            ) { padding: PaddingValues ->
              androidx.compose.foundation.layout.Box {
                when (val top = stack.lastOrNull()) {
                    is Detail.EventPage -> EventDetail(top.event, padding, ::pop)
                    is Detail.TrailPage -> TrailDetail(top.trail, padding, ::pop, onTour = { push(Detail.TourPage(top.trail)) })
                    is Detail.TourPage -> io.github.muhatuf.lhgo.ui.explore.TourScreen(top.trail, padding, ::pop)
                    is Detail.PlacePage -> PlaceDetail(top.place, padding, ::pop)
                    Detail.Evening -> io.github.muhatuf.lhgo.ui.now.EveningScreen(padding, ::pop,
                        onEvent = { push(Detail.EventPage(it)) }, onPlace = { push(Detail.PlacePage(it)) })
                    is Detail.MapPage -> io.github.muhatuf.lhgo.ui.map.MapScreen(padding, top.layer, ::pop,
                        onPlace = { push(Detail.PlacePage(it)) }, initialPast = top.past)
                    Detail.Postcard -> io.github.muhatuf.lhgo.ui.postcard.PostcardScreen(padding, ::pop)
                    Detail.Guide -> GuideScreen(padding, ::pop, onTour = { show("now"); touring = true }, onGo = ::go)
                    Detail.Rainy -> io.github.muhatuf.lhgo.ui.now.RainyScreen(padding, ::pop,
                        onEvent = { push(Detail.EventPage(it)) }, onPlace = { push(Detail.PlacePage(it)) })
                    Detail.Tides -> io.github.muhatuf.lhgo.ui.now.TideScreen(padding, ::pop)
                    Detail.Escale -> EscaleScreen(padding, ::pop,
                        onTrail = { push(Detail.TrailPage(it)) }, onEvent = { push(Detail.EventPage(it)) })
                    Detail.Compose -> io.github.muhatuf.lhgo.ui.stories.ComposeScreen(padding, ::pop, onPosted = ::pop)
                    Detail.Account -> io.github.muhatuf.lhgo.ui.account.AccountScreen(padding, ::pop)
                    is Detail.Profile -> io.github.muhatuf.lhgo.ui.account.ProfileScreen(top.uid, padding, ::pop)
                    is Detail.Post -> io.github.muhatuf.lhgo.ui.stories.PostScreen(top.story, padding, ::pop)
                    null -> when (tab) {
                        Tab.NOW -> NowScreen(padding,
                            onEvent = { push(Detail.EventPage(it)) },
                            onAgenda = { exploreTab = 0; tab = Tab.EXPLORE },
                            onPlace = { push(Detail.PlacePage(it)) },
                            onEvening = { push(Detail.Evening) },
                            onPostcard = { push(Detail.Postcard) },
                            onRainy = { push(Detail.Rainy) },
                            onTide = { push(Detail.Tides) })
                        Tab.MOVE -> MoveScreen(padding, onMap = { push(Detail.MapPage("transit")) })
                        Tab.EXPLORE -> ExploreScreen(padding, exploreTab, onTab = { exploreTab = it },
                            onEvent = { push(Detail.EventPage(it)) },
                            onTrail = { push(Detail.TrailPage(it)) },
                            onTour = { push(Detail.TourPage(it)) },
                            onEscale = { push(Detail.Escale) })
                        Tab.DISCOVER -> DiscoverScreen(padding, onMap = { push(Detail.MapPage(it)) }) { push(Detail.PlacePage(it)) }
                        Tab.ESSENTIALS -> EssentialsScreen(padding, french, onGuide = { push(Detail.Guide) }) { fr ->
                            french = fr; LangPrefs.save(fr)
                        }
                    }
                }
                if (stack.lastOrNull() !is Detail.EventPage && stack.lastOrNull() !is Detail.PlacePage) {
                    androidx.compose.foundation.layout.Spacer(
                        androidx.compose.ui.Modifier
                            .windowInsetsTopHeight(androidx.compose.foundation.layout.WindowInsets.statusBars)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
                    )
                }
              }
            }
            if (touring) AppTour(
                french, onLanguage = { french = it; LangPrefs.save(it) },
                onShow = ::show,
                onGuide = { touring = false; AppGuide.markSeen(); push(Detail.Guide) },
                onDone = { touring = false; AppGuide.markSeen(); show("now") },
            )
            }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.item(
    selected: Boolean, icon: ImageVector, label: String, target: String, onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected, onClick = onClick,
        modifier = tourTarget(target),
        icon = { Icon(icon, null) },
        label = { CappedFontScale(1.0f) { Text(label, maxLines = 1, softWrap = false) } },
    )
}
