package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.res.Res
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.ExperimentalResourceApi

/*
 * Le Havre before the war: for stops of the audio tours, the same place as it
 * was, in an old photograph, postcard or painting. Every picture is in the
 * public domain or under a free licence (found on Wikimedia Commons, whose
 * page for each one is kept in [PastPhoto.source]) and ships inside the app
 * (composeResources/files/past), so it shows offline too.
 *
 * The 1950s aerial photographs of the map come from IGN's open service: see
 * [AERIAL_1950].
 */

@Serializable
class PastPhoto(
    val trail: Int = 0,
    val step: Int = 0,
    /** The picture, in composeResources/files/past. */
    val file: String = "",
    val w: Int = 4,
    val h: Int = 3,
    /** When it was taken or painted, as precisely as known ("1906", "1890s"). */
    val date: Words = Words(),
    val caption: Words = Words(),
    /** Who made it and where it is kept. */
    val credit: Words = Words(),
    /** "PD" (public domain), or the free licence's name. */
    val licence: String = "PD",
    val licenceUrl: String? = null,
    /** The picture's page (Wikimedia Commons): author, date and licence in full. */
    val source: String = "",
) {
    val path: String get() = "files/past/$file"
    val publicDomain: Boolean get() = licence == "PD"
}

@Serializable
private class PastFile(val about: Words = Words(), val photos: List<PastPhoto> = emptyList())

/** The pictures in [text] (the format of past.json). */
fun parsePast(text: String): List<PastPhoto> = Repo.json.decodeFromString(PastFile.serializer(), text).photos

object PastPhotos {
    private var cache: List<PastPhoto>? = null
    private val lock = Mutex()

    /** Every picture (empty if the file can't be read). */
    @OptIn(ExperimentalResourceApi::class)
    suspend fun all(): List<PastPhoto> = cache ?: lock.withLock {
        cache ?: runCatching { parsePast(Res.readBytes("files/past.json").decodeToString()) }
            .getOrDefault(emptyList())
            .also { cache = it }
    }
}

/** The picture for step [step] of trail [trail], if there is one. */
fun List<PastPhoto>.at(trail: Int, step: Int?): PastPhoto? =
    if (step == null) null else firstOrNull { it.trail == trail && it.step == step }

/**
 * IGN's aerial photographs of 1950-1965 (Géoplateforme, open data, no key):
 * for Le Havre, the city being rebuilt. Web Mercator tiles of 256 px, up to zoom 18.
 */
const val AERIAL_1950 = "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0" +
    "&LAYER=ORTHOIMAGERY.ORTHOPHOTOS.1950-1965&STYLE=BDORTHOHISTORIQUE&TILEMATRIXSET=PM" +
    "&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/png"
