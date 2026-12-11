package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.ui.map.OfflineState
import io.github.muhatuf.lhgo.ui.map.PackTag
import io.github.muhatuf.lhgo.ui.map.sizeLabel
import io.github.muhatuf.lhgo.ui.map.summarize
import org.maplibre.compose.offline.DownloadProgress
import org.maplibre.compose.offline.DownloadStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class OfflineMapTest {
    private val tag = PackTag(PackTag.APP, "https://tiles.openfreemap.org/styles/positron", "fp", 1_765_400_000_000)

    private fun healthy(done: Long, need: Long, bytes: Long, status: DownloadStatus) =
        DownloadProgress.Healthy(done, bytes, 0, 0, status, true, need)

    @Test fun ourPacksAreRecognisedAndOthersLeftAlone() {
        assertEquals(tag, PackTag.decode(tag.encode()))
        assertNull(PackTag.decode("Example".encodeToByteArray()))
        assertNull(PackTag.decode("""{"app":"else","style":"s","fp":"f","at":1}""".encodeToByteArray()))
        assertNull(PackTag.decode(null))
    }

    @Test fun twoPacksReadAsOne() {
        assertEquals(OfflineState.Absent, summarize(emptyList()))
        assertEquals(OfflineState.Checking, summarize(listOf(tag to DownloadProgress.Unknown)))
        assertEquals(
            OfflineState.Loading(.25f, 5_000_000, running = true),
            summarize(listOf(tag to healthy(50, 100, 5_000_000, DownloadStatus.Downloading), tag to healthy(0, 100, 0, DownloadStatus.Downloading))),
        )
        assertEquals(
            OfflineState.Ready(10_000_000, tag.at),
            summarize(listOf(tag to healthy(100, 100, 10_000_000, DownloadStatus.Complete), tag to healthy(30, 30, 2_000_000, DownloadStatus.Complete))),
        )
        // One finished, the other cut short: still loading, and said to be waiting.
        val half = summarize(listOf(tag to healthy(100, 100, 1, DownloadStatus.Complete), tag to healthy(10, 30, 1, DownloadStatus.Paused)))
        assertIs<OfflineState.Loading>(half)
        assertEquals(false, half.running)
        // Every file counted in, but not yet said complete: never 100 % too early.
        assertEquals(.99f, (summarize(listOf(tag to healthy(100, 100, 1, DownloadStatus.Downloading))) as OfflineState.Loading).fraction)
        assertEquals(
            OfflineState.Failed("REASON_CONNECTION"),
            summarize(listOf(tag to DownloadProgress.Error("REASON_CONNECTION", "Unable to resolve host"), tag to healthy(1, 2, 3, DownloadStatus.Downloading))),
        )
    }

    @Test fun sizesReadTheWayPhonesSayThem() {
        assertEquals("11,4 Mo", sizeLabel(11_953_766, fr = true))
        assertEquals("11.4 MB", sizeLabel(11_953_766, fr = false))
        assertEquals("0,0 Mo", sizeLabel(0, fr = true))
    }
}
