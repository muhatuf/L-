package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.calendarEntry
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class CalendarEntryTest {
    private val today = LocalDate(2026, 12, 4)

    @Test fun eveningShowGetsItsTimeAndTwoHours() {
        val e = Event(title = "Concert", venue = "Le Volcan", city = "LE HAVRE", dateStart = "2026-12-12",
            dateEnd = "2026-12-12", timeStart = "20:30", dateLabel = "Samedi 12 décembre à 20h30", price = "15 €",
            url = "https://www.lehavre-etretat-tourisme.com/x")
        val c = calendarEntry(e, today)!!
        // 20:30 in Paris is 19:30 GMT in winter.
        assertEquals(Instant.parse("2026-12-12T19:30:00Z"), c.start)
        assertEquals(Instant.parse("2026-12-12T21:30:00Z"), c.end)
        assertNull(c.firstDay)
        assertEquals("Le Volcan, Le Havre", c.location)
        assertEquals("Samedi 12 décembre à 20h30\n15 €\nhttps://www.lehavre-etretat-tourisme.com/x", c.notes)
    }

    @Test fun summerTimeToo() {
        val c = calendarEntry(Event(title = "Feu d'artifice", dateStart = "2027-07-14", timeStart = "23:00"), today)!!
        assertEquals(Instant.parse("2027-07-14T21:00:00Z"), c.start)
    }

    @Test fun fullAddressWins() {
        val e = Event(title = "Visite", venue = "Hôtel de ville", city = "LE HAVRE",
            fullAddress = "Place de l'Hôtel de Ville, 76600 Le Havre", dateStart = "2026-12-20")
        assertEquals("Place de l'Hôtel de Ville, 76600 Le Havre", calendarEntry(e, today)!!.location)
    }

    @Test fun longExhibitionFromTodayAllDay() {
        // Opened in October, closes in January, "10:00" is the daily opening: all-day, from today.
        val c = calendarEntry(Event(title = "Expo", dateStart = "2026-10-01", dateEnd = "2027-01-15", timeStart = "10:00"), today)!!
        assertNull(c.start)
        assertEquals(today, c.firstDay)
        assertEquals(LocalDate(2027, 1, 15), c.lastDay)
    }

    @Test fun dayWithoutTimeIsAllDay() {
        val c = calendarEntry(Event(title = "Marché de Noël", dateStart = "2026-12-20", timeStart = ""), today)!!
        assertNull(c.start)
        assertEquals(LocalDate(2026, 12, 20), c.firstDay)
        assertEquals(LocalDate(2026, 12, 20), c.lastDay)
        assertEquals("", c.location)
        assertEquals("", c.notes)
    }

    @Test fun pastOrUndatedEventsGetNoButton() {
        assertNull(calendarEntry(Event(title = "Fini", dateStart = "2026-11-01", dateEnd = "2026-11-02"), today))
        assertNull(calendarEntry(Event(title = "Sans date"), today))
        // An end before the start is a typo: the event is the start day.
        val c = calendarEntry(Event(title = "Typo", dateStart = "2026-12-10", dateEnd = "2026-12-01"), today)!!
        assertEquals(LocalDate(2026, 12, 10), c.lastDay)
    }
}
