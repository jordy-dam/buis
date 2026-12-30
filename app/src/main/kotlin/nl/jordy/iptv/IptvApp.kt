package nl.jordy.iptv

import android.app.Application
import android.content.Context
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.map.Mapper
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dagger.hilt.android.HiltAndroidApp
import nl.jordy.iptv.data.handover.Handover
import nl.jordy.iptv.data.xtream.Artwork
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@HiltAndroidApp
class IptvApp : Application(), SingletonImageLoader.Factory {
    /** The earliest moment there is: nothing has opened the database or the settings yet. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        runCatching { Handover.install(base) }.onFailure { Log.w("Handover", "Not in place yet, next start tries again", it) }
    }

    /** All artwork goes through here, so stored catalogs get the right links without a new sync. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(Mapper<String, String> { url, _ -> Artwork.resolve(url) })
            // A dead image server gives up soon, so the fallback shows while you're still looking.
            add(OkHttpNetworkFetcherFactory(callFactory = { OkHttpClient.Builder().connectTimeout(4, TimeUnit.SECONDS).build() }))
        }
        .build()
}
