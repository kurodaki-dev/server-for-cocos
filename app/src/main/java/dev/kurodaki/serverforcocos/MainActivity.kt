package dev.kurodaki.serverforcocos

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import dev.kurodaki.serverforcocos.core.ApkInstaller
import dev.kurodaki.serverforcocos.server.ServerService
import dev.kurodaki.serverforcocos.ui.SfcRoot
import dev.kurodaki.serverforcocos.ui.SfcTheme
import java.io.File

class MainActivity : ComponentActivity() {
    /** Tab requested by a deep link, plus an optional job to open. */
    val requestedTab = mutableStateOf(0)
    val requestedJob = mutableStateOf<String?>(null)

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (SfcApp.instance.prefs.value.autoStart) ServerService.start(this)
        setContent { SfcTheme { SfcRoot(this) } }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "sfc") return
        val arg = uri.pathSegments.firstOrNull()
        when (uri.host) {
            "start" -> {
                ServerService.start(this)
                Toast.makeText(this, "Cocos server started - back to Acode", Toast.LENGTH_SHORT).show()
                if (uri.getQueryParameter("back") != "0") moveTaskToBack(true)
            }
            "install" -> arg?.let { installJob(it) }
            "job" -> { requestedTab.value = 1; requestedJob.value = arg }
            "launch" -> arg?.let { if (!ApkInstaller.launchApp(this, it)) Toast.makeText(this, "App not installed yet", Toast.LENGTH_SHORT).show() }
            "settings" -> requestedTab.value = 2
            "guide" -> requestedTab.value = 3
        }
        setIntent(Intent(this, MainActivity::class.java))
    }

    fun installJob(id: String) {
        val job = SfcApp.instance.jobs.get(id)
        if (job == null || job.apkPath.isEmpty()) {
            Toast.makeText(this, "APK not available for this build", Toast.LENGTH_LONG).show(); return
        }
        if (!ApkInstaller.canInstall(this)) {
            Toast.makeText(this, "Allow \"Install unknown apps\" for Server for Cocos, then tap Install again", Toast.LENGTH_LONG).show()
        }
        ApkInstaller.install(this, File(job.apkPath))
    }
}
