package io.github.realeo1704.volumemixershizuku

import android.app.Application
import android.content.Context
import io.github.realeo1704.volumemixershizuku.data.AudioMixerRepository
import io.github.realeo1704.volumemixershizuku.data.RoutePreferences
import io.github.realeo1704.volumemixershizuku.data.VolumePreferences
import io.github.realeo1704.volumemixershizuku.shizuku.ShizukuController

class VolumeMixerApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val packageManager = context.applicationContext.packageManager
    val packageName: String = context.applicationContext.packageName
    val volumePreferences = VolumePreferences(context)
    val routePreferences = RoutePreferences(context)
    val shizukuController = ShizukuController(context)
    val repository = AudioMixerRepository(shizukuController)
}
