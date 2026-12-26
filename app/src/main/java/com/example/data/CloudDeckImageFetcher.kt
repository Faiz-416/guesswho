package com.example.data

import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import okio.Buffer

class CloudDeckImageFetcher(
    private val imageId: String,
    private val options: Options,
    private val imageStorage: DeckImageStorage,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val bytes = imageStorage.fetchCloudImageBytes(imageId)
            ?: throw IllegalStateException("Cloud deck image $imageId not found")
        val buffer = Buffer().write(bytes)
        return SourceResult(
            source = ImageSource(buffer, options.context),
            mimeType = "image/jpeg",
            dataSource = DataSource.NETWORK,
        )
    }

    class Factory(
        private val imageStorage: DeckImageStorage,
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!data.scheme.equals(DeckImageStorage.CLOUD_SCHEME, ignoreCase = true)) {
                return null
            }
            val imageId = data.host?.takeIf { it.isNotBlank() }
                ?: data.schemeSpecificPart.removePrefix("//").trim('/')
            if (imageId.isBlank()) return null
            return CloudDeckImageFetcher(
                imageId = imageId,
                options = options,
                imageStorage = imageStorage,
            )
        }
    }
}
