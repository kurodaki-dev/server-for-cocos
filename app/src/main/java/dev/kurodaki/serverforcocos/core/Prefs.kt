package dev.kurodaki.serverforcocos.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Settings(
    val githubToken: String = "",
    val githubLogin: String = "",
    val buildRepo: String = "cocos-cloud-builds",
    val port: Int = 8787,
    val autoInstall: Boolean = true,
    val autoStart: Boolean = true,
    val runCompiler: String = "gcc-head",
)

/** Persistent settings exposed as a StateFlow so Compose and the server always see the latest values. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("sfc", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Settings> = _state
    val value: Settings get() = _state.value

    private fun load() = Settings(
        githubToken = sp.getString("token", "") ?: "",
        githubLogin = sp.getString("login", "") ?: "",
        buildRepo = sp.getString("repo", "cocos-cloud-builds") ?: "cocos-cloud-builds",
        port = sp.getInt("port", 8787),
        autoInstall = sp.getBoolean("autoInstall", true),
        autoStart = sp.getBoolean("autoStart", true),
        runCompiler = sp.getString("runCompiler", "gcc-head") ?: "gcc-head",
    )

    fun update(block: (Settings) -> Settings) {
        val s = block(_state.value)
        sp.edit()
            .putString("token", s.githubToken.trim())
            .putString("login", s.githubLogin)
            .putString("repo", s.buildRepo.trim().ifBlank { "cocos-cloud-builds" })
            .putInt("port", s.port)
            .putBoolean("autoInstall", s.autoInstall)
            .putBoolean("autoStart", s.autoStart)
            .putString("runCompiler", s.runCompiler)
            .apply()
        _state.value = load()
    }
}
