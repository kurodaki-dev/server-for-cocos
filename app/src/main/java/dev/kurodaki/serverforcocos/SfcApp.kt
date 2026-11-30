package dev.kurodaki.serverforcocos

import android.app.Application
import dev.kurodaki.serverforcocos.core.JobStore
import dev.kurodaki.serverforcocos.core.Notifications
import dev.kurodaki.serverforcocos.core.Prefs
import dev.kurodaki.serverforcocos.local.Kit
import dev.kurodaki.serverforcocos.local.LocalBuilder
import dev.kurodaki.serverforcocos.local.LocalRunner
import kotlinx.coroutines.launch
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
    lateinit var builder: LocalBuilder
        private set
    lateinit var runner: LocalRunner
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        jobs = JobStore(this)
        builder = LocalBuilder(this, jobs, appScope)
        runner = LocalRunner(this)
        Kit.init(this)
        installKit()
        Notifications.createChannels(this)
    }

    /** Unpacks the compiler + engine on first launch (or after an update of the kit). */
    fun installKit() {
        if (Kit.status.value.state == "missing" || Kit.status.value.state == "error") appScope.launch { Kit.install(this@SfcApp) }
    }

    companion object {
        lateinit var instance: SfcApp
            private set
    }
}
