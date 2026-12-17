package app.pellicule.data

import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.ImageRequest
import coil3.request.Options

/**
 * Vignette préparée et gardée par Android : faire défiler la grille ne relit plus chaque photo en entier
 * (12 Mpx décodés pour un carré d'un centimètre) ni chaque vidéo.
 */
data class GalleryThumb(val uri: Uri) {
    class Factory : Fetcher.Factory<GalleryThumb> {
        override fun create(data: GalleryThumb, options: Options, imageLoader: ImageLoader) = Fetcher { load(data.uri, options, imageLoader) }

        private suspend fun load(uri: Uri, options: Options, loader: ImageLoader): FetchResult? {
            val bmp = runCatching { options.context.contentResolver.loadThumbnail(uri, Size(PX, PX), null) }.getOrNull()
            if (bmp != null) {
                // Gardée du côté de la puce graphique : pas renvoyée à chaque image du défilement
                val hw = runCatching { bmp.copy(Bitmap.Config.HARDWARE, false) }.getOrNull()
                if (hw != null) bmp.recycle()
                return ImageFetchResult((hw ?: bmp).asImage(), isSampled = true, dataSource = DataSource.DISK)
            }
            // Pas de vignette (format rare, élément à la corbeille…) : la photo elle-même, réduite
            val image = loader.execute(ImageRequest.Builder(options.context).data(uri).size(PX).build()).image ?: return null
            return ImageFetchResult(image, isSampled = true, dataSource = DataSource.DISK)
        }
    }

    private companion object { const val PX = 320 }
}
