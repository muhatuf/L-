package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Photo
import io.github.muhatuf.lhgo.data.Story
import io.github.muhatuf.lhgo.data.dailyPhoto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class DailyPhotoTest {
    private val now = Instant.parse("2026-12-04T18:00:00Z")

    private fun post(id: String, ago: Duration, likes: Int, photo: Boolean = true) = Story(
        id = id, uid = "u$id", author = "Havrais", authorPhoto = "", title = "", text = "", place = "",
        photos = if (photo) listOf(Photo("fs:photos/$id", "fs:photos/${id}t", 1080, 1350)) else emptyList(),
        timestamp = (now - ago).toEpochMilliseconds(), likes = (1..likes).map { "fan$it" }.toSet(),
    )

    @Test fun mostLikedOfTheLastDay() {
        val d = dailyPhoto(listOf(post("a", 2.hours, 3), post("b", 20.hours, 5), post("c", 30.hours, 40),
            post("d", 1.hours, 9, photo = false)), now)!!
        // "c" is more liked but two days old; "d" has no photo.
        assertEquals("b", d.story.id)
        assertEquals("fs:photos/b", d.photo.url)
        assertFalse(d.ofTheWeek)
    }

    @Test fun newestWinsATie() {
        assertEquals("a", dailyPhoto(listOf(post("b", 5.hours, 2), post("a", 1.hours, 2)), now)!!.story.id)
    }

    @Test fun quietDayFallsBackToTheWeek() {
        val d = dailyPhoto(listOf(post("old", 3.days, 1), post("older", 6.days, 4), post("ancient", 9.days, 50)), now)!!
        assertEquals("older", d.story.id)
        assertTrue(d.ofTheWeek)
    }

    @Test fun nothingWithoutRecentPhotos() {
        assertNull(dailyPhoto(listOf(post("ancient", 9.days, 50), post("text", 1.hours, 3, photo = false)), now))
        assertNull(dailyPhoto(emptyList(), now))
    }
}
