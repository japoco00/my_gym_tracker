package com.jacopo.mygymtracker

import android.app.Application
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.crossfade
import com.jacopo.mygymtracker.di.AppContainer
import com.jacopo.mygymtracker.resttimer.RestTimerNotifications
import com.jacopo.mygymtracker.widget.updateWidgetsOnChange
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MyApplication : Application(), SingletonImageLoader.Factory {

    /** Centralized dependency container, shared across the whole app. */
    lateinit var container: AppContainer
        private set

    private var backgroundWork: Job? = null

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        RestTimerNotifications.createChannels(this)
    }

    /**
     * Links the catalog to the exercise library, then keeps the home screen widgets in sync until the process dies.
     * Started by the UI, the only writer of the widgets' data, rather than here: unit tests create the app too and
     * shouldn't open its database. Main thread only.
     */
    fun startBackgroundWork() {
        if (backgroundWork != null) return
        backgroundWork = container.applicationScope.launch {
            launch { container.exerciseRepository.linkLibrary() }
            updateWidgetsOnChange()
        }
    }

    /** Coil's app-wide loader, used by every `AsyncImage`. It plays GIFs, natively from Android 9. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(if (Build.VERSION.SDK_INT >= 28) AnimatedImageDecoder.Factory() else GifDecoder.Factory()) }
        .crossfade(true)
        .build()
}
