package io.github.muhatuf.lhgo.data

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The Havrais picture on the home screen. */
class DailyPhoto(val story: Story, val photo: Photo, val ofTheWeek: Boolean)

/**
 * The photo of the day: of the posts with a photo from the last 24 hours, the
 * most liked (the newest when tied). On a quiet day, the past week's instead;
 * nothing when nobody has posted a photo for a week.
 */
fun dailyPhoto(stories: List<Story>, now: Instant): DailyPhoto? {
    val nowMs = now.toEpochMilliseconds()
    fun best(window: Duration) = stories
        .filter { it.photos.isNotEmpty() && it.timestamp > 0 && nowMs - it.timestamp <= window.inWholeMilliseconds }
        .maxWithOrNull(compareBy<Story>({ it.likes.size }, { it.timestamp }))
    best(24.hours)?.let { return DailyPhoto(it, it.photos.first(), ofTheWeek = false) }
    return best(7.days)?.let { DailyPhoto(it, it.photos.first(), ofTheWeek = true) }
}
