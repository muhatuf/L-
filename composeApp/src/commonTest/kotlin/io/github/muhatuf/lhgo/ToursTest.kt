package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Place
import io.github.muhatuf.lhgo.data.Tour
import io.github.muhatuf.lhgo.data.Words
import io.github.muhatuf.lhgo.data.arrival
import io.github.muhatuf.lhgo.data.chapters
import io.github.muhatuf.lhgo.data.listenMinutes
import io.github.muhatuf.lhgo.data.sentences
import io.github.muhatuf.lhgo.data.trimRoute
import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.ui.explore.fit
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToursTest {
    private fun stop(step: String, lat: Double, lon: Double, name: String = "Stop $step") = Place(
        id = "p$step", cat = "heritage", name = name, lat = lat, lon = lon,
        extra = buildJsonObject { put("trail", JsonPrimitive("1")); put("step", JsonPrimitive(step)) },
    )

    @Test fun sentencesEndAtPunctuationNotInsideNumbers() {
        assertEquals(
            listOf("A grid of 6.24 metres.", "Why?", "Look up!"),
            sentences("A grid of 6.24 metres. Why? Look up!"),
        )
    }

    @Test fun frenchSpacesBeforeQuestionMarksChangeNothing() {
        assertEquals(
            listOf("Pourquoi un roi belge au Havre ?", "Parce qu'en 1914, la Belgique est occupée.", "Bravo !"),
            sentences("Pourquoi un roi belge au Havre ? Parce qu'en 1914, la Belgique est occupée. Bravo !"),
        )
    }

    @Test fun aStoryWithoutFinalStopIsStillWhole() {
        assertEquals(listOf("Un.", "Deux sans point"), sentences("  Un.   Deux sans point "))
        assertEquals(emptyList(), sentences("   "))
    }

    @Test fun chaptersFollowTheWalk() {
        val tour = Tour(
            trail = 1,
            intro = Words("Bonjour.", "Hello."),
            outro = Words("Au revoir.", "Goodbye."),
            stops = mapOf("1" to Words("Un. Deux.", "One. Two.")),
        )
        val stops = listOf(stop("01", 49.0, 0.1), stop("02", 49.001, 0.1, "Les Halles"))
        val fr = chapters(tour, stops, french = true)
        assertEquals(4, fr.size)
        assertNull(fr.first().stop)
        assertNull(fr.last().stop)
        assertEquals(listOf("Un.", "Deux."), fr[1].sentences)
        // A stop with no story (added by the City later) still has its name read out.
        assertEquals("Les Halles.", fr[2].text)
        assertEquals("One. Two.", chapters(tour, stops, french = false)[1].text)
    }

    @Test fun arrivalIsTheNearestStopWithinRange() {
        // The town hall and the square in front of it, about 80 m apart.
        val stops = listOf(stop("01", 49.49401, 0.107869), stop("02", 49.493294, 0.107823))
        val ch = chapters(Tour(trail = 1), stops, french = true)     // no welcome: chapter 0 is stop 1
        assertNull(arrival(ch, LatLon(49.5, 0.1), emptySet()))
        assertEquals(0, arrival(ch, LatLon(49.49401, 0.107869), emptySet()))
        // 12 m from the first stop, already reached: nothing new.
        assertNull(arrival(ch, LatLon(49.4939, 0.107869), setOf(0)))
        // 34 m from the second, 46 m from the first: the second.
        assertEquals(1, arrival(ch, LatLon(49.4936, 0.10785), setOf(0)))
    }

    @Test fun listeningTimeAtAbout150WordsAMinute() {
        val words = List(300) { "mot" }.joinToString(" ")
        assertEquals(2, listenMinutes(Tour(trail = 1, intro = Words(words, words)), french = true))
        assertEquals(1, listenMinutes(Tour(trail = 1), french = false))
    }

    @Test fun theMapFramesTheWholeWalk() {
        // The UNESCO walk runs 1.2 km north to south: in a short, wide map, the height decides.
        val cam = fit(listOf(LatLon(49.4848, 0.0965), LatLon(49.4954, 0.1079)), width = 411f, height = 220f)
        assertTrue(cam.zoom in 12.4..12.9, "zoom ${cam.zoom}")
        assertEquals(49.4901, cam.target.latitude, 0.001)
        assertEquals(0.1022, cam.target.longitude, 0.001)
        // Two points close together are not zoomed in past street level.
        assertEquals(16.5, fit(listOf(LatLon(49.49, 0.1), LatLon(49.4901, 0.1)), 411f, 220f).zoom)
    }

    @Test fun theRouteIsDrawnNearItsStopsOnly() {
        val stops = listOf(LatLon(49.4940, 0.1078), LatLon(49.4933, 0.1078))
        // Along the walk, then off east for over a kilometre: the far end is dropped.
        val part = listOf(LatLon(49.4940, 0.1078), LatLon(49.4933, 0.1078), LatLon(49.4933, 0.1130), LatLon(49.4933, 0.1250), LatLon(49.4933, 0.1400))
        val kept = trimRoute(listOf(part), stops)
        assertEquals(listOf(part.take(3)), kept)
        // A stretch with a single point near a stop draws nothing; one far away is dropped whole.
        assertEquals(emptyList(), trimRoute(listOf(listOf(LatLon(49.4940, 0.1078), LatLon(49.4940, 0.1400)), listOf(LatLon(49.51, 0.14), LatLon(49.52, 0.15))), stops))
        // No stops known: the route as it is.
        assertEquals(listOf(part), trimRoute(listOf(part), emptyList()))
    }
}
