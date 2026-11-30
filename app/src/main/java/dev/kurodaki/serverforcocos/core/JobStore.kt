package dev.kurodaki.serverforcocos.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps build jobs in memory (observable) and persists the last 30 to disk. */
class JobStore(private val context: Context) {
    private val file = File(context.filesDir, "jobs.json")
    private val jobs = linkedMapOf<String, BuildJob>()
    private val _version = MutableStateFlow(0L)
    /** Incremented on every change; Compose observes it to refresh lists. */
    val version: StateFlow<Long> = _version
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    init {
        runCatching {
            if (file.exists()) {
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) BuildJob.fromJson(arr.getJSONObject(i)).let { jobs[it.id] = it }
            }
        }
    }

    @Synchronized fun all(): List<BuildJob> = jobs.values.sortedByDescending { it.createdAt }
    @Synchronized fun get(id: String): BuildJob? = jobs[id]
    @Synchronized fun active(): BuildJob? = jobs.values.firstOrNull { !it.state.finished }

    @Synchronized fun add(job: BuildJob) {
        jobs[job.id] = job
        trim(); changed()
    }

    fun update(job: BuildJob, block: BuildJob.() -> Unit) {
        synchronized(job) { job.block() }
        changed()
    }

    fun log(job: BuildJob, line: String) {
        synchronized(job) {
            job.log.add("[${timeFmt.format(Date())}] $line")
            if (job.log.size > 4000) job.log.subList(0, 500).clear()
        }
        changed(persist = false)
    }

    @Synchronized fun delete(id: String) {
        jobs.remove(id)?.let { if (it.apkPath.isNotEmpty()) File(it.apkPath).delete() }
        changed()
    }

    @Synchronized fun clearFinished() {
        jobs.values.filter { it.state.finished }.map { it.id }.forEach { delete(it) }
    }

    private fun trim() {
        val sorted = jobs.values.sortedByDescending { it.createdAt }
        sorted.drop(30).forEach { old ->
            if (old.apkPath.isNotEmpty()) File(old.apkPath).delete()
            jobs.remove(old.id)
        }
    }

    private fun changed(persist: Boolean = true) {
        _version.value = _version.value + 1
        if (persist) save()
    }

    @Synchronized private fun save() {
        runCatching {
            val arr = JSONArray()
            jobs.values.forEach { j ->
                val o: JSONObject = j.toJson(includeLog = true)
                o.put("apkPath", j.apkPath).put("finishedAt", j.finishedAt)
                // keep persisted logs small
                val log = o.getJSONArray("log")
                if (log.length() > 400) {
                    val tail = JSONArray(); for (i in log.length() - 400 until log.length()) tail.put(log.get(i))
                    o.put("log", tail)
                }
                arr.put(o)
            }
            val tmp = File(file.path + ".tmp"); tmp.writeText(arr.toString()); tmp.renameTo(file)
        }
    }
}
