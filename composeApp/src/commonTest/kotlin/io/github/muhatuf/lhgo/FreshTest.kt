package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.Pulse
import io.github.muhatuf.lhgo.data.Sailing
import io.github.muhatuf.lhgo.data.Sea
import io.github.muhatuf.lhgo.data.Tide
import io.github.muhatuf.lhgo.data.TideEvent
import io.github.muhatuf.lhgo.data.Weather
import io.github.muhatuf.lhgo.data.WeatherDay
import io.github.muhatuf.lhgo.data.WeatherHour
import io.github.muhatuf.lhgo.data.WeatherNow
import io.github.muhatuf.lhgo.data.asOf
import io.github.muhatuf.lhgo.data.beachIndex
import io.github.muhatuf.lhgo.data.beachOutlook
import io.github.muhatuf.lhgo.data.eventsSlice
import io.github.muhatuf.lhgo.data.parseOpenMeteo
import io.github.muhatuf.lhgo.data.weatherFresh
import io.github.muhatuf.lhgo.data.weekendOf
import io.github.muhatuf.lhgo.util.parseInstant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The published data seen at a given moment: nothing past, honest about age. */
class FreshTest {
    private fun at(s: String) = parseInstant(s)!!
    private val evening = at("2026-12-03T20:10+01:00")

    private fun hour(time: String, feels: Double = 20.0, wind: Double = 10.0, rain: Double = 0.0, day: Boolean = true) =
        WeatherHour(time = time, temp = feels, feels = feels, rain = rain, code = 3, wind = wind, uv = 3.0, day = day)

    // The 09:55 run that kept last night's forecast: its hours start at 23:00 the day before.
    private val lastNight = Weather(
        now = WeatherNow(temp = 4.0, feels = 1.0, code = 80, gusts = 70.0),
        hours = listOf(hour("2026-12-02T23:00", 4.0), hour("2026-12-03T20:00", 11.0), hour("2026-12-03T21:00", 10.0)),
        days = listOf(WeatherDay(date = "2026-12-02", max = 9.0), WeatherDay(date = "2026-12-03", max = 12.0)),
    )

    @Test fun pastHoursAndDaysAreDropped() {
        val w = lastNight.asOf(evening)
        assertEquals(listOf("2026-12-03T20:00", "2026-12-03T21:00"), w.hours.map { it.time })
        assertEquals(listOf("2026-12-03"), w.days.map { it.date })
    }

    @Test fun anOldReadingIsReplacedByThisHoursForecast() {
        val n = lastNight.asOf(evening).now
        assertEquals(11.0, n.temp)
        assertEquals(3, n.code)
        assertEquals(0.0, n.gusts)   // no stale gust warning
    }

    @Test fun aFreshReadingIsKept() {
        val fresh = lastNight.copy(hours = lastNight.hours.drop(1))   // made this hour
        assertEquals(4.0, fresh.asOf(evening).now.temp)
    }

    @Test fun applyingTwiceChangesNothing() {
        val p = Pulse(generatedAt = "2026-12-03T09:55+01:00", weather = lastNight)
        assertEquals(p.asOf(evening), p.asOf(evening).asOf(evening))
    }

    private val tide = Tide(rising = true, next = listOf(
        TideEvent("2026-12-03T12:17+01:00", "low"), TideEvent("2026-12-03T18:11+01:00", "high"),
        TideEvent("2026-12-04T00:40+01:00", "low"), TideEvent("2026-12-04T06:30+01:00", "high"),
    ))

    @Test fun tidesShowWhatComesNext() {
        val t = tide.asOf(evening)
        assertEquals(listOf("2026-12-04T00:40+01:00", "2026-12-04T06:30+01:00"), t.next.map { it.time })
        assertFalse(t.rising)   // next turn is low water
    }

    @Test fun highWaterStaysListedForHalfAnHour() {
        val t = tide.asOf(at("2026-12-03T18:30+01:00"))
        assertEquals("high", t.next.first().type)
        assertFalse(t.rising)
        assertTrue(tide.asOf(at("2026-12-03T15:00+01:00")).rising)
    }

    @Test fun pastSailingsAreDropped() {
        val p = Pulse(ferries = listOf(
            Sailing(depart = "2026-12-03T12:00+01:00", outbound = false),
            Sailing(depart = "2026-12-03T21:15+01:00", outbound = true),
        ))
        assertEquals(listOf("2026-12-03T21:15+01:00"), p.asOf(evening).ferries.map { it.depart })
    }

    @Test fun publishedWeatherIsFreshForSeventyFiveMinutes() {
        val p = Pulse(generatedAt = "2026-12-03T09:55+01:00", weather = lastNight)
        assertTrue(p.weatherFresh(at("2026-12-03T11:05+01:00")))
        assertFalse(p.weatherFresh(at("2026-12-03T11:15+01:00")))
        assertFalse(p.copy(stale = listOf("weather")).weatherFresh(at("2026-12-03T10:00+01:00")))
        assertFalse(p.copy(weather = null).weatherFresh(at("2026-12-03T10:00+01:00")))
    }

    // Expected values come from beach_index() in pipeline/pulse.py on the same input.
    private fun four(feels: Double, wind: Double = 10.0, rain: Double = 0.0, day: Boolean = true) =
        Weather(hours = List(4) { hour("2026-07-01T14:00", feels, wind, rain, day) })

    @Test fun beachIndexMatchesTheDataJob() {
        fun check(w: Weather, sea: Sea?, score: Int, reason: String) {
            val b = beachIndex(w, sea)!!
            assertEquals(score to reason, b.score to b.reason)
        }
        check(four(22.0, day = false), null, 3, "night")
        check(four(24.0), Sea(waterTemp = 19.0, waves = 0.5), 10, "perfect")
        check(four(10.0, wind = 35.0), null, 4, "cold")
        check(four(10.0), null, 6, "cold")                 // 6.5 rounds to even, like Python
        check(four(22.0, wind = 35.0), null, 8, "wind")    // 7.5 rounds to even, like Python
        check(four(17.0, wind = 25.0, rain = 45.0), Sea(waterTemp = 12.0, waves = 2.5), 5, "showers")
        assertNull(beachIndex(Weather(), null))
    }

    @Test fun beachIndexFollowsTheHoursLeft() {
        // Published at night (score 3), seen the next afternoon: worked out again from the afternoon hours.
        val night = (0 until 4).map { hour("2026-07-01T2$it:00", 24.0, day = false) }
        val day = (0 until 4).map { hour("2026-07-02T1${4 + it}:00", 24.0) }
        val p = Pulse(generatedAt = "2026-07-01T20:00+02:00", weather = Weather(hours = night + day))
        assertEquals(10, p.asOf(at("2026-07-02T14:05+02:00")).beach!!.score)
    }

    @Test fun atNightTheBeachIndexLooksAtTheNextAfternoon() {
        // 22:00: tonight is dark; tomorrow 14–18 h is windy (32 km/h → "wind", 7.5 → 8).
        val tonight = (22..23).map { hour("2026-07-01T$it:00", 24.0, day = false) } +
            (0..13).map { hour("2026-07-02T${it.toString().padStart(2, '0')}:00", 24.0, day = it >= 7) }
        val afternoon = (14..17).map { hour("2026-07-02T$it:00", 24.0, wind = 32.0) }
        val w = Weather(hours = tonight + afternoon)
        assertEquals("night", beachIndex(w, null)!!.reason)
        val o = beachOutlook(w, null, kotlinx.datetime.LocalDateTime.parse("2026-07-01T22:00"))!!
        assertTrue(o.tomorrow)
        assertEquals(LocalDate.parse("2026-07-02"), o.day)
        assertEquals(8, o.beach.score)
        assertEquals("wind", o.beach.reason)
        // In the small hours it is this afternoon, and a forecast that stops short gives nothing.
        val early = beachOutlook(w, null, kotlinx.datetime.LocalDateTime.parse("2026-07-02T03:00"))!!
        assertFalse(early.tomorrow)
        assertEquals(LocalDate.parse("2026-07-02"), early.day)
        assertNull(beachOutlook(w.copy(hours = tonight), null, kotlinx.datetime.LocalDateTime.parse("2026-07-01T22:00")))
    }

    private fun ev(id: String, start: String, end: String? = null, free: Boolean = false, time: String? = null) =
        Event(id = id, dateStart = start, dateEnd = end, isFree = free, timeStart = time)

    @Test fun todaysEventsFreeFirstThenByTime() {
        val thursday = LocalDate(2026, 12, 3)
        val s = eventsSlice(listOf(
            ev("paid-morning", "2026-12-03", time = "10:00"),
            ev("free-no-time", "2026-12-03", free = true, time = ""),
            ev("free-evening", "2026-12-03", free = true, time = "18:00"),
            ev("expo", "2026-11-01", "2026-12-31"),
            ev("saturday", "2026-12-05"),
            ev("tomorrow", "2026-12-04"),
        ), thursday)
        assertEquals(listOf("free-evening", "free-no-time", "paid-morning", "expo"), s.today.map { it.id })
        assertEquals(4, s.todayCount)
        assertEquals(2, s.weekendCount)   // the exhibition and Saturday's show
    }

    @Test fun onASundayTheWeekendIsTheCurrentOne() {
        assertEquals(LocalDate(2026, 12, 5) to LocalDate(2026, 12, 6), weekendOf(LocalDate(2026, 12, 6)))
        assertEquals(LocalDate(2026, 12, 5) to LocalDate(2026, 12, 6), weekendOf(LocalDate(2026, 12, 3)))
    }

    @Test fun openMeteoIsReadLikeTheDataJob() {
        val w = parseOpenMeteo("""
            {"current":{"time":"2026-12-03T20:15","temperature_2m":11.3,"apparent_temperature":10.9,"weather_code":3,
              "is_day":0,"wind_speed_10m":4.0,"wind_gusts_10m":8.6,"wind_direction_10m":117,"precipitation":0.0,
              "relative_humidity_2m":95,"cloud_cover":98},
             "hourly":{"time":["2026-12-03T19:00","2026-12-03T20:00","2026-12-03T21:00"],
              "temperature_2m":[11.5,11.3,11.0],"apparent_temperature":[11,10.9,10.5],
              "precipitation_probability":[10,null,30],"weather_code":[3,3,61],"wind_speed_10m":[5,4,6],
              "uv_index":[0,0,null],"is_day":[0,0,0]},
             "daily":{"time":["2026-12-03"],"weather_code":[61],"temperature_2m_max":[12.1],"temperature_2m_min":[9.0],
              "sunrise":["2026-12-03T08:39"],"sunset":["2026-12-03T17:01"],"uv_index_max":[0.8],
              "precipitation_probability_max":[80],"wind_speed_10m_max":[20.5]}}
        """.trimIndent())
        assertEquals(listOf("2026-12-03T20:00", "2026-12-03T21:00"), w.hours.map { it.time })
        assertNull(w.hours[0].rain)
        assertEquals(61, w.hours[1].code)
        assertEquals(30.0, w.hours[1].rain)
        assertNull(w.hours[1].uv)
        assertEquals(11.3, w.now.temp)
        assertFalse(w.now.day)
        assertEquals(8.6, w.now.gusts)
        assertEquals("2026-12-03T17:01", w.days.single().sunset)
        assertEquals(12.1, w.days.single().max)
    }
}
