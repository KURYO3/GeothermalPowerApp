package ua.kpi.geopower

import java.io.File
import android.app.Application
import org.osmdroid.config.Configuration
import ua.kpi.geopower.notifications.AlertNotificationHelper

class GeoPowerApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = packageName
        osmConfig.osmdroidBasePath = File(cacheDir, "osmdroid")
        osmConfig.osmdroidTileCache = File(cacheDir, "osmdroid/tiles")

        // osmdroid використовує User-Agent під час завантаження тайлів OpenStreetMap
        Configuration.getInstance().userAgentValue = packageName

        AlertNotificationHelper.createChannels(this)
    }
}