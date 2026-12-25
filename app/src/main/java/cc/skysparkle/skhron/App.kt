package cc.skysparkle.skhron

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import org.maplibre.android.MapLibre

open class App : Application(), SingletonImageLoader.Factory {
    val api = Api()

    override fun onCreate() {
        super.onCreate()
        startMaps()
    }

    /** Overridden in tests, which have no native map library. */
    protected open fun startMaps() { MapLibre.getInstance(this) }

    override fun newImageLoader(context: PlatformContext) =
        ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory(callFactory = { api.http })) }.build()
}
