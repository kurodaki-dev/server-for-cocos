package dev.kurodaki.serverforcocos

import android.app.Application
import dev.kurodaki.serverforcocos.cloud.CloudBuilder
import dev.kurodaki.serverforcocos.core.JobStore
import dev.kurodaki.serverforcocos.core.Notifications
import dev.kurodaki.serverforcocos.core.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Application singleton: owns the long-lived components shared by the UI and the HTTP server. */
class SfcApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var prefs: Prefs
        private set
    lateinit var jobs: JobStore
        private set
    lateinit var builder: CloudBuilder
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        jobs = JobStore(this)
        builder = CloudBuilder(this, prefs, jobs, appScope)
        Notifications.createChannels(this)
    }

    companion object {
        lateinit var instance: SfcApp
            private set
    }
}
