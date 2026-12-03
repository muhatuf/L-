package io.github.muhatuf.lhgo.ui.stories

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.map.Mapper
import coil3.request.Options
import io.github.muhatuf.lhgo.data.PhotoStore
import okio.Buffer

/*
 * Lets the image loader show photos kept in Firestore ("fs:photos/<id>", see
 * PhotoStore) exactly like web images: AsyncImage(model = "fs:photos/...")
 * works, and each photo is downloaded once, then read from the disk cache.
 */

/** A photo kept in Firestore. */
internal data class StoredPhoto(val id: String)

/** "fs:photos/<id>" → [StoredPhoto]; any other string is left to Coil. */
internal class StoredPhotoMapper : Mapper<String, StoredPhoto> {
    override fun map(data: String, options: Options): StoredPhoto? = PhotoStore.idOf(data)?.let(::StoredPhoto)
}

/** Memory-cache key: the reference itself (photos never change; a new photo gets a new id). */
internal class StoredPhotoKeyer : Keyer<StoredPhoto> {
    override fun key(data: StoredPhoto, options: Options): String = PhotoStore.ref(data.id)
}

internal class StoredPhotoFetcher(
    private val photo: StoredPhoto,
    private val options: Options,
    private val loader: ImageLoader,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val key = options.diskCacheKey ?: PhotoStore.ref(photo.id)
        val cache = loader.diskCache
        if (cache != null && options.diskCachePolicy.readEnabled) {
            cache.openSnapshot(key)?.let { snap ->
                return SourceFetchResult(ImageSource(snap.data, cache.fileSystem, key, snap), JPEG, DataSource.DISK)
            }
        }
        check(options.networkCachePolicy.readEnabled) { "network is disabled for this request" }
        val bytes = PhotoStore.get(photo.id)
        if (cache != null && options.diskCachePolicy.writeEnabled) {
            cache.openEditor(key)?.let { editor ->
                try {
                    cache.fileSystem.write(editor.data) { write(bytes) }
                    editor.commitAndOpenSnapshot()?.let { snap ->
                        return SourceFetchResult(ImageSource(snap.data, cache.fileSystem, key, snap), JPEG, DataSource.NETWORK)
                    }
                } catch (e: Exception) {
                    runCatching { editor.abort() }
                }
            }
        }
        return SourceFetchResult(ImageSource(Buffer().write(bytes), options.fileSystem), JPEG, DataSource.NETWORK)
    }

    class Factory : Fetcher.Factory<StoredPhoto> {
        override fun create(data: StoredPhoto, options: Options, imageLoader: ImageLoader): Fetcher =
            StoredPhotoFetcher(data, options, imageLoader)
    }

    private companion object {
        const val JPEG = "image/jpeg"
    }
}
